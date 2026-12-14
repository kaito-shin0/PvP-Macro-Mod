package dev.pvpmacro.ui;

import dev.pvpmacro.Hotkeys;
import dev.pvpmacro.config.ConfigStore;
import dev.pvpmacro.engine.ActionCompatibility;
import dev.pvpmacro.engine.ActionType;
import dev.pvpmacro.engine.MacroAction;
import net.minecraft.client.gui.screens.Screen;

import java.util.Collections;
import java.util.List;

import static dev.pvpmacro.engine.ActionType.*;

abstract class ActionsScreen extends FormScreen {
    protected enum Page {
        EDITOR("Macro Editor"), PROFILES("Profiles"), SETTINGS("Settings"), PROFILE("Profile settings"),
        GROUPS("Add Action"), SEQUENTIAL("Run One After Another"), TYPES("Choose an action"),
        STEP("Edit action"), PARALLEL("Parallel Action Group"), TIMING("Timing"),
        CAMERA("Camera"), IMPORT("Import profile"), TEST("Test preview"), LOG("Recent activity");
        final String title;
        Page(String title) { this.title = title; }
    }
    protected Page page = Page.EDITOR;
    protected int selected;
    protected int selectedChild;
    private ActionType.Group group;
    private boolean replacing;
    private boolean editingParallelChild;

    protected ActionsScreen(Screen parent, ConfigStore store, Hotkeys keys) { super(parent, store, keys); }
    protected abstract void go(Page page);
    protected abstract void root(Page page);
    protected String runtimeCompatibilityWarning(MacroAction group) { return ""; }

    protected void resetActionContext() {
        editingParallelChild = false;
        selectedChild = 0;
    }

    private void choose(boolean replace) {
        replacing = replace;
        go(editingParallelChild ? Page.SEQUENTIAL : Page.GROUPS);
    }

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
                button(x + (w - buttonWidth) / 2, y, buttonWidth, "+ Add Action", "Choose a sequential action or a Run Together group", () -> choose(false));
            });
            return;
        }
        pair("+ Add Action", "Choose sequential or Run Together", () -> choose(false), "Test preview", "Simulate without sending game input", () -> go(Page.TEST));
        for (int i = 0; i < profile.actions.size(); i++) {
            int index = i;
            MacroAction action = profile.actions.get(i);
            row(y -> {
                int side = Math.max(25, size);
                int end = x + w;
                int editWidth = w - side * 2 - 51;
                String prefix = action.type == PARALLEL ? "[RUN TOGETHER] " : "";
                String name = (index < 9 ? "0" : "") + (index + 1) + "  " + prefix + action.title();
                String help = action.type == PARALLEL
                        ? "Compatible group members start in one client tick.\nClick to edit this group's children and timing."
                        : action.type.help + "\nExtra wait: " + action.delayAfterMs + " ms. Tap to edit.";
                button(x, y, editWidth, name, help, () -> {
                    selected = index;
                    selectedChild = 0;
                    editingParallelChild = false;
                    if (action.type == PARALLEL) go(Page.PARALLEL); else go(Page.STEP);
                });
                button(x + editWidth + 4, y, 39, action.enabled ? "On" : "Off", "Skip or include this step", () -> {
                    action.enabled = !action.enabled;
                    changed();
                });
                button(end - 2 * side - 4, y, side, "\u2191", "Move up", () -> move(index, -1)).active = index > 0;
                button(end - side, y, side, "\u2193", "Move down", () -> move(index, 1)).active = index + 1 < profile.actions.size();
            });
        }
    }

    private List<MacroAction> currentActions() {
        if (!editingParallelChild) return profile.actions;
        MacroAction group = parentGroup();
        if (group.children == null) throw new IllegalStateException("Parallel group has no child list");
        return group.children;
    }

    private int currentIndex() { return editingParallelChild ? selectedChild : selected; }
    private void currentIndex(int index) { if (editingParallelChild) selectedChild = index; else selected = index; }
    private MacroAction currentAction() { return currentActions().get(currentIndex()); }
    private MacroAction parentGroup() { return profile.actions.get(selected); }

    private void addWarning(String message) {
        String remaining = "Warning: " + message;
        while (!remaining.isEmpty()) {
            String line = font.plainSubstrByWidth(remaining, w);
            if (line.isEmpty()) line = remaining.substring(0, 1);
            if (line.length() < remaining.length()) {
                int boundary = line.lastIndexOf(' ');
                if (boundary > 0) line = line.substring(0, boundary);
            }
            String visible = line;
            row(y -> label(x, y + 4, visible, WARN));
            remaining = remaining.substring(line.length()).stripLeading();
            if (!remaining.isEmpty()) remaining = "  " + remaining;
        }
    }

    private void move(int index, int by) {
        List<MacroAction> actions = currentActions();
        int dest = index + by;
        if (dest < 0 || dest >= actions.size()) return;
        Collections.swap(actions, index, dest);
        currentIndex(dest);
        if (page == Page.EDITOR || page == Page.PARALLEL) {
            if (dest + 2 < offset) offset--;
            else if (dest + 2 >= offset + count) offset++;
        }
        changed();
    }

    /** Choose whether a newly added top-level action runs alone in sequence or in a group. */
    protected void groups() {
        info("Choose how this new top-level step runs.");
        full("Run One After Another", "Add one action that finishes before the next macro step starts.", () -> {
            editingParallelChild = false;
            go(Page.SEQUENTIAL);
        });
        full("Run Together  /  Parallel Action Group", "Create a named group. Compatible members start during the same client tick.", this::addParallelGroup);
    }

    private void addParallelGroup() {
        MacroAction created = new MacroAction(PARALLEL, profile);
        if (replacing) {
            MacroAction old = profile.actions.set(selected, created);
            created.enabled = old.enabled;
            created.delayAfterMs = old.delayAfterMs;
        } else {
            selected = profile.actions.size();
            for (int i = 0; i < profile.actions.size(); i++) {
                MacroAction action = profile.actions.get(i);
                if (action.type == FINISH && action.enabled) { selected = i; break; }
            }
            profile.actions.add(selected, created);
        }
        selectedChild = 0;
        editingParallelChild = false;
        save();
        root(Page.PARALLEL);
    }

    /** Existing action categories, reached after choosing Run One After Another. */
    protected void sequential() {
        info(replacing ? "Choose the new action type. Existing values will reset." : "Add one sequential action.");
        full("Hotbar   /   Select or switch slots", "Use one of the nine slots", () -> types(Group.HOTBAR));
        full("Mouse   /   Attack or use", "Click, hold or release", () -> types(Group.MOUSE));
        full("Camera   /   Look around", "Move from your current view", () -> types(Group.CAMERA));
        pair("Timing", "Wait before the next action", () -> types(Group.TIMING), "Utility", "Show a message or stop", () -> types(Group.UTILITY));
    }

    private void types(ActionType.Group value) { group = value; go(Page.TYPES); }

    protected void types() {
        info(group.title + ": tap an action, then change its details.");
        for (ActionType type : values()) {
            if (type.group != group || type == PARALLEL || (editingParallelChild && type == FINISH)) continue;
            full(type.title, type.help, () -> {
                MacroAction next = new MacroAction(type, profile);
                if (replacing) {
                    confirm("Replace action?", "Type-specific values will reset. Your note and extra wait stay.", () -> {
                        MacroAction old = currentActions().set(currentIndex(), next);
                        next.note = old.note;
                        next.enabled = old.enabled;
                        next.delayAfterMs = type == FINISH ? 0 : old.delayAfterMs;
                        showStep();
                    });
                } else {
                    List<MacroAction> actions = currentActions();
                    int index = actions.size();
                    if (!editingParallelChild && type != FINISH) {
                        for (int i = 0; i < actions.size(); i++) {
                            if (actions.get(i).type == FINISH && actions.get(i).enabled) { index = i; break; }
                        }
                    }
                    actions.add(index, next);
                    currentIndex(index);
                    showStep();
                }
            });
        }
    }

    private void showStep() {
        save();
        if (editingParallelChild) {
            root(Page.PARALLEL);
            go(Page.STEP);
        } else if (currentAction().type == PARALLEL) {
            root(Page.PARALLEL);
        } else {
            root(Page.EDITOR);
            offset = Math.max(0, 3 + selected - count);
            go(Page.STEP);
        }
    }

    /** Add children to one group; children are parallel siblings, never nested groups. */
    protected void parallel() {
        editingParallelChild = true;
        MacroAction group = parentGroup();
        info("Run Together starts compatible members in the same client tick.");
        full("Group name: " + group.groupName, "Rename this group", () -> field("Parallel group name", "Choose a short name for this Run Together group.",
                group.groupName, 60, false, value -> group.groupName = value));
        full(group.description == null || group.description.isEmpty() ? "Add group description" : "Description: " + group.description,
                "Optional note describing the purpose of this group", () -> field("Group description", "Optional reminder for this group.",
                        group.description == null ? "" : group.description, 160, true, value -> group.description = value));
        pair("Start wait: " + group.startDelayMs + " ms", "Delay before all members start", () ->
                        time("Group start wait", "Wait before starting all enabled members together.", group.startDelayMs, 60000, n -> group.startDelayMs = n),
                "Wait after group: " + group.delayAfterMs + " ms", "Wait after every member has completed", () ->
                        time("Wait after group", "Applied only after all enabled members and their own waits finish.", group.delayAfterMs, 60000, n -> group.delayAfterMs = n));
        pair(group.enabled ? "Group: On" : "Group: Off", "Skip or include this entire group", () -> { group.enabled = !group.enabled; changed(); },
                "+ Add Parallel Action", "Add a member that starts with its siblings", () -> {
                    editingParallelChild = true;
                    selectedChild = group.children.size();
                    choose(false);
                });
        pair("Duplicate group", "Insert a full copy after this group", () -> {
                    int next = selected + 1;
                    profile.actions.add(next, group.copy());
                    selected = next;
                    selectedChild = 0;
                    editingParallelChild = false;
                    save();
                    root(Page.PARALLEL);
                }, "Delete group", "Remove this group and all its members", () -> confirm("Delete this group?",
                        "Remove '" + group.groupName + "' and all of its parallel members?", () -> {
                            profile.actions.remove(selected);
                            selectedChild = 0;
                            save();
                            root(Page.EDITOR);
                        }));

        String conflict = ActionCompatibility.conflict(group);
        if (conflict.isEmpty()) conflict = runtimeCompatibilityWarning(group);
        if (!conflict.isEmpty()) addWarning(conflict);
        if (group.children.isEmpty()) row(y -> label(x, y + 5, "No actions in this group yet.", MUTED));
        for (int i = 0; i < group.children.size(); i++) {
            int index = i;
            MacroAction action = group.children.get(i);
            row(y -> {
                int side = Math.max(25, size);
                int end = x + w;
                int editWidth = w - side * 2 - 51;
                String name = "   \u2514 " + (index + 1 < 10 ? "0" : "") + (index + 1) + "  " + action.title();
                String hint = action.type.help + "\nDuration: " + action.durationMs + " ms; own wait: " + action.delayAfterMs + " ms.";
                button(x, y, editWidth, name, hint, () -> {
                    selectedChild = index;
                    editingParallelChild = true;
                    go(Page.STEP);
                });
                button(x + editWidth + 4, y, 39, action.enabled ? "On" : "Off", "Include or skip this member", () -> {
                    action.enabled = !action.enabled;
                    changed();
                });
                button(end - 2 * side - 4, y, side, "\u2191", "Move earlier within the group", () -> move(index, -1)).active = index > 0;
                button(end - side, y, side, "\u2193", "Move later within the group", () -> move(index, 1)).active = index + 1 < group.children.size();
            });
        }
    }

    protected void step() {
        MacroAction action = currentAction();
        ActionType type = action.type;
        int number = currentIndex() + 1;
        int total = currentActions().size();
        info((editingParallelChild ? "Parallel member " : "Step ") + number + " of " + total + "   /   " + type.title);
        pair(action.enabled ? "Step: On" : "Step: Off", "Skip without deleting", () -> { action.enabled = !action.enabled; changed(); },
                "Change action", type.help, () -> choose(true));
        if (type == SELECT_SLOT) {
            full("Hotbar slot: " + action.slot, type.help, () -> number("Hotbar slot", type.help, action.slot, 1, 9, 1, false, n -> action.slot = n.intValue()));
        }
        if (type == ROTATE_PITCH) {
            angle("Camera Vertical Movement", "Move up (-) or down (+) from your current view. 0 keeps this direction.", action.pitch, -180, 180, n -> action.pitch = n);
            angle("Camera Horizontal Movement", "Turn left (-) or right (+) from where you are looking.", action.yaw, -360, 360, n -> action.yaw = n);
        } else if (type == MOVE_DOWN || type == MOVE_UP) {
            angle("Camera Vertical Movement", type.help, Math.abs(action.pitch), 0, 180, n -> action.pitch = n);
        } else if (type == MOVE_LEFT || type == MOVE_RIGHT) {
            angle("Camera Horizontal Movement", type.help, Math.abs(action.yaw), 0, 360, n -> action.yaw = n);
        }
        if (type.timed()) {
            String title = type.hold() ? "Hold for" : type.turn() ? "Move over" : "Wait for";
            String hint = type.hold()
                    ? editingParallelChild ? "Parallel groups require a finite hold duration. Set a value above 0; zero holds are sequential-only." : "0 holds until a release step or the end. 1000 ms = 1 second."
                    : type.turn() ? "0 turns instantly. Larger numbers make the turn slower." : type.help;
            time(title, hint, action.durationMs, 60000, n -> action.durationMs = n);
        }
        if (type == NOTIFY) full("Message: " + action.message, type.help, () -> field("Notification", type.help, action.message, 120, false, value -> action.message = value));
        if (type != FINISH) time("Wait after action", "Extra time after this action. 1000 ms is one second.", action.delayAfterMs, 60000, n -> action.delayAfterMs = n);
        full(action.note.isEmpty() ? "Add a label or note" : "Label: " + action.note, "Name this step to find it easily", () ->
                field("Action label", "Leave this blank to use the action's own name.", action.note, 120, true, value -> action.note = value));
        if (total > 1) row(y -> {
            int width = (w - 4) / 2;
            button(x, y, width, "Move up", editingParallelChild ? "Move earlier in this group" : "Move one position earlier",
                    () -> move(currentIndex(), -1)).active = currentIndex() > 0;
            button(x + width + 4, y, width, "Move down", editingParallelChild ? "Move later in this group" : "Move one position later",
                    () -> move(currentIndex(), 1)).active = currentIndex() + 1 < total;
        });
        pair("Duplicate", "Insert a copy after this action", () -> {
            int next = currentIndex() + 1;
            currentActions().add(next, action.copy());
            currentIndex(next);
            showStep();
        }, "Delete action", "Remove this action", () -> confirm("Delete action?", "Remove member " + number + ": " + action.title(), () -> {
            currentActions().remove(currentIndex());
            save();
            root(editingParallelChild ? Page.PARALLEL : Page.EDITOR);
        }));
    }
}
