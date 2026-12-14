package dev.pvpmacro.ui;

import dev.pvpmacro.Hotkeys;
import dev.pvpmacro.config.ConfigStore;
import dev.pvpmacro.engine.MacroEngine;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;

public final class ControllerScreen extends EditorScreen {
    private static final Identifier CHEST = Identifier.fromNamespaceAndPath("pvpmacro", "textures/gui/chest.png");

    public ControllerScreen(Screen parent, ConfigStore store, Hotkeys keys, MacroEngine engine) {
        super(parent, store, keys, engine);
    }

    private record Graphics(GuiGraphicsExtractor g) implements Canvas {
        public void fill(int x1, int y1, int x2, int y2, int color) { g.fill(x1, y1, x2, y2, color); }
        public void text(String s, int x, int y, int color) { g.text(Minecraft.getInstance().font, s, x, y, color); }
        public void chest(int x, int y, int size) { g.blit(CHEST, x, y, x + size, y + size, 0, 1, 0, 1); }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        paint(new Graphics(g));
        super.extractRenderState(g, x, y, delta);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        return handleKeyPressed(event.key(), event.scancode(), event.modifiers()) || super.keyPressed(event);
    }

    public static void registerHud(Overlay overlay) {
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("pvpmacro", "status"),
                (g, delta) -> overlay.draw(new Graphics(g), g.guiWidth()));
    }
}