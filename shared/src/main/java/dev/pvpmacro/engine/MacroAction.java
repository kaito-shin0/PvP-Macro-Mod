package dev.pvpmacro.engine;

import java.util.ArrayList;
import java.util.List;

import static dev.pvpmacro.engine.ActionType.*;

/** Pitch follows Minecraft's sign convention: positive looks down. */
public final class MacroAction {
    public ActionType type;
    public int slot = 1;
    public float pitch;
    public float yaw;
    public int durationMs;
    public int delayAfterMs;
    public boolean enabled = true;
    public String note = "";
    public String message = "";
    /** Group-only metadata. Existing action fields and v2 profiles remain readable. */
    public String groupName;
    public String description;
    public int startDelayMs;
    /** Null for ordinary actions; nested groups are intentionally not supported. */
    public List<MacroAction> children;

    public MacroAction() {}

    public MacroAction(ActionType type, MacroProfile profile) {
        this.type = type;
        if (type == PARALLEL) {
            groupName = "Parallel Action Group";
            description = "";
            children = new ArrayList<>();
        }
        if (type == DELAY) durationMs = profile.defaultDelayMs;
        if (type.hold()) durationMs = 500;
        if (type == NOTIFY) message = "Step reached";
        if (type.turn()) {
            durationMs = profile.defaultCameraMs;
            if (type == MOVE_LEFT || type == MOVE_RIGHT) yaw = Math.abs(profile.defaultPitchOffset);
            else pitch = type == ROTATE_PITCH ? profile.defaultPitchOffset : Math.abs(profile.defaultPitchOffset);
        }
    }

    public MacroAction copy() {
        MacroAction a = new MacroAction();
        a.type = type;
        a.slot = slot;
        a.pitch = pitch;
        a.yaw = yaw;
        a.durationMs = durationMs;
        a.delayAfterMs = delayAfterMs;
        a.enabled = enabled;
        a.note = note;
        a.message = message;
        a.groupName = groupName;
        a.description = description;
        a.startDelayMs = startDelayMs;
        if (children != null) {
            a.children = new ArrayList<>(children.size());
            for (MacroAction child : children) a.children.add(child == null ? null : child.copy());
        }
        return a;
    }

    public float vertical() {
        return switch (type) {
            case MOVE_UP -> -Math.abs(pitch);
            case MOVE_DOWN -> Math.abs(pitch);
            case ROTATE_PITCH -> pitch;
            default -> 0;
        };
    }

    public float horizontal() {
        return switch (type) {
            case MOVE_LEFT -> -Math.abs(yaw);
            case MOVE_RIGHT -> Math.abs(yaw);
            case ROTATE_PITCH -> yaw;
            default -> 0;
        };
    }

    public String title() {
        if (!note.isBlank()) return note;
        return switch (type) {
            case SELECT_SLOT -> type.title + " " + slot;
            case DELAY -> "Wait " + durationMs + " ms";
            case HOLD_USE, HOLD_ATTACK -> type.title + (durationMs == 0 ? " until release" : " " + durationMs + " ms");
            case MOVE_DOWN, MOVE_UP -> type.title + " " + degrees(Math.abs(pitch));
            case MOVE_RIGHT, MOVE_LEFT -> type.title + " " + degrees(Math.abs(yaw));
            case ROTATE_PITCH -> "Turn " + degrees(pitch) + " / " + degrees(yaw);
            case NOTIFY -> "Show: " + message;
            case PARALLEL -> (groupName == null || groupName.isBlank() ? "Parallel Action Group" : groupName)
                    + " (" + enabledChildren() + " actions)";
            default -> type.title;
        };
    }

    public int enabledChildren() {
        if (children == null) return 0;
        int count = 0;
        for (MacroAction child : children) if (child != null && child.enabled) count++;
        return count;
    }

    public static String degrees(float n) {
        return (n == (int) n ? Integer.toString((int) n) : Float.toString(n)) + "\u00b0";
    }
}