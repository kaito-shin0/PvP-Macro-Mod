package dev.pvpmacro.ui;

import dev.pvpmacro.Hotkeys;
import dev.pvpmacro.config.ConfigStore;
import dev.pvpmacro.engine.ActionType;
import dev.pvpmacro.engine.MacroAction;
import net.minecraft.client.gui.screens.Screen;

import java.util.Collections;

import static dev.pvpmacro.engine.ActionType.*;

abstract class ActionsScreen extends FormScreen {
    protected enum Page {
        EDITOR("Macro Editor"), PROFILES("Profiles"), SETTINGS("Settings"), PROFILE("Profile settings"),
        GROUPS("Add Action"), TYPES("Choose an action"), STEP("Edit action"), TIMING("Timing"),
        CAMERA("Camera"), IMPORT("Import profile"), TEST("Test preview"), LOG("Recent activity");
        final String title;
        Page(String title) { this.title = title; }
    }
    protected Page page = Page.EDITOR;
    protected int selected;
    private ActionType.Group group;
    private boolean replacing;

    protected ActionsScreen(Screen parent, ConfigStore store, Hotkeys keys) { super(parent, store, keys); }
    protected abstract void go(Page page);
    protected abstract void root(Page page);

    private void choose(boolean replace) { replacing = replace; go(Page.GROUPS); }

    protected void editor() {
        info(profile.enabled ? "Tap the profile name for keys, timing and camera." : "Profile disabled. Tap Off to enable it.");
        row(y -> {
            int keyWidth = Math.min(94, w / 3);
            int end = x + w;
            button(x, y, w - keyWidth - 50, profile.name + "  >", "Open this profile's settings", () -> go(Page.PROFILE));
            button(end - keyWidth - 46, y, keyWidth, Hotkeys.label(profile.key), "Activation key for this profile", () -> bind("Activation key", null));
            button(end - 42, y, 42, profile.enabled ? "On" : "Off", "Allow this profile to run", () -> {
                profile.enabled = !profile.enabled;
                changed();
            });
        });
        if (profile.actions.isEmpty()) {
            String empty = "No actions added yet. Start creating your own macro!";
            if (count >= 4) artRows(Math.min(count - 3, 3));
            row(y -> {
                if (font.width(empty) <= w) center(x + w / 2, y + (size - 8) / 2, empty, WHITE);
                else {
                    center(x + w / 2, y, "No actions added yet.", WHITE);
                    center(x + w / 2, y + 10, "Start creating your own macro!", LILAC);
                }
            });
            row(y -> {
                int buttonWidth = Math.min(w, 194);
                button(x + (w - buttonWidth) / 2, y, buttonWidth, "+ Add Action", "Choose what the first step does", () -> choose(false));
            });
            return;
        }
        pair("+ Add Action", "Add one step", () -> choose(false), "Test preview", "Simulate without sending game input", () -> go(Page.TEST));
        for (int i = 0; i < profile.actions.size(); i++) {
            int index = i;
            MacroAction a = profile.actions.get(i);
            row(y -> {
                int side = Math.max(25, size);
                int end = x + w;
                int editWidth = w - side * 2 - 51;
                String name = (index < 9 ? "0" : "") + (index + 1) + "  " + a.title();
                String help = a.type.help + "\nExtra wait: " + a.delayAfterMs + " ms. Tap to edit.";
                button(x, y, editWidth, name, help, () -> { selected = index; go(Page.STEP); });
                button(x + editWidth + 4, y, 39, a.enabled ? "On" : "Off", "Skip or include this step", () -> {
                    a.enabled = !a.enabled;
                    changed();
                });
                button(end - 2 * side - 4, y, side, "\u2191", "Move up", () -> move(index, -1)).active = index > 0;
                button(end - side, y, side, "\u2193", "Move down", () -> move(index, 1)).active = index + 1 < profile.actions.size();
            });
        }
    }

    private void move(int index, int by) {
        int dest = index + by;
        if (dest < 0 || dest >= profile.actions.size()) return;
        Collections.swap(profile.actions, index, dest);
        selected = dest;
        if (page == Page.EDITOR) {
            if (dest + 2 < offset) offset--;
            else if (dest + 2 >= offset + count) offset++;
        }
        changed();
    }

    protected void groups() {
        info(replacing ? "Pick a new type for this step." : "What should this step do?");
        full("Hotbar   /   Select or switch slots", "Use one of the nine slots", () -> types(Group.HOTBAR));
        full("Mouse   /   Attack or use", "Click, hold or release", () -> types(Group.MOUSE));
        full("Camera   /   Look around", "Move from your current view", () -> types(Group.CAMERA));
        pair("Timing", "Wait before the next action", () -> types(Group.TIMING), "Utility", "Show a message or stop", () -> types(Group.UTILITY));
    }

    private void types(Group value) { group = value; go(Page.TYPES); }

    protected void types() {
        info(group.title + ": tap an action, then change its details.");
        for (var type : values()) if (type.group == group) full(type.title, type.help, () -> {
            var next = new MacroAction(type, profile);
            if (replacing) {
                confirm("Replace action?", "Type-specific values will reset. Your note and extra wait stay.", () -> {
                    var old = profile.actions.set(selected, next);
                    next.note = old.note;
                    next.enabled = old.enabled;
                    next.delayAfterMs = type == FINISH ? 0 : old.delayAfterMs;
                    showStep();
                });
            } else {
                selected = profile.actions.size();
                if (type != FINISH) {
                    for (int i = 0; i < profile.actions.size(); i++) {
                        if (profile.actions.get(i).type == FINISH && profile.actions.get(i).enabled) { selected = i; break; }
                    }
                }
                profile.actions.add(selected, next);
                showStep();
            }
        });
    }

    private void showStep() {
        save();
        root(Page.EDITOR);
        offset = Math.max(0, 3 + selected - count);
        go(Page.STEP);
    }

    protected void step() {
        MacroAction a = profile.actions.get(selected);
        ActionType type = a.type;
        info("Step " + (selected + 1) + " of " + profile.actions.size() + "   /   " + type.title);
        pair(a.enabled ? "Step: On" : "Step: Off", "Skip without deleting", () -> { a.enabled = !a.enabled; changed(); },
                "Change action", type.help, () -> choose(true));
        if (type == SELECT_SLOT) {
            full("Hotbar slot: " + a.slot, type.help, () -> number("Hotbar slot", type.help, a.slot, 1, 9, 1, false, n -> a.slot = n.intValue()));
        }
        if (type == ROTATE_PITCH) {
            angle("Camera Vertical Movement", "Move up (-) or down (+) from your current view. 0 keeps this direction.", a.pitch, -180, 180, n -> a.pitch = n);
            angle("Camera Horizontal Movement", "Turn left (-) or right (+) from where you are looking.", a.yaw, -360, 360, n -> a.yaw = n);
        } else if (type == MOVE_DOWN || type == MOVE_UP) {
            angle("Camera Vertical Movement", type.help, Math.abs(a.pitch), 0, 180, n -> a.pitch = n);
        } else if (type == MOVE_LEFT || type == MOVE_RIGHT) {
            angle("Camera Horizontal Movement", type.help, Math.abs(a.yaw), 0, 360, n -> a.yaw = n);
        }
        if (type.timed()) {
            String title = type.hold() ? "Hold for" : type.turn() ? "Move over" : "Wait for";
            String hint = type.hold() ? "0 holds until a release step or the end. 1000 ms = 1 second." : type.turn() ? "0 turns instantly. Larger numbers make the turn slower." : type.help;
            time(title, hint, a.durationMs, 60000, n -> a.durationMs = n);
        }
        if (type == NOTIFY) full("Message: " + a.message, type.help, () -> field("Notification", type.help, a.message, 120, false, s -> a.message = s));
        if (type != FINISH) time("Wait after action", "Extra time after this step. 1000 ms is one second.", a.delayAfterMs, 60000, n -> a.delayAfterMs = n);
        full(a.note.isEmpty() ? "Add a label or note" : "Label: " + a.note, "Name this step to find it easily", () ->
                field("Action label", "Leave this blank to use the action's own name.", a.note, 120, true, s -> a.note = s));
        if (profile.actions.size() > 1) row(y -> {
            int width = (w - 4) / 2;
            button(x, y, width, "Move up", "Move one position earlier", () -> move(selected, -1)).active = selected > 0;
            button(x + width + 4, y, width, "Move down", "Move one position later", () -> move(selected, 1)).active = selected + 1 < profile.actions.size();
        });
        pair("Duplicate", "Insert a copy after this action", () -> {
            profile.actions.add(++selected, a.copy());
            showStep();
        }, "Delete action", "Remove this action", () -> confirm("Delete action?", "Remove step " + (selected + 1) + ": " + a.title(), () -> {
            profile.actions.remove(selected);
            save();
            root(Page.EDITOR);
        }));
    }
}