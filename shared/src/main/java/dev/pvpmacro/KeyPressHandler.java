package dev.pvpmacro;

import net.minecraft.client.gui.screens.Screen;

/** Stable input shape shared by the GLFW-era and KeyEvent-era Fabric screen APIs. */
@FunctionalInterface
public interface KeyPressHandler {
    boolean allow(Screen screen, int keyCode, int scanCode, int modifiers);
}
