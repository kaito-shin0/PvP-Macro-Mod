package dev.pvpmacro.engine;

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

    public MacroAction() {}

    public MacroAction(ActionType type, MacroProfile profile) {
        this.type = type;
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
            default -> type.title;
        };
    }

    public static String degrees(float n) {
        return (n == (int) n ? Integer.toString((int) n) : Float.toString(n)) + "\u00b0";
    }
}