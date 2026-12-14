package dev.pvpmacro;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class ClientCompat {
    private ClientCompat() {
    }

    public static boolean inGame(Minecraft client) {
        return client.gui.screen() == null && client.gui.overlay() == null;
    }

    public static Screen screen(Minecraft client) { return client.gui.screen(); }
    public static List<AbstractWidget> widgets(Screen screen) { return Screens.getWidgets(screen); }

    public static void openScreen(Minecraft client, Screen screen) {
        client.gui.setScreen(screen);
    }

    public static void message(LocalPlayer player, Component message) {
        player.sendOverlayMessage(message);
    }

    public static int selectedSlot(LocalPlayer player) { return player.getInventory().getSelectedSlot(); }
    public static void selectSlot(LocalPlayer player, int slot) { player.getInventory().setSelectedSlot(slot); }
    public static boolean toggleMode(Minecraft client, boolean use) {
        return (use ? client.options.toggleUse() : client.options.toggleAttack()).get();
    }

    public static boolean isDebugCategory(KeyMapping mapping) {
        return mapping.getCategory() == KeyMapping.Category.DEBUG;
    }

    public static InputConstants.Key keyFromInput(int keyCode, int scanCode, int modifiers) {
        return InputConstants.getKey(new KeyEvent(keyCode, scanCode, modifiers));
    }

    public static boolean matches(KeyMapping mapping, int keyCode, int scanCode, int modifiers) {
        return mapping.matches(new KeyEvent(keyCode, scanCode, modifiers));
    }

    public static void registerMenuKeyHandler(Screen screen, KeyPressHandler handler) {
        ScreenKeyboardEvents.allowKeyPress(screen).register((current, event) ->
                handler.allow(current, event.key(), event.keycode(), event.modifiers()));
    }
}
