package dev.pvpmacro;

import dev.pvpmacro.config.ConfigStore;
import dev.pvpmacro.config.ProfileJson;
import dev.pvpmacro.engine.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;

import static dev.pvpmacro.engine.ActionType.*;

/** Deliberately no client bootstrap: both Java toolchains run these checks against a controlled clock. */
public final class ControllerTest {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    private static void rejected(String json) {
        try { ProfileJson.decode(json); throw new AssertionError("Accepted invalid JSON: " + json); }
        catch (RuntimeException expected) { checks++; }
    }

    @Test void storage(@TempDir Path dir) throws Exception {
        var store = new ConfigStore(dir);
        var c = store.config();
        MacroProfile original = c.activeProfile();
        check(original.actions.isEmpty() && original.key.isEmpty(), "no preset");
        original.name = "Test one";
        original.description = "Separate state";
        original.key = "key.keyboard.r";
        original.holdToRun = true;
        original.defaultDelayMs = 555;
        original.add(SELECT_SLOT).slot = 7;
        original.add(DELAY);
        check(store.save(), "save");
        var other = c.duplicate(original);
        check(other.key.isEmpty() && !other.id.equals(original.id), "duplicate unbound, new id");
        check(c.owner(original.key, other) == original, "duplicate key detection");
        other.key = "key.keyboard.j";
        other.actions.getFirst().slot = 3;
        other.actions.add(other.actions.getFirst().copy());
        Collections.swap(other.actions, 0, 1);
        other.actions.get(1).enabled = false;
        other.actions.removeLast();
        other.defaultPitchOffset = -40;
        other.betweenMs = 135;
        check(original.actions.getFirst().slot == 7 && original.actions.getFirst().enabled && original.betweenMs == 0, "independent edits");
        c.advanced = true;
        check(store.save(), "save advanced");
        var restarted = new ConfigStore(dir);
        var loaded = restarted.config().activeProfile();
        check(restarted.config().advanced && loaded.key.equals(other.key) && loaded.defaultPitchOffset == -40, "restart");
        check(loaded.actions.getFirst().durationMs == 555 && !loaded.actions.getLast().enabled, "action edits");
        String copy = restarted.exportActive();
        check(!copy.equals(restarted.exportActive()), "unique export");
        var source = restarted.imports().getFirst();
        var incoming = restarted.readImport(source);
        var third = restarted.config().add(incoming);
        check(!third.id.equals(loaded.id) && third.key.isEmpty(), "import does not replace");
        check(restarted.save(), "import saved");
        restarted.deleteActive();
        check(new ConfigStore(dir).config().profiles.size() == 2, "delete only one");
        Path bad = dir.resolve("pvpmacro/profiles/broken.json");
        Files.writeString(bad, "{bad");
        var recovered = new ConfigStore(dir);
        check(!recovered.warning().isBlank() && Files.readString(bad).equals("{bad") && recovered.config().profiles.size() == 2, "corruption isolation");
        recovered.config().advanced = false;
        check(recovered.save() && recovered.config().activeProfile().actions.size() == 2, "mode switch keeps data");
        recovered.config().resetActive();
        check(recovered.save() && new ConfigStore(dir).config().activeProfile().actions.isEmpty(), "empty reset");
        var current = recovered.config().activeProfile();
        Path path = dir.resolve("pvpmacro/profiles/" + current.id + ".json");
        Files.writeString(path, "external");
        current.name = "edited";
        check(!recovered.save() && Files.readString(path).equals("external"), "no external overwrite");
        rejected("{}");
        rejected("{\"schema\":2,\"name\":\"One\",\"actions\":[],\"name\":\"Two\"}");
        for (String action : new String[]{"null", "{}", "{\"type\":\"COMMAND\"}", "{\"type\":\"USE_ITEM\",\"exec\":1}",
                "{\"type\":\"SELECT_SLOT\",\"slot\":0}", "{\"type\":\"MOVE_LEFT\",\"yaw\":1e500}",
                "{\"type\":\"HOLD_USE\",\"durationMs\":-2}", "{\"type\":\"DELAY\",\"enabled\":\"true\"}"}) {
            rejected("{\"schema\":2,\"name\":\"Test\",\"actions\":[" + action + "]}");
        }
        var legacy = Files.createDirectories(dir.resolve("legacy"));
        var file = legacy.resolve("pvp-macro-controller.json");
        String v1 = "{\"schema\":1,\"activeProfile\":0,\"profiles\":[{\"name\":\"Legacy\",\"actions\":[{\"type\":\"DELAY\",\"durationMs\":123}]}]}";
        Files.writeString(file, v1);
        var v2 = new ConfigStore(legacy).config().activeProfile();
        check(v2.name.equals("Legacy") && v2.actions.getFirst().durationMs == 123 && Files.readString(file).equals(v1), "v1 migrated in place without replacement");
    }

    @Test void parallelPersistence(@TempDir Path dir) throws Exception {
        var store = new ConfigStore(dir);
        MacroProfile profile = store.config().activeProfile();
        profile.actions.clear();
        profile.add(SELECT_SLOT).slot = 1;
        MacroAction first = profile.add(PARALLEL);
        first.groupName = "Group A";
        first.description = "Vertical turn and item use";
        first.startDelayMs = 125;
        first.delayAfterMs = 75;
        MacroAction select = new MacroAction(SELECT_SLOT, profile);
        select.slot = 2;
        first.children.add(select);
        MacroAction camera = new MacroAction(MOVE_DOWN, profile);
        camera.pitch = 20;
        camera.durationMs = 300;
        first.children.add(camera);
        first.children.add(new MacroAction(DELAY, profile));
        profile.add(DELAY).durationMs = 150;
        MacroAction second = profile.add(PARALLEL);
        second.groupName = "Group B";
        second.children.add(new MacroAction(USE_ITEM, profile));
        profile.add(FINISH);

        check(store.save(), "save nested parallel action data");
        var loaded = new ConfigStore(dir).config().activeProfile();
        MacroAction loadedFirst = loaded.actions.get(1);
        check(loaded.actions.size() == 5 && loadedFirst.type == PARALLEL, "multiple groups and sequential steps round-trip");
        check(loadedFirst.groupName.equals("Group A") && loadedFirst.description.equals("Vertical turn and item use")
                && loadedFirst.startDelayMs == 125 && loadedFirst.delayAfterMs == 75, "group metadata and timing round-trip");
        check(loadedFirst.children.size() == 3 && loadedFirst.children.get(0).slot == 2
                && loadedFirst.children.get(1).durationMs == 300, "individual group member parameters round-trip");

        String legacy = "{\"schema\":2,\"name\":\"Old profile\",\"actions\":[{\"type\":\"SELECT_SLOT\",\"slot\":2}]}";
        MacroProfile old = ProfileJson.decode(legacy);
        check(old.actions.size() == 1 && old.actions.getFirst().type == SELECT_SLOT
                && old.actions.getFirst().slot == 2, "existing profile JSON without group fields remains readable");
        MacroProfile optionalDescription = ProfileJson.decode(
                "{\"schema\":2,\"name\":\"Group profile\",\"actions\":[{\"type\":\"PARALLEL\",\"groupName\":\"Optional note\",\"children\":[]}]}"
        );
        check(optionalDescription.actions.getFirst().description == null,
                "a group description can be omitted when importing a profile");
        MacroProfile roundTrip = ProfileJson.decode(ProfileJson.encode(loaded));
        check(roundTrip.actions.get(1).children.getLast().type == DELAY
                && roundTrip.actions.get(3).type == PARALLEL, "group export and import preserve full sequence");
    }

    @Test void parallelExecution() {
        ControllerConfig c = new ControllerConfig();
        MacroProfile profile = c.activeProfile();
        profile.actions.clear();
        profile.add(DELAY).durationMs = 10;
        MacroAction first = profile.add(PARALLEL);
        first.groupName = "First";
        first.startDelayMs = 25;
        first.delayAfterMs = 15;
        first.children.add(new MacroAction(SELECT_SLOT, profile));
        first.children.getFirst().slot = 2;
        MacroAction use = new MacroAction(USE_ITEM, profile);
        use.delayAfterMs = 10;
        first.children.add(use);
        MacroAction down = new MacroAction(MOVE_DOWN, profile);
        down.pitch = 20;
        down.durationMs = 100;
        first.children.add(down);
        first.children.add(new MacroAction(DELAY, profile));
        first.children.getLast().durationMs = 100;
        profile.add(SELECT_SLOT).slot = 9;
        MacroAction second = profile.add(PARALLEL);
        second.groupName = "Second";
        second.children.add(new MacroAction(SELECT_SLOT, profile));
        second.children.getFirst().slot = 3;
        second.children.add(new MacroAction(DELAY, profile));
        second.children.getLast().durationMs = 20;
        profile.add(SELECT_SLOT).slot = 4;

        Platform out = new Platform();
        out.x = 10;
        MacroEngine engine = new MacroEngine(out, c);
        check(engine.start(profile, 0), "compatible parallel sequence starts");
        out.now = 0; engine.tick(0); // Sequential wait before the group.
        out.now = 10; engine.tick(10); // Reach the group; wait before its coordinated start.
        check(out.slot == 1 && engine.cursor() == 2, "group start delay keeps prior sequence order");
        out.now = 34; engine.tick(34);
        check(out.slot == 1 && out.clicks == 0, "members do not run before the group start delay expires");
        out.now = 35; engine.tick(35);
        check(out.slot == 2 && out.clicks == 1 && out.clickAt == 35 && out.selectedAt == 35,
                "hotbar selection and use begin in the same client tick");
        check(engine.isActive() && engine.cursor() == 2, "parent waits while parallel members are unfinished");
        out.now = 85; engine.tick(85);
        check(out.x == 20, "parallel camera action advances on the same group clock");
        out.now = 134; engine.tick(134);
        check(engine.isActive() && out.slot == 2, "parent does not skip an unfinished delay or camera action");
        out.now = 135; engine.tick(135);
        check(out.slot == 2, "group completion delay is honored before the next sequential action");
        out.now = 149; engine.tick(149);
        check(out.slot == 2, "post-group wait remains scheduled");
        out.now = 150; engine.tick(150);
        check(out.slot == 9, "sequential action after the first group executes");
        out.now = 151; engine.tick(151);
        check(out.slot == 3 && engine.isActive(), "second group in the same profile starts");
        out.now = 170; engine.tick(170);
        check(engine.isActive() && out.slot == 3, "second group waits for its delay member");
        out.now = 171; engine.tick(171);
        check(out.slot == 4 && engine.cursor() == 5, "macro resumes after the second group");
        out.now = 172; engine.tick(172);
        check(!engine.isActive() && engine.state() == MacroEngine.State.COMPLETE,
                "sequential actions after multiple groups complete normally");

        MacroProfile conflict = new MacroProfile("Conflict");
        MacroAction bad = conflict.add(PARALLEL);
        bad.children.add(new MacroAction(SELECT_SLOT, conflict));
        bad.children.add(new MacroAction(NEXT_SLOT, conflict));
        check(ActionCompatibility.conflict(bad).contains("hotbar"), "conflicting hotbar writes explain the issue");
        MacroEngine blocked = new MacroEngine(new Platform(), new ControllerConfig());
        check(!blocked.start(conflict, 0) && blocked.blocked(0).contains("Parallel group"),
                "conflicting group is refused before any member runs");

        MacroAction sameButton = new MacroAction(PARALLEL, profile);
        sameButton.children.add(new MacroAction(ATTACK, profile));
        sameButton.children.add(new MacroAction(HOLD_ATTACK, profile));
        check(ActionCompatibility.conflict(sameButton).contains("Attack input changes"),
                "conflicting changes to one mouse button are rejected");
        MacroAction differentMessages = new MacroAction(PARALLEL, profile);
        differentMessages.children.add(new MacroAction(NOTIFY, profile));
        MacroAction secondMessage = new MacroAction(NOTIFY, profile);
        secondMessage.message = "Another message";
        differentMessages.children.add(secondMessage);
        check(ActionCompatibility.conflict(differentMessages).contains("notifications"),
                "distinct simultaneous messages are explained");
        MacroAction nested = new MacroAction(PARALLEL, profile);
        nested.children.add(new MacroAction(PARALLEL, profile));
        check(ActionCompatibility.conflict(nested).contains("nested"), "nested groups are intentionally rejected");
        MacroAction stopInside = new MacroAction(PARALLEL, profile);
        stopInside.children.add(new MacroAction(FINISH, profile));
        check(ActionCompatibility.conflict(stopInside).contains("Stop macro"), "Stop cannot be a parallel member");
        MacroAction restoreConflict = new MacroAction(PARALLEL, profile);
        restoreConflict.children.add(new MacroAction(RESTORE_CAMERA, profile));
        MacroAction movedBeforeRestore = new MacroAction(MOVE_DOWN, profile);
        movedBeforeRestore.pitch = 1;
        restoreConflict.children.add(movedBeforeRestore);
        check(ActionCompatibility.conflict(restoreConflict).contains("Restore camera"),
                "camera restore cannot race a camera move");

        Platform runtimeConflictPlatform = new Platform();
        runtimeConflictPlatform.parallelConflict = "Attack and Use share one key";
        MacroProfile runtimeConflictProfile = new MacroProfile("Runtime conflict");
        MacroAction runtimeConflictGroup = runtimeConflictProfile.add(PARALLEL);
        runtimeConflictGroup.children.add(new MacroAction(SELECT_SLOT, runtimeConflictProfile));
        MacroEngine runtimeBlocked = new MacroEngine(runtimeConflictPlatform, new ControllerConfig());
        check(runtimeBlocked.parallelWarning(runtimeConflictGroup).contains("share one key")
                        && !runtimeBlocked.start(runtimeConflictProfile, 0)
                        && runtimeBlocked.blocked(0).contains("share one key"),
                "client-specific key conflicts appear in editor feedback and block execution");

        Platform changedControls = new Platform();
        changedControls.failParallelStart = true;
        MacroProfile changedControlProfile = new MacroProfile("Changed controls");
        MacroAction changedControlGroup = changedControlProfile.add(PARALLEL);
        MacroAction selectAfterValidation = new MacroAction(SELECT_SLOT, changedControlProfile);
        selectAfterValidation.slot = 2;
        changedControlGroup.children.add(selectAfterValidation);
        MacroEngine startValidation = new MacroEngine(changedControls, new ControllerConfig());
        check(startValidation.start(changedControlProfile, 0), "group passes stable preflight before its start tick");
        changedControls.now = 0;
        startValidation.tick(0);
        check(!startValidation.isActive() && startValidation.state() == MacroEngine.State.ERROR
                        && changedControls.slot == 1 && changedControls.parallelStartChecks == 1,
                "transient key state is rechecked before the first group member runs");

        MacroAction orthogonal = new MacroAction(PARALLEL, profile);
        MacroAction vertical = new MacroAction(MOVE_DOWN, profile);
        vertical.pitch = 10;
        MacroAction horizontal = new MacroAction(MOVE_LEFT, profile);
        horizontal.yaw = 30;
        orthogonal.children.add(vertical);
        orthogonal.children.add(horizontal);
        orthogonal.children.add(new MacroAction(DELAY, profile));
        check(ActionCompatibility.conflict(orthogonal).isEmpty(), "orthogonal camera axes and independent delays are compatible");
        MacroAction sameSlot = new MacroAction(PARALLEL, profile);
        MacroAction setTwo = new MacroAction(SELECT_SLOT, profile);
        MacroAction setTwoAgain = new MacroAction(SELECT_SLOT, profile);
        setTwo.slot = setTwoAgain.slot = 2;
        sameSlot.children.add(setTwo);
        sameSlot.children.add(setTwoAgain);
        sameSlot.children.add(new MacroAction(DELAY, profile));
        check(ActionCompatibility.conflict(sameSlot).isEmpty(), "identical hotbar selections remain compatible");

        MacroAction overlap = new MacroAction(PARALLEL, profile);
        MacroAction up = new MacroAction(MOVE_UP, profile);
        up.pitch = 5;
        MacroAction downAgain = new MacroAction(MOVE_DOWN, profile);
        downAgain.pitch = 10;
        overlap.children.add(up);
        overlap.children.add(downAgain);
        check(ActionCompatibility.conflict(overlap).contains("vertical axis"), "same-axis camera conflicts are explained");
        MacroAction indefinite = new MacroAction(PARALLEL, profile);
        indefinite.children.add(new MacroAction(HOLD_USE, profile));
        indefinite.children.getFirst().durationMs = 0;
        check(ActionCompatibility.conflict(indefinite).contains("finite duration"), "indefinite holds cannot stall a group");

        MacroProfile emergency = new MacroProfile("Cancel group");
        MacroAction held = emergency.add(PARALLEL);
        MacroAction holdUse = new MacroAction(HOLD_USE, emergency);
        holdUse.durationMs = 1000;
        held.children.add(holdUse);
        held.children.add(new MacroAction(DELAY, emergency));
        held.children.getLast().durationMs = 500;
        Platform stopPlatform = new Platform();
        MacroEngine stopping = new MacroEngine(stopPlatform, new ControllerConfig());
        check(stopping.start(emergency, 0), "finite hold group starts");
        stopPlatform.now = 0; stopping.tick(0);
        check(stopPlatform.use && stopping.isActive(), "group hold begins and remains tracked");
        stopping.cancel("Emergency stop");
        check(!stopPlatform.use && !stopping.isActive() && stopping.state() == MacroEngine.State.CANCELLED,
                "emergency stop releases active group holds and drops its tasks");
        check(stopping.start(emergency, 10), "new macro starts after group cancellation");
        stopPlatform.session = new Object();
        stopPlatform.now = 11; stopping.tick(11);
        check(!stopPlatform.use && !stopping.isActive(), "world replacement cancels the entire group");
    }

    @Test void stability() {
        ControllerConfig c = new ControllerConfig();
        MacroProfile profile = c.activeProfile();
        Platform out = new Platform();
        MacroEngine engine = new MacroEngine(out, c);

        profile.add(SELECT_SLOT).slot = 0;
        check(!engine.start(profile, 0) && !engine.isActive(), "invalid in-memory data is rejected before execution");
        profile.actions.clear();
        profile.add(SELECT_SLOT).slot = 4;
        profile.add(SELECT_SLOT).enabled = false;
        profile.add(FINISH);
        profile.add(SELECT_SLOT).slot = 8;
        var execution = profile.executionCopy();
        check(execution.actions.size() == 2 && execution.actions.getLast().type == FINISH,
                "execution snapshot skips disabled and unreachable steps");

        profile.actions.clear();
        profile.add(ATTACK);
        out.failClick = true;
        check(engine.start(profile, 10), "valid profile starts before injected failure");
        engine.tick(10);
        check(!engine.isActive() && engine.state() == MacroEngine.State.ERROR,
                "unexpected action exception terminates only the macro");
        RuntimeException failure = engine.takeFailure();
        check(failure != null && failure.getMessage().contains("simulated click"), "macro failure is available to diagnostics");
        check(engine.takeFailure() == null, "reported throwable is released");

        out.failClick = false;
        out.failRelease = true;
        check(engine.start(profile, 20), "macro can start after an action error");
        engine.tick(20);
        engine.tick(21);
        RuntimeException cleanup = engine.takeFailure();
        check(!engine.isActive() && engine.state() == MacroEngine.State.ERROR && out.releases >= 4,
                "cleanup attempts both input releases and ends the run");
        check(cleanup != null && cleanup.getSuppressed().length > 0, "cleanup failures preserve diagnostic context");

        out.failRelease = false;
        out.failPitchRead = true;
        check(!engine.start(profile, 30) && engine.state() == MacroEngine.State.ERROR,
                "camera capture errors do not escape macro start");
        check(engine.takeFailure() != null, "start errors can be logged and released");
        out.failPitchRead = false;

        MacroEngine idle = new MacroEngine(out, c);
        for (int tick = 0; tick < 15 * 60 * 20; tick++) idle.tick(tick * 50L);
        check(!idle.isActive() && idle.logs().isEmpty() && idle.state() == MacroEngine.State.IDLE,
                "fifteen virtual idle minutes do not start tasks or grow logs");
    }

    @Test void execution() {
        ControllerConfig c = new ControllerConfig();
        var p = c.activeProfile();
        var out = new Platform();
        var e = new MacroEngine(out, c);
        check(!e.start(p, 0), "refuse empty");
        p.startMs = 50;
        p.add(SELECT_SLOT).slot = 9;
        p.add(NEXT_SLOT);
        p.add(PREVIOUS_SLOT);
        p.add(DELAY).durationMs = 400;
        p.add(HOLD_USE).durationMs = 0;
        p.add(HOLD_ATTACK).durationMs = 100;
        p.add(RELEASE_USE);
        p.add(NOTIFY).message = "private";
        p.add(ATTACK).enabled = false;
        p.add(FINISH);
        p.add(USE_ITEM);
        var other = new MacroProfile("Other");
        other.add(ATTACK);
        check(e.start(p, 0) && !e.start(other, 0) && !e.start(p, 0) && !e.blocked(20).isEmpty(), "one at a time");
        p.actions.getFirst().slot = 8;
        e.tick(49); check(e.cursor() == 0 && e.totalSteps() == 9, "start delay and stop marker");
        e.tick(50); check(out.slot == 9, "snapshot");
        e.tick(100); check(out.slot == 1, "next wraps");
        e.tick(150); check(out.slot == 9, "prev wraps");
        e.tick(200); e.tick(599); check(!out.use, "wait actually waits");
        e.tick(600); e.tick(650); e.tick(749); check(out.use && out.attack, "independent holds");
        e.tick(750); check(!out.use && !out.attack, "timed and explicit releases");
        e.tick(800); check(out.last.equals("private"), "notify");
        e.tick(850); e.tick(10000); check(!e.isActive() && out.clicks == 2, "no automatic queue, skip disabled");
        check(e.start(other, 11000), "second can start after completion");
        e.tick(11000); check(out.clicks == 3, "single attack");
        e.cancel("emergency");
        p.actions.clear(); p.startMs = 0;
        p.add(HOLD_USE).durationMs = 1000;
        e.start(p, 0); e.tick(0); e.cancel("emergency"); e.tick(4000);
        check(!out.use && e.state() == MacroEngine.State.CANCELLED, "emergency clears timer and releases");
        e.start(p, 0); e.tick(0); e.stop(); e.tick(200); check(out.use, "graceful wait");
        e.tick(1000); check(!out.use && e.state() == MacroEngine.State.STOPPED, "graceful stop");
        e.start(p, 0); e.tick(0); out.session = new Object(); e.tick(20); check(!out.use && !e.isActive(), "world replacement");
        e.start(p, 0); e.tick(0); out.focus = false; e.tick(5); check(!out.use && !e.isActive(), "focus loss");
        out.focus = true; p.actions.clear(); p.defaultCameraMs = 100;
        p.add(MOVE_DOWN).pitch = 30;
        p.add(MOVE_LEFT).yaw = 75;
        p.add(RESTORE_CAMERA);
        out.x = 68.125f; out.y = 68.5f;
        e.start(p, 0); e.tick(0); e.tick(50);
        check(out.x == 83.125f && out.y == 68.5f, "relative half turn");
        out.y += 3;
        e.tick(100); check(out.x == 90 && out.y == 71.5f, "vanilla clamp and yaw preservation");
        e.tick(150); check(out.x == 90 && out.y == 34f, "turn relative to live yaw");
        e.tick(200); check(out.x == 68.125f && out.y == 68.5f, "exact restoration");
        e.tick(250);
        p.actions.clear(); p.defaultCameraMs = 0;
        p.add(MOVE_UP).pitch = 180;
        e.start(p, 0); e.tick(0); out.y = 33; check(out.x == -90, "upper pitch clamp");
        e.cancel("emergency"); check(out.x == 68.125f && out.y == 33, "never restore an untouched axis");
        e.start(p, 0); e.tick(0); out.session = new Object(); out.x = -4; e.tick(50);
        check(out.x == -4, "no old camera in new world");
        c.enabled = false; check(!e.start(p, 0), "global switch");
        c.enabled = true; p.enabled = false; check(!e.start(p, 0), "profile switch");
        p.enabled = true; p.actions.clear(); p.betweenMs = 100; p.afterUseMs = 200; p.add(USE_ITEM).delayAfterMs = 50;
        p.add(RELEASE_ATTACK);
        e.start(p, 0); e.tick(0); e.tick(349); check(e.cursor() == 1, "additive waits");
        e.tick(350); check(e.cursor() == 2, "additive waits expire");
        var all = new MacroProfile();
        for (var type : values()) all.add(type);
        check(ProfileJson.decode(ProfileJson.encode(all)).actions.size() == values().length, "portable action types");
    }

    @org.junit.jupiter.api.AfterAll static void report() {
        System.out.println("ControllerTest: " + checks + " checks passed on Java " + Runtime.version().feature());
    }

    private static final class Platform implements MacroPlatform {
        boolean focus = true, use, attack, failClick, failRelease, failPitchRead, failParallelStart;
        int slot = 1, clicks, releases, parallelStartChecks;
        String parallelConflict = "";
        long now, selectedAt = -1, clickAt = -1, pitchAt = -1;
        float x, y;
        String last = "";
        Object session = new Object();
        public Object player() { return this; }
        public Object world() { return session; }
        public boolean ready() { return focus; }
        public float pitch() { if (failPitchRead) throw new IllegalStateException("simulated camera read"); return x; }
        public float yaw() { return y; }
        public void pitch(float n) { x = n; pitchAt = now; }
        public void yaw(float n) { y = n; }
        public int slot() { return slot; }
        public void select(int n) { slot = n; selectedAt = now; }
        public void click(boolean right, boolean hold) {
            if (failClick) throw new IllegalStateException("simulated click failure");
            clicks++;
            clickAt = now;
            if (right) use = hold; else attack = hold;
        }
        public void release(boolean right) {
            releases++;
            if (right) use = false; else attack = false;
            if (failRelease) throw new IllegalStateException("simulated release failure");
        }
        @Override public void validateParallel(MacroAction group) {
            if (!parallelConflict.isEmpty()) throw new IllegalStateException(parallelConflict);
        }
        @Override public void validateParallelStart(MacroAction group) {
            parallelStartChecks++;
            if (failParallelStart) throw new IllegalStateException("Release Attack first");
        }
        public void notifyPlayer(String message) { last = message; }
    }
}