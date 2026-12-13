package dev.pvpmacro.ui;

import dev.pvpmacro.ClientCompat;
import dev.pvpmacro.PvpMacroClient;
import dev.pvpmacro.engine.ControllerConfig;
import dev.pvpmacro.engine.MacroEngine;
import net.minecraft.client.Minecraft;

public final class Overlay {
    private final MacroEngine engine;
    private final ControllerConfig config;

    public Overlay(MacroEngine engine, ControllerConfig config) {
        this.engine = engine;
        this.config = config;
    }

    void draw(Canvas canvas, int width) {
        var client = Minecraft.getInstance();
        if (!ClientCompat.inGame(client) || client.player == null || !config.showHud) return;
        String blocked = engine.blocked(PvpMacroClient.now());
        String status = config.enabled ? "On  |  No macro running" : "Macros disabled";
        int w = Math.min(width - 12, 192);
        if (engine.isActive()) {
            String suffix = "  " + engine.cursor() + "/" + engine.totalSteps();
            status = client.font.plainSubstrByWidth("On  |  " + engine.runningProfile().name, w - 14 - client.font.width(suffix)) + suffix;
        }
        canvas.fill(5, 5, 5 + w, blocked.isEmpty() ? 24 : 37, 0xD9131522);
        canvas.text(status, 11, 10, config.enabled ? 0xFFE3DFFF : 0xFFA5A6B1);
        if (engine.isActive()) {
            canvas.fill(10, 21, w, 23, 0xFF404155);
            canvas.fill(10, 21, 10 + (w - 10) * engine.cursor() / engine.totalSteps(), 23, 0xFFAC93FF);
        }
        if (!blocked.isEmpty()) canvas.text(client.font.plainSubstrByWidth(blocked, w - 12), 11, 26, 0xFFFFC282);
    }
}