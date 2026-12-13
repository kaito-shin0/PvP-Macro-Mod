package dev.pvpmacro.engine;

import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static dev.pvpmacro.engine.ActionType.*;

/** One snapshot, one owner, no request queue. All times are monotonic milliseconds. */
public final class MacroEngine {
    public enum State { IDLE, RUNNING, STOPPING, COMPLETE, STOPPED, CANCELLED, ERROR }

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
    public RuntimeException lastFailure() { return lastFailure; }

    private void record(String text) {
        if (log.size() == 100) log.removeFirst();
        log.addLast(text);
    }

    public boolean block(String reason, long now) {
        blockedUntil = now + 2300;
        blocked = reason;
        record(reason);
        platform.notifyPlayer(reason);
        return false;
    }

    public boolean start(MacroProfile profile, long now) {
        if (run != null) return block("Blocked: " + run.name + " is already running", now);
        if (!config.enabled || !profile.enabled) return block("Macros or this profile are disabled", now);
        if (!platform.ready()) return block("Return to your world first", now);
        MacroProfile snapshot = profile.copy();
        snapshot.actions.removeIf(a -> !a.enabled);
        for (int i = 0; i < snapshot.actions.size(); i++) {
            if (snapshot.actions.get(i).type == FINISH) {
                snapshot.actions.subList(i + 1, snapshot.actions.size()).clear();
                break;
            }
        }
        if (snapshot.actions.isEmpty()) return block("No enabled actions in " + profile.name, now);
        player = platform.player();
        world = platform.world();
        camera.capture();
        run = snapshot;
        state = State.RUNNING;
        cursor = 0;
        due = now + run.startMs;
        blocked = "";
        timed = null;
        lastFailure = null;
        message = "Starting " + run.name;
        record(message);
        return true;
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
            // Start at most one new step per tick, even after a long frame.
            MacroAction a = run.actions.get(cursor++);
            message = a.title();
            record(cursor + ". " + message);
            switch (a.type) {
                case SELECT_SLOT -> platform.select(a.slot);
                case NEXT_SLOT -> platform.select(platform.slot() % 9 + 1);
                case PREVIOUS_SLOT -> platform.select((platform.slot() + 7) % 9 + 1);
                case ATTACK, HOLD_ATTACK -> platform.click(false, a.type.hold());
                case USE_ITEM, HOLD_USE -> platform.click(true, a.type.hold());
                case RELEASE_USE, RELEASE_ATTACK -> platform.release(a.type == RELEASE_USE);
                case MOVE_UP, MOVE_DOWN, MOVE_LEFT, MOVE_RIGHT, ROTATE_PITCH -> {
                    camera.begin();
                    if (a.durationMs == 0) camera.advance(a, 1);
                }
                case RESTORE_CAMERA -> camera.restore();
                case NOTIFY -> { if (config.notifications) platform.notifyPlayer(a.message); }
                case DELAY -> { /* The duration is scheduled below, not slept. */ }
                case FINISH -> {
                    terminate(State.COMPLETE, "Finished " + run.name);
                    return;
                }
            }
            if (a.type.timed() && a.durationMs > 0) {
                timed = a;
                began = now;
            } else after(a, now);
        } catch (RuntimeException e) {
            lastFailure = e;
            terminate(State.ERROR, "Step " + cursor + ": " + e.getMessage());
        }
    }

    private void after(MacroAction a, long now) {
        int delay = a.delayAfterMs;
        if (cursor < totalSteps()) delay += run.betweenMs;
        if (a.type == USE_ITEM || a.type == HOLD_USE) delay += run.afterUseMs;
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
        boolean restore = run.restoreOnFinish || end != State.COMPLETE;
        state = end;
        run = null;
        timed = null;
        message = reason;
        try {
            try { platform.release(true); } finally { platform.release(false); }
        } catch (RuntimeException failure) {
            failCleanup(failure);
        }
        try {
            if (restore && sameSession()) camera.restore();
        } catch (RuntimeException failure) {
            failCleanup(failure);
        } finally {
            player = world = null;
        }
        record(message);
        if (config.notifications || state == State.ERROR) platform.notifyPlayer(message);
    }

    private void failCleanup(RuntimeException problem) {
        if (lastFailure != null) problem.addSuppressed(lastFailure);
        lastFailure = problem;
        message = "Could not restore a control: " + problem.getMessage();
        state = State.ERROR;
    }
}