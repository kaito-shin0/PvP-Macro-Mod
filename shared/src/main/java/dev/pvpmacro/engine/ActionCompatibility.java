package dev.pvpmacro.engine;

import java.util.List;

import static dev.pvpmacro.engine.ActionType.*;

/** Conservative, data-only checks for action groups that start in the same client tick. */
public final class ActionCompatibility {
    private ActionCompatibility() {}

    /** Empty means the enabled members can share one execution stage. */
    public static String conflict(MacroAction group) {
        if (group == null || group.type != PARALLEL) return "This action is not a parallel group.";
        List<MacroAction> children = group.children;
        if (children == null) return "The group has no action list. Reopen and save the group.";

        int hotbarWrites = 0, attacks = 0, uses = 0;
        int selectedSlot = -1;
        boolean relativeHotbar = false, restoreCamera = false, pitch = false, yaw = false;
        String notification = null;
        for (MacroAction action : children) {
            if (action == null || !action.enabled) continue;
            if (action.type == null) return "A group member has no action type. Edit or remove that member.";
            if (action.type == PARALLEL) {
                return "Parallel groups cannot be nested. Move the inner actions into this group or run the groups one after another.";
            }
            if (action.type == FINISH) {
                return "Stop macro cannot run inside a group. Move Stop macro after the group.";
            }
            if (action.type.hold() && action.durationMs == 0) {
                return "A held input needs a finite duration inside a group. Set a duration or use a sequential Hold and Release.";
            }

            if (action.type == SELECT_SLOT) {
                if (relativeHotbar || (selectedSlot >= 0 && selectedSlot != action.slot)) {
                    return "Different hotbar selections would overwrite each other. Keep one selection (or identical slot choices) in this group, or place them sequentially.";
                }
                selectedSlot = action.slot;
                hotbarWrites++;
            } else if (action.type == NEXT_SLOT || action.type == PREVIOUS_SLOT) {
                if (hotbarWrites > 0) {
                    return "Relative and direct hotbar selections conflict. Keep one selection in this group or place them sequentially.";
                }
                relativeHotbar = true;
                hotbarWrites++;
            }
            if (action.type == ATTACK || action.type == HOLD_ATTACK || action.type == RELEASE_ATTACK) {
                if (++attacks > 1) {
                    return "Multiple Attack input changes in one group conflict. Keep one Attack action here or separate them sequentially.";
                }
            }
            if (action.type == USE_ITEM || action.type == HOLD_USE || action.type == RELEASE_USE) {
                if (++uses > 1) {
                    return "Multiple Use input changes in one group conflict. Keep one Use action here or separate them sequentially.";
                }
            }
            if (action.type == NOTIFY) {
                if (notification != null && !notification.equals(action.message)) {
                    return "Different notifications share one on-screen message area. Use one message per group or place them sequentially.";
                }
                notification = action.message;
            }

            if (action.type == RESTORE_CAMERA) restoreCamera = true;
            float vertical = action.type.turn() ? action.vertical() : 0;
            float horizontal = action.type.turn() ? action.horizontal() : 0;
            if (vertical != 0) {
                if (pitch) return "Two camera actions change the vertical axis. Use one vertical move or run them sequentially.";
                pitch = true;
            }
            if (horizontal != 0) {
                if (yaw) return "Two camera actions change the horizontal axis. Use one horizontal move or run them sequentially.";
                yaw = true;
            }
        }
        if (restoreCamera && (pitch || yaw)) {
            return "Restore camera conflicts with a camera move in the same group. Run Restore camera before or after the group.";
        }
        return "";
    }

}
