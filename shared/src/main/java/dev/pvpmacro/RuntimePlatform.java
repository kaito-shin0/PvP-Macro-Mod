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

    public void click(boolean use, boolean hold) {
        var options = mc().options;
        KeyMapping input = use ? options.keyUse : options.keyAttack;
        String action = use ? "Use" : "Attack";
        if (input.isUnbound()) throw new IllegalStateException("Assign a control for " + action);
        if (input.isDown()) throw new IllegalStateException("Release " + action + " first");
        if (hold && (use ? options.toggleUse() : options.toggleAttack()).get()) {
            throw new IllegalStateException("Switch " + action + " from Toggle to Hold first");
        }
        // click() fans out to every mapping of the key. Never fire an unrelated control.
        for (var other : options.keyMappings) {
            if (other != input && other.getCategory() != KeyMapping.Category.DEBUG && input.same(other)) {
                throw new IllegalStateException(action + " shares a key. Check Controls");
            }
        }
        if (hold) {
            if (use) holdingUse = true; else holdingAttack = true;
            input.setDown(true);
        }
        // A held state alone is not a click; Minecraft consumes the click edge in handleKeybinds().
        KeyMapping.click(KeyDefaults.bound(input));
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