package dev.pvpmacro;

import dev.pvpmacro.engine.MacroPlatform;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class RuntimePlatform implements MacroPlatform {
    private boolean holdingUse, holdingAttack;

    private Minecraft mc() { return Minecraft.getInstance(); }
    public Object world() { return mc().level; }
    public Object player() { return mc().player; }
    public boolean ready() {
        Minecraft c = mc();
        return c.player != null && c.player.isAlive() && !c.player.isSpectator() && c.level != null
                && c.gameMode != null && c.isWindowActive() && !c.isPaused() && ClientCompat.inGame(c);
    }

    public float pitch() { return mc().player.getXRot(); }
    public float yaw() { return mc().player.getYRot(); }
    public void pitch(float value) { mc().player.setXRot(value); }
    public void yaw(float value) { mc().player.setYRot(value); }
    public int slot() { return mc().player.getInventory().getSelectedSlot() + 1; }
    public void select(int slot) { mc().player.getInventory().setSelectedSlot(Math.clamp(slot, 1, 9) - 1); }

    private KeyMapping checkedInput(boolean use, boolean hold) { return checkedInput(use, hold, true); }

    private KeyMapping checkedInput(boolean use, boolean hold, boolean checkPressed) {
        var options = mc().options;
        KeyMapping input = use ? options.keyUse : options.keyAttack;
        String action = use ? "Use" : "Attack";
        if (input.isUnbound()) throw new IllegalStateException("Assign a control for " + action);
        if (checkPressed && input.isDown()) throw new IllegalStateException("Release " + action + " first");
        if (hold && (use ? options.toggleUse() : options.toggleAttack()).get()) {
            throw new IllegalStateException("Switch " + action + " from Toggle to Hold first");
        }
        // click() fans out to every mapping of the key. Never fire an unrelated control.
        for (var other : options.keyMappings) {
            if (other != input && other.getCategory() != KeyMapping.Category.DEBUG && input.same(other)) {
                throw new IllegalStateException(action + " shares a key. Check Controls");
            }
        }
        return input;
    }

    public void click(boolean use, boolean hold) {
        KeyMapping input = checkedInput(use, hold);
        if (hold) {
            if (use) holdingUse = true; else holdingAttack = true;
            input.setDown(true);
        }
        // A held state alone is not a click; Minecraft consumes the click edge in handleKeybinds().
        KeyMapping.click(KeyDefaults.bound(input));
    }

    @Override public void validateParallel(dev.pvpmacro.engine.MacroAction group) {
        validateParallel(group, false);
    }

    @Override public void validateParallelStart(dev.pvpmacro.engine.MacroAction group) {
        validateParallel(group, true);
    }

    private void validateParallel(dev.pvpmacro.engine.MacroAction group, boolean checkPressed) {
        if (group == null || group.children == null) return;
        boolean attack = false, attackHold = false, use = false, useHold = false;
        for (var child : group.children) {
            if (child == null || !child.enabled) continue;
            if (child.type == dev.pvpmacro.engine.ActionType.ATTACK || child.type == dev.pvpmacro.engine.ActionType.HOLD_ATTACK) {
                attack = true;
                attackHold |= child.type == dev.pvpmacro.engine.ActionType.HOLD_ATTACK;
            } else if (child.type == dev.pvpmacro.engine.ActionType.USE_ITEM || child.type == dev.pvpmacro.engine.ActionType.HOLD_USE) {
                use = true;
                useHold |= child.type == dev.pvpmacro.engine.ActionType.HOLD_USE;
            }
        }
        KeyMapping attackKey = attack ? checkedInput(false, attackHold, checkPressed) : null;
        KeyMapping useKey = use ? checkedInput(true, useHold, checkPressed) : null;
        if (attackKey != null && useKey != null && attackKey.same(useKey)) {
            throw new IllegalStateException("Attack and Use share one key. Assign separate Controls bindings before running this group.");
        }
    }

    public void release(boolean use) {
        if (!(use ? holdingUse : holdingAttack)) return;
        if (use) holdingUse = false; else holdingAttack = false;
        var options = mc().options;
        KeyMapping key = use ? options.keyUse : options.keyAttack;
        if (key.isDown()) key.setDown((use ? options.toggleUse() : options.toggleAttack()).get());
    }

    public void notifyPlayer(String message) {
        if (mc().player != null) ClientCompat.message(mc().player, Component.literal(message));
    }
}