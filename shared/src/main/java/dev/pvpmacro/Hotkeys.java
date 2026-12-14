package dev.pvpmacro;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pvpmacro.engine.ControllerConfig;
import dev.pvpmacro.engine.MacroEngine;
import dev.pvpmacro.engine.MacroProfile;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Global keys live in Controls. Reusable vanilla mappings for profiles are owned by their JSON files. */
public final class Hotkeys {
    private final ControllerConfig config;
    private final List<Press> slots = new ArrayList<>();
    private final List<Press> active = new ArrayList<>();
    private final Press editor = global("settings", InputConstants.KEY_B);
    private final Press emergency = global("emergency", InputConstants.KEY_Z);
    private final Press graceful = global("finish_step", InputConstants.KEY_N);
    private Press held;

    public Hotkeys(ControllerConfig config) {
        this.config = config;
        refresh();
    }

    private Press global(String name, int code) {
        return new Press("key.pvpmacro." + name, code, true);
    }

    public KeyMapping editor() { return editor.mapping; }
    public KeyMapping emergency() { return emergency.mapping; }
    public KeyMapping graceful() { return graceful.mapping; }

    /** A small wrapper keeps shared profile logic independent of version-specific key categories. */
    private static final class Press {
        final KeyMapping mapping;
        boolean edge;
        MacroProfile profile;

        Press(String name, int code, boolean register) {
            mapping = KeyDefaults.createPressMapping(name, code, register, () -> edge = true);
        }

        boolean poll() {
            // A short launcher tap may be released before the tick. Drain repeats, never replay them.
            boolean clicked = false;
            while (mapping.consumeClick()) clicked = true;
            boolean result = clicked && edge;
            edge = false;
            return result;
        }
    }

    public static InputConstants.Key parse(String key) {
        if (key == null || !key.startsWith("key.keyboard.") || key.matches("key\\.keyboard\\.-?[0-9]{2,}")) return null;
        try {
            InputConstants.Key result = InputConstants.getKey(key);
            return result.getType() == KeyDefaults.inputType() && result.getName().equals(key)
                    && !result.equals(InputConstants.UNKNOWN) && result.getValue() >= 0 && result.getValue() != InputConstants.KEY_ESCAPE ? result : null;
        } catch (IllegalArgumentException ignored) { return null; }
    }

    public static String label(String key) {
        if (key.isEmpty()) return "Set key";
        var parsed = parse(key);
        return parsed == null ? "Rebind" : parsed.getDisplayName().getString();
    }

    public void refresh() {
        active.clear();
        int i = 0;
        for (MacroProfile p : config.profiles) {
            var key = parse(p.key);
            if (key == null || !p.enabled) continue;
            // Reuse a bounded set of vanilla mappings so deletes/re-imports cannot grow the registry.
            if (slots.size() <= i) slots.add(new Press("key.pvpmacro.slot." + i, InputConstants.UNKNOWN.getValue(), false));
            Press binding = slots.get(i++);
            binding.poll();
            binding.mapping.setDown(false);
            binding.mapping.setKey(key);
            binding.profile = p;
            active.add(binding);
        }
        for (; i < slots.size(); i++) {
            Press unused = slots.get(i);
            unused.profile = null;
            unused.mapping.setDown(false);
            unused.mapping.setKey(InputConstants.UNKNOWN);
            unused.poll();
        }
        KeyMapping.resetMapping();
    }

    public String conflict(String key, MacroProfile except, KeyMapping changing) {
        if (parse(key) == null) return "Choose a keyboard key";
        var owner = config.owner(key, except);
        if (owner != null) return "Already used by " + owner.name;
        return gameConflict(key, changing);
    }

    private static String gameConflict(String key, KeyMapping changing) {
        for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
            // F3 combinations are not ordinary single-key bindings (notably F3+B).
            if (other != changing && !other.isUnbound() && !ClientCompat.isDebugCategory(other)
                    && key.equals(other.saveString())) return "In Controls: " + Component.translatable(other.getName()).getString();
        }
        return "";
    }

    public String assign(KeyMapping global, MacroProfile profile, int keyCode, int scanCode, int modifiers) {
        var key = ClientCompat.keyFromInput(keyCode, scanCode, modifiers);
        String conflict = conflict(key.getName(), profile, global);
        if (!conflict.isEmpty()) return conflict;
        if (global != null) {
            global.setKey(key);
            KeyMapping.resetMapping();
            Minecraft.getInstance().options.save();
        } else profile.key = key.getName();
        refresh();
        return "";
    }

    public boolean menuMatches(int keyCode, int scanCode, int modifiers) {
        return !editor.mapping.isUnbound() && ClientCompat.matches(editor.mapping, keyCode, scanCode, modifiers)
                && parse(editor.mapping.saveString()) != null
                && gameConflict(editor.mapping.saveString(), editor.mapping).isEmpty();
    }

    private void discard() { for (Press key : active) key.poll(); }

    public void tick(Minecraft client, MacroEngine engine, long now, Runnable open) {
        boolean cancel = emergency.poll();
        boolean stop = graceful.poll();
        boolean settings = editor.poll();
        if (!ClientCompat.inGame(client) || client.player == null || client.level == null || !client.isWindowActive()) {
            discard();
            held = null;
            engine.cancel("Left gameplay");
            return;
        }
        if (cancel || settings || stop) {
            discard();
            if (cancel) engine.cancel("Emergency stop");
            else if (settings) {
                if (parse(editor.mapping.saveString()) != null && gameConflict(editor.mapping.saveString(), editor.mapping).isEmpty()) open.run();
                else engine.block("Change the settings key in Controls", now);
            } else engine.stop();
            return;
        }
        if (held != null && engine.isActive() && !held.mapping.isDown()) {
            engine.cancel("Activation key released");
            discard();
            held = null;
            return;
        }
        if (!engine.isActive()) held = null;
        for (Press binding : active) {
            if (!binding.poll()) continue;
            MacroProfile profile = binding.profile;
            String problem = conflict(profile.key, profile, null);
            if (!problem.isEmpty()) engine.block("Blocked: " + problem, now);
            else if (emergency.mapping.isUnbound() || parse(emergency.mapping.saveString()) == null || !gameConflict(emergency.mapping.saveString(), emergency.mapping).isEmpty()) {
                engine.block("Set a unique emergency key in Controls", now);
            } else if (profile.holdToRun && !binding.mapping.isDown()) engine.block("Keep the activation key held", now);
            else if (engine.start(profile, now)) held = profile.holdToRun ? binding : null;
        }
    }
}
