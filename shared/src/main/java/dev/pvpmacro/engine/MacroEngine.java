package dev.pvpmacro.engine;

import dev.pvpmacro.config.ProfileJson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static dev.pvpmacro.engine.ActionType.*;

/** One snapshot, one owner, no request queue. All times are monotonic milliseconds. */
public final class MacroEngine {
    private static final Logger LOGGER = LoggerFactory.getLogger("pvpmacro");
    private static final long PARALLEL_GROUP_TIMEOUT_MS = 181_000L;

    public enum State { IDLE, RUNNING, STOPPING, COMPLETE, STOPPED, CANCELLED, ERROR }

    private static final class ParallelTask {
        final MacroAction action;
        long actionEndsAt;
        long completeAt;
        boolean actionEnded;

        ParallelTask(MacroAction action) { this.action = action; }
    }

    private static final class ParallelRun {
        final MacroAction group;
        final ParallelTask[] tasks;
        final long startsAt;
        long deadline;
        boolean started;
        boolean hasCamera;
        long began;

        ParallelRun(MacroAction group, ParallelTask[] tasks, long startsAt) {
            this.group = group;
            this.tasks = tasks;
            this.startsAt = startsAt;
            deadline = startsAt + PARALLEL_GROUP_TIMEOUT_MS;
        }
    }

    private final MacroPlatform platform;
    private final CameraController camera;
    private final ControllerConfig config;
    private final ArrayDeque<String> log = new ArrayDeque<>();
    private MacroProfile run;
    private Object player, world;
    private State state = State.IDLE;
    private int cursor;
    private long due, began, blockedUntil;
    private MacroAction timed;
    private ParallelRun parallel;
    private String message = "No macro running";
    private String blocked = "";
    private RuntimeException lastFailure;

    public MacroEngine(MacroPlatform platform, ControllerConfig config) {
        this.platform = platform;
        this.camera = new CameraController(platform);
        this.config = config;
    }

    public boolean isActive() { return run != null; }
    public State state() { return state; }
    public String message() { return message; }
    public MacroProfile runningProfile() { return run; }
    public int cursor() { return cursor; }
    public int totalSteps() { return run == null ? 0 : run.actions.size(); }
    public String blocked(long now) { return now < blockedUntil ? blocked : ""; }
    public List<String> logs() { return List.copyOf(log); }

    /** Includes action-level conflicts and client-specific key mapping conflicts for the editor. */
    public String parallelWarning(MacroAction group) {
        String conflict = ActionCompatibility.conflict(group);
        if (!conflict.isEmpty()) return conflict;
        try {
            platform.validateParallel(group);
            return "";
        } catch (RuntimeException controlConflict) {
            return describe(controlConflict);
        }
    }

    /** Transfer a failure to the client logger so the throwable and its trace are not retained. */
    public RuntimeException takeFailure() {
        RuntimeException failure = lastFailure;
        lastFailure = null;
        return failure;
    }

    private void record(String text) {
        if (log.size() == 100) log.removeFirst();
        log.addLast(text);
    }

    public boolean block(String reason, long now) {
        blockedUntil = now + 2300;
        blocked = reason;
        record(reason);
        notifySafely(reason);
        return false;
    }

    public boolean start(MacroProfile profile, long now) {
        if (run != null) return block("Blocked: " + run.name + " is already running", now);
        if (profile == null) return block("Blocked: no profile is selected", now);
        if (!config.enabled || !profile.enabled) return block("Macros or this profile are disabled", now);
        try {
            ProfileJson.validate(profile);
        } catch (RuntimeException invalid) {
            return block("Blocked: invalid profile data (" + describe(invalid) + ")", now);
        }

        try {
            if (!platform.ready()) return block("Return to your world first", now);
            MacroProfile snapshot = profile.executionCopy();
            if (snapshot.actions.isEmpty()) return block("No enabled actions in " + profile.name, now);
            for (MacroAction action : snapshot.actions) {
                if (action.type != PARALLEL) continue;
                String conflict = parallelWarning(action);
                if (!conflict.isEmpty()) return block("Parallel group '" + action.groupName + "': " + conflict, now);
            }

            Object currentPlayer = platform.player();
            Object currentWorld = platform.world();
            if (currentPlayer == null || currentWorld == null) return block("Return to your world first", now);
            camera.capture();
            player = currentPlayer;
            world = currentWorld;
            run = snapshot;
            state = State.RUNNING;
            cursor = 0;
            due = now + run.startMs;
            blocked = "";
            timed = null;
            parallel = null;
            lastFailure = null;
            message = "Starting " + run.name;
            record(message);
            LOGGER.info("Started macro '{}' ({} actions)", run.name, run.actions.size());
            return true;
        } catch (RuntimeException failure) {
            player = world = null;
            run = null;
            timed = null;
            parallel = null;
            cursor = 0;
            state = State.ERROR;
            lastFailure = failure;
            message = "Could not start macro: " + describe(failure);
            record(message);
            notifySafely(message);
            return false;
        }
    }

    private boolean sameSession() {
        return player == platform.player() && world == platform.world();
    }

    public void tick(long now) {
        if (run == null) return;
        try {
            if (!sameSession() || !platform.ready() || !config.enabled) {
                cancel("Game, focus or world changed");
                return;
            }
            if (parallel != null && !advanceParallel(now)) return;
            if (timed != null) {
                float fraction = Math.clamp((float) (now - began) / timed.durationMs, 0f, 1f);
                if (timed.type.turn()) camera.advance(timed, fraction);
                if (fraction < 1) return;
                if (timed.type.hold()) platform.release(timed.type == HOLD_USE);
                after(timed, now);
                timed = null;
            }
            if (state == State.STOPPING) {
                terminate(State.STOPPED, "Stopped safely");
                return;
            }
            if (now < due) return;
            if (cursor == totalSteps()) {
                terminate(State.COMPLETE, "Finished " + run.name);
                return;
            }
            // Start at most one new top-level step per tick, even after a long frame.
            MacroAction action = run.actions.get(cursor++);
            message = action.title();
            record(cursor + ". " + message);
            switch (action.type) {
                case SELECT_SLOT -> platform.select(action.slot);
                case NEXT_SLOT -> platform.select(platform.slot() % 9 + 1);
                case PREVIOUS_SLOT -> platform.select((platform.slot() + 7) % 9 + 1);
                case ATTACK, HOLD_ATTACK -> platform.click(false, action.type.hold());
                case USE_ITEM, HOLD_USE -> platform.click(true, action.type.hold());
                case RELEASE_USE, RELEASE_ATTACK -> platform.release(action.type == RELEASE_USE);
                case MOVE_UP, MOVE_DOWN, MOVE_LEFT, MOVE_RIGHT, ROTATE_PITCH -> {
                    camera.begin();
                    if (action.durationMs == 0) camera.advance(action, 1);
                }
                case RESTORE_CAMERA -> camera.restore();
                case NOTIFY -> { if (config.notifications) notifySafely(action.message); }
                case DELAY -> { /* The duration is scheduled below, not slept. */ }
                case PARALLEL -> {
                    beginParallel(action, now);
                    advanceParallel(now);
                    return;
                }
                case FINISH -> {
                    terminate(State.COMPLETE, "Finished " + run.name);
                    return;
                }
            }
            if (action.type.timed() && action.durationMs > 0) {
                timed = action;
                began = now;
            } else after(action, now);
        } catch (RuntimeException failure) {
            lastFailure = failure;
            terminate(State.ERROR, "Step " + cursor + " failed: " + describe(failure));
        }
    }

    private void beginParallel(MacroAction group, long now) {
        int count = 0;
        if (group.children != null) for (MacroAction child : group.children) if (child.enabled) count++;
        ParallelTask[] tasks = new ParallelTask[count];
        int index = 0;
        boolean hasCamera = false;
        if (group.children != null) {
            for (MacroAction child : group.children) {
                if (!child.enabled) continue;
                tasks[index++] = new ParallelTask(child);
                hasCamera |= child.type.turn();
            }
        }
        ParallelRun active = new ParallelRun(group, tasks, now + group.startDelayMs);
        active.hasCamera = hasCamera;
        parallel = active;
        message = "Run Together: " + group.groupName;
        record(message + " — " + count + " actions");
    }

    /** Start all members in one client tick, then wait for every duration and per-action delay. */
    private boolean advanceParallel(long now) {
        ParallelRun active = parallel;
        if (active == null) return true;
        if (!active.started) {
            if (now < active.startsAt) {
                if (now > active.deadline) throw new IllegalStateException("Parallel group start wait exceeded its safety timeout");
                return false;
            }
            if (now > active.deadline) throw new IllegalStateException("Parallel group start wait exceeded its safety timeout");
            startParallelTasks(active, now);
        }

        if (active.hasCamera) updateParallelCamera(active, now);
        boolean complete = true;
        for (ParallelTask task : active.tasks) {
            if (!task.actionEnded && now >= task.actionEndsAt) {
                if (task.action.type.hold()) platform.release(task.action.type == HOLD_USE);
                task.actionEnded = true;
            }
            if (!task.actionEnded || now < task.completeAt) complete = false;
        }
        if (!complete) {
            if (now > active.deadline) throw new IllegalStateException("Parallel group exceeded its safety timeout");
            return false;
        }

        MacroAction group = active.group;
        parallel = null;
        after(group, now);
        message = "Finished Run Together: " + group.groupName;
        record(message);
        return true;
    }

    private void startParallelTasks(ParallelRun active, long now) {
        platform.validateParallelStart(active.group);
        active.started = true;
        active.began = now;
        active.deadline = now + PARALLEL_GROUP_TIMEOUT_MS;
        if (active.hasCamera) camera.begin();
        for (ParallelTask task : active.tasks) {
            MacroAction action = task.action;
            long duration = action.type.timed() ? action.durationMs : 0;
            task.actionEndsAt = now + duration;
            long extraWait = action.delayAfterMs;
            if (action.type == USE_ITEM || action.type == HOLD_USE) extraWait += run.afterUseMs;
            task.completeAt = task.actionEndsAt + extraWait;
            task.actionEnded = duration == 0;
            record("  ↳ " + action.title());
            switch (action.type) {
                case SELECT_SLOT -> platform.select(action.slot);
                case NEXT_SLOT -> platform.select(platform.slot() % 9 + 1);
                case PREVIOUS_SLOT -> platform.select((platform.slot() + 7) % 9 + 1);
                case ATTACK, HOLD_ATTACK -> platform.click(false, action.type.hold());
                case USE_ITEM, HOLD_USE -> platform.click(true, action.type.hold());
                case RELEASE_USE, RELEASE_ATTACK -> platform.release(action.type == RELEASE_USE);
                case MOVE_UP, MOVE_DOWN, MOVE_LEFT, MOVE_RIGHT, ROTATE_PITCH, DELAY -> { /* Updated by the coordinator. */ }
                case RESTORE_CAMERA -> camera.restore();
                case NOTIFY -> { if (config.notifications) notifySafely(action.message); }
                case FINISH, PARALLEL -> throw new IllegalStateException("Unsupported action reached parallel scheduler");
            }
        }
    }

    private void updateParallelCamera(ParallelRun active, long now) {
        float pitch = 0, yaw = 0;
        for (ParallelTask task : active.tasks) {
            MacroAction action = task.action;
            if (!action.type.turn()) continue;
            float progress = action.durationMs == 0 ? 1f
                    : Math.clamp((float) (now - active.began) / action.durationMs, 0f, 1f);
            pitch += action.vertical() * progress;
            yaw += action.horizontal() * progress;
        }
        camera.advanceDeltas(pitch, yaw);
    }

    private void after(MacroAction action, long now) {
        int delay = action.delayAfterMs;
        if (cursor < totalSteps()) delay += run.betweenMs;
        if (action.type == USE_ITEM || action.type == HOLD_USE) delay += run.afterUseMs;
        if (run.jitterMs > 0) delay += ThreadLocalRandom.current().nextInt(-run.jitterMs, run.jitterMs + 1);
        due = now + Math.max(0, delay);
    }

    public void stop() {
        if (isActive()) {
            state = State.STOPPING;
            message = "Stopping after this action";
        }
    }

    public void cancel(String reason) {
        if (run != null) terminate(State.CANCELLED, reason);
    }

    private void terminate(State end, String reason) {
        if (run == null) return;
        MacroProfile finished = run;
        boolean restore = finished.restoreOnFinish || end != State.COMPLETE;
        state = end;
        run = null;
        timed = null;
        parallel = null;
        message = reason;

        RuntimeException cleanupFailure = null;
        try { platform.release(true); }
        catch (RuntimeException failure) { cleanupFailure = failure; }
        try { platform.release(false); }
        catch (RuntimeException failure) { cleanupFailure = combine(cleanupFailure, failure); }
        try {
            if (restore && sameSession()) camera.restore();
        } catch (RuntimeException failure) {
            cleanupFailure = combine(cleanupFailure, failure);
        } finally {
            // Never retain the old player or world, even when one cleanup operation fails.
            player = world = null;
        }
        if (cleanupFailure != null) failCleanup(cleanupFailure);

        record(message);
        if (state == State.COMPLETE) LOGGER.info("Completed macro '{}'", finished.name);
        else if (state == State.STOPPED) LOGGER.info("Stopped macro '{}'", finished.name);
        else if (state == State.CANCELLED && ("Emergency stop".equals(reason) || "Disconnected".equals(reason))) {
            LOGGER.info("Cancelled macro '{}': {}", finished.name, reason);
        } else if (state == State.CANCELLED) LOGGER.debug("Cancelled macro '{}': {}", finished.name, reason);
        if (config.notifications || state == State.ERROR) notifySafely(message);
    }

    private static RuntimeException combine(RuntimeException first, RuntimeException next) {
        if (first == null) return next;
        if (first != next) first.addSuppressed(next);
        return first;
    }

    private void notifySafely(String text) {
        try {
            platform.notifyPlayer(text);
        } catch (RuntimeException failure) {
            if (lastFailure == null) lastFailure = failure;
            else if (lastFailure != failure) lastFailure.addSuppressed(failure);
        }
    }

    private void failCleanup(RuntimeException problem) {
        if (lastFailure != null && lastFailure != problem) problem.addSuppressed(lastFailure);
        lastFailure = problem;
        message = "Macro cleanup failed: " + describe(problem);
        state = State.ERROR;
    }

    private static String describe(RuntimeException failure) {
        String text = failure.getMessage();
        if (text == null || text.isBlank()) text = failure.getClass().getSimpleName();
        return text.length() <= 240 ? text : text.substring(0, 237) + "...";
    }
}
