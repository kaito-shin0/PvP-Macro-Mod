package dev.pvpmacro.ui;

import dev.pvpmacro.ClientCompat;
import dev.pvpmacro.Hotkeys;
import dev.pvpmacro.PvpMacroClient;
import dev.pvpmacro.config.ConfigStore;
import dev.pvpmacro.engine.MacroEngine;
import dev.pvpmacro.engine.MacroProfile;
import dev.pvpmacro.engine.Preview;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;

abstract class EditorScreen extends ActionsScreen {
    private record Location(Page page, int offset) {}
    private final ArrayDeque<Location> history = new ArrayDeque<>();
    private final MacroEngine game;
    private Preview preview;
    private List<Path> imports = List.of();

    protected EditorScreen(Screen parent, ConfigStore store, Hotkeys keys, MacroEngine game) {
        super(parent, store, keys);
        this.game = game;
    }

    @Override public void removed() {
        super.removed();
        if (preview != null) {
            preview.engine.cancel("Preview screen left");
            preview = null;
        }
        logLines = null;
    }

    @Override protected void content() {
        label(x, top + 7 + (size - 8) / 2, fit("PvP Macro  /  " + page.title, w - 104), WHITE);
        button(x + w - 96, top + 6, 96, config.advanced ? "Mode: Advanced" : "Mode: Beginner",
                "Switch views. Advanced adds timing, hold-to-run, camera defaults and logs. Your steps stay the same.", () -> {
                    config.advanced = !config.advanced;
                    offset = 0;
                    changed();
                    say(config.advanced ? "Advanced controls shown" : "Beginner controls shown");
                });
        switch (page) {
            case EDITOR -> editor();
            case GROUPS -> groups();
            case SEQUENTIAL -> sequential();
            case TYPES -> types();
            case STEP -> step();
            case PARALLEL -> parallel();
            case PROFILES -> profiles();
            case PROFILE -> profile();
            case SETTINGS -> settings();
            case TIMING -> timing();
            case CAMERA -> camera();
            case IMPORT -> exchange();
            case TEST -> preview();
            case LOG -> logs();
        }
        int col = (navWidth() - 8) / 3;
        int y = top + size + 10;
        tab(x, y, col, Page.EDITOR, "Editor", "Build this profile's sequence");
        tab(x + col + 4, y, col, Page.PROFILES, "Profiles", "Manage and share your macros");
        tab(x + 2 * col + 8, y, col, Page.SETTINGS, "Settings", "Change global keys and notifications");
        int unit = (w - 12) / 5;
        button(x, footer, unit, "Back", "Return to the previous screen", this::onClose);
        button(x + unit + 4, footer, unit, "Apply", "Recheck the current bindings", this::apply);
        button(x + 2 * unit + 8, footer, unit, "Save", "Save this profile and return", () -> {
            save();
            if (store.failure().isEmpty()) leave();
        });
        button(x + 3 * unit + 12, footer, w - 3 * unit - 12, "Reset to Defaults", "Reset only the selected profile", this::reset);
    }

    private void tab(int x, int y, int w, Page target, String name, String help) {
        button(x, y, w, name, help, () -> root(target)).active = page != target;
        if (page == target) markTab(x, w);
    }

    private void apply() {
        save();
        store.acknowledge();
        String problem = profile.key.isEmpty() ? "No key assigned yet" : keys.conflict(profile.key, profile, null);
        say(problem.isEmpty() ? "Applied and saved" : "Saved. " + problem);
    }

    private void reset() {
        confirm("Reset this profile?", "Clear actions, keys and options for " + profile.name + " only?", () -> {
            config.resetActive();
            save();
            root(Page.EDITOR);
        });
    }

    @Override protected String runtimeCompatibilityWarning(dev.pvpmacro.engine.MacroAction group) {
        return game.parallelWarning(group);
    }

    @Override protected void go(Page next) {
        history.push(new Location(page, offset));
        show(next, 0);
    }

    @Override protected void root(Page next) {
        history.clear();
        if (next != Page.PARALLEL) resetActionContext();
        show(next, 0);
    }

    private void show(Page next, int scroll) {
        if (next == Page.EDITOR) resetActionContext();
        if (preview != null && next != Page.TEST) {
            preview.engine.cancel("Left preview");
            preview = null;
        }
        page = next;
        offset = scroll;
        refresh();
    }

    @Override protected void back() {
        if (!history.isEmpty()) {
            Location location = history.pop();
            show(location.page(), location.offset());
        } else if (page != Page.EDITOR) root(Page.EDITOR);
        else if (store.save()) leave();
        else confirm("Leave with unsaved changes?", "Saving failed. Export a copy first or leave with changes only in memory.", this::leave);
    }

    private void profiles() {
        info("Tap a name to load it, or Manage to change it.");
        pair("+ Create New Profile", "Start with no actions", () -> field("New profile", "Give your macro a name. You can change it later.", "", 60, false, name -> {
            config.add(new MacroProfile(name));
            root(Page.EDITOR);
        }), "Import profile", "Read from config/pvpmacro/exchange/", this::findImports);
        for (MacroProfile p : config.profiles) row(y -> {
            int manage = Math.min(83, w / 4);
            String name = (p == profile ? "> " : "") + p.name + (p.key.isEmpty() ? "" : "  [" + Hotkeys.label(p.key) + "]");
            button(x, y, w - manage - 50, name, p.actions.size() + " actions. " + p.description, () -> select(p, true));
            button(x + w - manage - 46, y, manage, "Manage", "Edit, duplicate, export or delete", () -> select(p, false));
            button(x + w - 42, y, 42, p.enabled ? "On" : "Off", "Allow this key to run the macro", () -> {
                String old = config.selected;
                config.selected = p.id;
                p.enabled = !p.enabled;
                save();
                config.selected = old;
                changed();
            });
        });
    }

    private void select(MacroProfile p, boolean edit) {
        config.selected = p.id;
        save();
        if (edit) root(Page.EDITOR); else go(Page.PROFILE);
    }

    private void profile() {
        info(profile.name + "   /   " + profile.actions.size() + " actions");
        pair("Edit sequence", "Open this profile in the editor", () -> root(Page.EDITOR), "Rename profile", "Change the name", () ->
                field("Rename profile", "Use a name that tells you what this macro does.", profile.name, 60, false, name -> {
                    if (!name.equalsIgnoreCase(profile.name)) profile.name = config.unique(name);
                    else profile.name = name;
                }));
        String conflict = profile.key.isEmpty() ? "" : keys.conflict(profile.key, profile, null);
        full(conflict.isEmpty() ? "Activation key: " + Hotkeys.label(profile.key) : "Rebind: " + conflict,
                "Choose a unique key for this profile", () -> bind("Activation key", null));
        pair("Profile: " + flag(profile.enabled), "Disable the key without losing your work", () -> { profile.enabled = !profile.enabled; changed(); },
                "Duplicate", "Make a copy without sharing its key", () -> {
                    config.duplicate(profile);
                    changed();
                    say("Copied. Choose a new activation key.");
                });
        if (config.advanced || profile.holdToRun) {
            full(profile.holdToRun ? "Trigger: Hold key" : "Trigger: Press once", "Hold runs once and stops on release. Press once runs to the end.", () -> {
                profile.holdToRun = !profile.holdToRun;
                changed();
            });
        }
        pair("Timing", "Set waits for this profile", () -> go(Page.TIMING), "Camera", "Adjust movement and restoration", () -> go(Page.CAMERA));
        full(profile.description.isEmpty() ? "Add description" : profile.description, "Optional short reminder", () ->
                field("Profile description", "What does this profile do? Optional.", profile.description, 160, true, value -> profile.description = value));
        pair("Export profile", "Write a new JSON file to config/pvpmacro/exchange/", this::exportProfile,
                "Delete profile", "Remove only this profile", () -> confirm("Delete profile?", "Delete " + profile.name + " and its steps?", () -> {
                    try {
                        store.deleteActive();
                        keys.refresh();
                        root(Page.PROFILES);
                    } catch (IOException | RuntimeException error) { refresh(); say("Not deleted: " + error.getMessage()); }
                }));
    }

    private void exportProfile() {
        try { say("Saved in exchange/: " + store.exportActive()); }
        catch (IOException | RuntimeException error) { say("Export failed: " + error.getMessage()); }
    }

    private void findImports() {
        try { imports = store.imports(); go(Page.IMPORT); }
        catch (IOException | RuntimeException error) { say("Cannot open exchange: " + error.getMessage()); }
    }

    private void exchange() {
        info("Put profile JSON files in config/pvpmacro/exchange/");
        if (imports.isEmpty()) full("No files found. Tap to refresh.", "Check the exchange directory", () -> {
            try { imports = store.imports(); refresh(); } catch (IOException ex) { say("Cannot read imports"); }
        });
        for (Path file : imports) full(file.getFileName().toString(), "Import as a new profile without replacing any existing one", () -> {
            try {
                MacroProfile p = store.readImport(file);
                String conflict = p.key.isEmpty() ? "" : keys.conflict(p.key, null, null);
                if (!conflict.isEmpty()) p.key = "";
                confirm("Import as new profile?", p.name + " / " + p.actions.size() + " steps. " +
                        (conflict.isEmpty() ? "Review before enabling." : "Key cleared: " + conflict), () -> {
                    p.enabled = false;
                    config.add(p);
                    save();
                    root(Page.EDITOR);
                    say("Imported disabled. Review before turning on.");
                });
            } catch (RuntimeException | IOException ex) { say("Import rejected: " + ex.getMessage()); }
        });
    }

    private static String flag(boolean value) { return value ? "On" : "Off"; }

    private void settings() {
        info("Global settings affect all profiles. Keys are saved in Controls.");
        pair("Macros: " + flag(config.enabled), "Allow profiles to run", () -> { config.enabled = !config.enabled; changed(); },
                "Notifications: " + flag(config.notifications), "Show reminders and completion messages. Warnings stay on.", () -> {
                    config.notifications = !config.notifications;
                    changed();
                });
        global("Open settings", keys.editor(), "Opens the editor from gameplay, title or pause.");
        global("Emergency stop", keys.emergency(), "Immediately release all macro inputs and stop.");
        global("Stop after action", keys.graceful(), "Wait for this action, then end safely.");
        pair("Live status: " + flag(config.showHud), "Show progress while in your world", () -> { config.showHud = !config.showHud; changed(); },
                "Minecraft Controls", "Change your Minecraft bindings", () -> ClientCompat.openScreen(minecraft, new KeyBindsScreen(this, minecraft.options) {
                    @Override public boolean isPauseScreen() { return EditorScreen.this.isPauseScreen(); }
                }));
        pair("Profile timing", "For " + profile.name, () -> go(Page.TIMING), "Profile camera", "For " + profile.name, () -> go(Page.CAMERA));
        if (config.advanced) full("Recent activity", "Local step log for this game session", () -> go(Page.LOG));
    }

    private void global(String name, KeyMapping mapping, String help) {
        String warning = keys.conflict(mapping.saveString(), null, mapping);
        String binding = mapping.getTranslatedKeyMessage().getString();
        full(name + ": " + binding + (warning.isEmpty() ? "" : "  /  " + warning), help, () -> bind(name, mapping));
    }

    private void timing() {
        info(profile.name + ": 1000 ms = 1 second. Actions run on ticks.");
        time("Before starting", "Wait this long after the activation key.", profile.startMs, 60000, n -> profile.startMs = n);
        time("Between actions", "Extra pause between steps, in addition to their own waits.", profile.betweenMs, 60000, n -> profile.betweenMs = n);
        time("After using items", "Wait a little longer after right-click and hold use.", profile.afterUseMs, 60000, n -> profile.afterUseMs = n);
        if (config.advanced) {
            time("Default for new waits", "Changing this does not change existing Wait steps.", profile.defaultDelayMs, 60000, n -> profile.defaultDelayMs = n);
            time("Delay variation (+/-)", "Randomly vary the extra wait after each step. 0 keeps timing fixed.", profile.jitterMs, 1000, n -> profile.jitterMs = n);
        }
    }

    private void camera() {
        info("Moves start at your current view. Untouched axes stay free.");
        angle("Camera Vertical Movement", "Controls how far the camera moves up or down from its current direction. For new turns only.",
                profile.defaultPitchOffset, -180, 180, n -> profile.defaultPitchOffset = n);
        time("Duration for new turns", "0 is instant. Each action can have a different speed.", profile.defaultCameraMs, 60000, n -> profile.defaultCameraMs = n);
        full("Restore on finish: " + flag(profile.restoreOnFinish), "Return moved axes to their start values. Cancel always restores while in the same world.", () -> {
            profile.restoreOnFinish = !profile.restoreOnFinish;
            changed();
        });
        if (config.advanced) row(y -> label(x, y + 6, fit("Vertical limit: +/-90 degrees. Positive = down or right.", w), MUTED));
    }

    private void preview() {
        info("Simulation only. No player movement or game input.");
        if (preview == null) preview = new Preview(config);
        pair("Start preview", "Test the sequence without activating it", () -> {
            if (!preview.engine.isActive()) preview = new Preview(config);
            preview.engine.start(profile, PvpMacroClient.now());
        }, "Stop preview", "Cancel this simulation", () -> preview.engine.cancel("Preview stopped"));
        full("Stop after action", "Finish the simulated step, then stop", () -> preview.engine.stop());
        if (config.advanced) full("Preview log", "See each simulated action", () -> {
            logLines = preview.engine.logs();
            go(Page.LOG);
        });
    }

    private List<String> logLines;
    private void logs() {
        info("Newest entry first");
        var list = logLines == null ? game.logs() : logLines;
        if (list.isEmpty()) row(y -> label(x, y + 5, "No activity yet.", MUTED));
        for (String entry : list.reversed()) row(y -> label(x, y + 5, fit(entry, w), WHITE));
    }

    @Override public void tick() {
        super.tick();
        if (page == Page.TEST && preview != null) preview.engine.tick(PvpMacroClient.now());
        if (page != Page.LOG) logLines = null;
    }

    @Override protected boolean handleKeyPressed(int keyCode, int scanCode, int modifiers) {
        if (page == Page.TEST && preview != null && preview.engine.isActive()
                && ClientCompat.matches(keys.emergency(), keyCode, scanCode, modifiers)) {
            preview.engine.cancel("Preview stopped");
            return true;
        }
        return super.handleKeyPressed(keyCode, scanCode, modifiers);
    }

    @Override protected String status() {
        if (page == Page.TEST && preview != null) {
            var e = preview.engine;
            if (!e.blocked(PvpMacroClient.now()).isEmpty()) return e.blocked(PvpMacroClient.now());
            return (e.isActive() ? e.cursor() + "/" + e.totalSteps() + "  " : "") + e.message() + "  |  Slot " + preview.slot()
                    + "  View " + Math.round(preview.pitch()) + "/" + Math.round(preview.yaw());
        }
        return (config.enabled ? "On" : "Off") + "  |  No macro running  |  " +
                (keys.emergency().isUnbound() ? "Set an emergency key" : "Emergency: " + keys.emergency().getTranslatedKeyMessage().getString());
    }
}