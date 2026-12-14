package dev.pvpmacro.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class MacroProfile {
    public int schema = 2;
    public String id = UUID.randomUUID().toString();
    public String name = "My First Macro";
    public String description = "";
    public String key = "";
    public boolean enabled = true;
    public boolean holdToRun;
    public boolean restoreOnFinish;
    public float defaultPitchOffset = 15;
    public int defaultCameraMs = 200;
    public int defaultDelayMs = 250;
    public int startMs;
    public int betweenMs;
    public int afterUseMs;
    public int jitterMs;
    public List<MacroAction> actions = new ArrayList<>();

    public MacroProfile() {}
    public MacroProfile(String name) { this.name = name; }

    public MacroAction add(ActionType type) {
        MacroAction action = new MacroAction(type, this);
        actions.add(action);
        return action;
    }

    public MacroProfile copy() { return copy(false); }

    /** Snapshot only the enabled sequence that can actually execute, ending at the first Stop action. */
    public MacroProfile executionCopy() { return copy(true); }

    private MacroProfile copy(boolean executableOnly) {
        MacroProfile copy = new MacroProfile(name);
        copy.id = id;
        copy.description = description;
        copy.key = key;
        copy.enabled = enabled;
        copy.holdToRun = holdToRun;
        copy.restoreOnFinish = restoreOnFinish;
        copy.defaultPitchOffset = defaultPitchOffset;
        copy.defaultCameraMs = defaultCameraMs;
        copy.defaultDelayMs = defaultDelayMs;
        copy.startMs = startMs;
        copy.betweenMs = betweenMs;
        copy.afterUseMs = afterUseMs;
        copy.jitterMs = jitterMs;
        for (MacroAction action : actions) {
            if (executableOnly && !action.enabled) continue;
            MacroAction snapshot = action.copy();
            if (executableOnly && snapshot.type == ActionType.PARALLEL && snapshot.children != null) {
                snapshot.children.removeIf(child -> child == null || !child.enabled);
            }
            copy.actions.add(snapshot);
            if (executableOnly && action.type == ActionType.FINISH) break;
        }
        return copy;
    }
}