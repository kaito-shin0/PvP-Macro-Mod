package dev.pvpmacro;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Fabric/Minecraft API bridge for the pre-KeyEvent 1.21.1 client. */
public final class ClientCompat {
    private ClientCompat() {
    }

    public static boolean inGame(Minecraft client) {
        return client.screen == null && client.getOverlay() == null;
    }

    public static Screen screen(Minecraft client) { return client.screen; }
    public static List<AbstractWidget> widgets(Screen screen) { return Screens.getButtons(screen); }

    public static void openScreen(Minecraft client, Screen screen) {
        client.setScreen(screen);
    }

    public static void message(LocalPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }

    public static int selectedSlot(LocalPlayer player) { return player.getInventory().selected; }
    public static void selectSlot(LocalPlayer player, int slot) { player.getInventory().selected = slot; }
    public static boolean toggleMode(Minecraft client, boolean use) { return false; }

    public static boolean isDebugCategory(KeyMapping mapping) {
        return "key.categories.debug".equals(mapping.getCategory());
    }

    public static InputConstants.Key keyFromInput(int keyCode, int scanCode, int modifiers) {
        return InputConstants.getKey(keyCode, scanCode);
    }

    public static boolean matches(KeyMapping mapping, int keyCode, int scanCode, int modifiers) {
        return mapping.matches(keyCode, scanCode);
    }

    public static void registerMenuKeyHandler(Screen screen, KeyPressHandler handler) {
        ScreenKeyboardEvents.allowKeyPress(screen).register((current, keyCode, scanCode, modifiers) ->
                handler.allow(current, keyCode, scanCode, modifiers));
    }
}
