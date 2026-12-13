package dev.pvpmacro;

import dev.pvpmacro.config.ConfigStore;
import dev.pvpmacro.engine.MacroEngine;
import dev.pvpmacro.ui.ControllerScreen;
import dev.pvpmacro.ui.Overlay;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.slf4j.LoggerFactory;

import java.util.List;

public final class PvpMacroClient implements ClientModInitializer {
    private static final String BUTTON = "PvP Macro Settings";
    private ConfigStore store;
    private MacroEngine engine;
    private Hotkeys keys;
    private RuntimeException reported;

    public static long now() { return System.nanoTime() / 1_000_000L; }

    @Override public void onInitializeClient() {
        store = new ConfigStore(FabricLoader.getInstance().getConfigDir());
        engine = new MacroEngine(new RuntimePlatform(), store.config());
        keys = new Hotkeys(store.config());
        ScreenEvents.AFTER_INIT.register(this::menu);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> engine.cancel("Disconnected"));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> engine.cancel("Client stopping"));
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            long time = now();
            keys.tick(client, engine, time, () -> open(client, null));
            engine.tick(time);
            if (engine.lastFailure() != null && reported != engine.lastFailure()) {
                reported = engine.lastFailure();
                LoggerFactory.getLogger("pvpmacro").error(engine.message(), reported);
            }
        });
        ControllerScreen.registerHud(new Overlay(engine, store.config()));
    }

    private void open(Minecraft client, Screen parent) {
        if (ClientCompat.screen(client) != parent || parent instanceof ControllerScreen) return;
        engine.cancel("Opened settings");
        ClientCompat.openScreen(client, new ControllerScreen(parent, store, keys, engine));
    }

    private void menu(Minecraft client, Screen screen, int width, int height) {
        if (engine.isActive()) engine.cancel("Opened a menu");
        boolean pause = screen instanceof PauseScreen p && p.showsPauseMenu();
        if (!pause && !(screen instanceof TitleScreen)) return;
        // TitleScreen inherits keyPressed. Use the screen event, not an injection into a missing override.
        ScreenKeyboardEvents.allowKeyPress(screen).register((current, event) -> {
            if (current.getFocused() instanceof EditBox || !keys.menuMatches(event)) return true;
            open(client, current);
            return false;
        });
        if (!pause) return;
        var widgets = ClientCompat.widgets(screen);
        if (widgets.stream().anyMatch(w -> BUTTON.equals(w.getMessage().getString()))) return;
        int last = widgets.stream().filter(w -> w.visible && w.getX() < width / 2 && w.getX() + w.getWidth() > width / 2)
                .mapToInt(w -> w.getY() + w.getHeight()).max().orElse(height / 2);
        // Use the next row when free. On small layouts look for an unused strip without moving vanilla widgets.
        int minimum = client.font.width(BUTTON) + 14;
        for (int buttonWidth : new int[]{204, minimum}) {
            for (int x : new int[]{(width - buttonWidth) / 2, 4, width - buttonWidth - 4}) {
                if (x < 0 || x + buttonWidth > width) continue;
                for (int y = Math.min(height - 22, last + 4); y >= 2; y--) {
                    if (y < 50 && y + 20 > 25 && x < width / 2 + 40 && x + buttonWidth > width / 2 - 40) continue;
                    if (overlaps(widgets, x, y, buttonWidth)) continue;
                    widgets.add(Button.builder(Component.literal(BUTTON), b -> open(client, screen))
                            .bounds(x, y, buttonWidth, 20).build());
                    return;
                }
            }
        }
        LoggerFactory.getLogger("pvpmacro").warn("Pause menu is full. Open settings with the configured key.");
    }

    private boolean overlaps(List<AbstractWidget> widgets, int x, int y, int width) {
        for (var w : widgets) {
            if (w.visible && x < w.getX() + w.getWidth() + 1 && x + width + 1 > w.getX()
                    && y < w.getY() + w.getHeight() + 1 && y + 21 > w.getY()) return true;
        }
        return false;
    }
}