package dev.pvpmacro.ui;

import dev.pvpmacro.Hotkeys;
import dev.pvpmacro.config.ConfigStore;
import dev.pvpmacro.engine.MacroEngine;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;

public final class ControllerScreen extends EditorScreen {
    private static final ResourceLocation CHEST = ResourceLocation.fromNamespaceAndPath("pvpmacro", "textures/gui/chest.png");

    public ControllerScreen(Screen parent, ConfigStore store, Hotkeys keys, MacroEngine engine) {
        super(parent, store, keys, engine);
    }

    private record Graphics(GuiGraphics g) implements Canvas {
        public void fill(int x1, int y1, int x2, int y2, int color) { g.fill(x1, y1, x2, y2, color); }
        public void text(String s, int x, int y, int color) { g.drawString(Minecraft.getInstance().font, s, x, y, color); }
        public void chest(int x, int y, int size) { g.blit(CHEST, x, y, size, size, 0, 0, 64, 64, 64, 64); }
    }

    @Override public void render(GuiGraphics g, int x, int y, float delta) {
        paint(new Graphics(g));
        super.render(g, x, y, delta);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return handleKeyPressed(keyCode, scanCode, modifiers) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    public static void registerHud(Overlay overlay) {
        HudRenderCallback.EVENT.register((g, tickCounter) -> overlay.draw(new Graphics(g), g.guiWidth()));
    }
}
