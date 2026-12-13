package dev.pvpmacro;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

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
}
