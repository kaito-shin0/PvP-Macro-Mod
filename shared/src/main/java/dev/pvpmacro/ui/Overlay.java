package dev.pvpmacro.ui;

import dev.pvpmacro.ClientCompat;
import dev.pvpmacro.engine.ControllerConfig;
import dev.pvpmacro.engine.MacroEngine;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Overlay {
    private static final Logger LOGGER = LoggerFactory.getLogger("pvpmacro");
    private static final String IDLE_ON = "On  |  No macro running";
    private static final String IDLE_OFF = "Macros disabled";

    private final MacroEngine engine;
    private final ControllerConfig config;
    private String status = IDLE_ON;
    private String suffix = "";
    private String blocked = "";
    private String profileName;
    private boolean active;
    private int cursor = -1, total = -1;
    private int statusWidth = -1, blockedWidth = -1;
    private String statusSource, suffixSource, blockedSource;
    private String renderedStatus = "", renderedBlocked = "";
    private boolean renderingFailed;

    public Overlay(MacroEngine engine, ControllerConfig config) {
        this.engine = engine;
        this.config = config;
    }

    /** Called once per client tick; render reads only this small, cached snapshot. */
    public void update(long now) {
        var running = engine.runningProfile();
        if (running == null) {
            String next = config.enabled ? IDLE_ON : IDLE_OFF;
            if (active || status != next) {
                active = false;
                profileName = null;
                cursor = total = -1;
                status = next;
                suffix = "";
            }
        } else {
            int nextCursor = engine.cursor();
            int nextTotal = engine.totalSteps();
            if (!active || profileName != running.name || cursor != nextCursor || total != nextTotal) {
                active = true;
                profileName = running.name;
                cursor = nextCursor;
                total = nextTotal;
                status = "On  |  " + profileName;
                suffix = "  " + cursor + "/" + total;
            }
        }
        String nextBlocked = engine.blocked(now);
        if (!blocked.equals(nextBlocked)) blocked = nextBlocked;
    }

    void draw(Canvas canvas, int width) {
        if (renderingFailed) return;
        try {
            drawFrame(canvas, width);
        } catch (RuntimeException failure) {
            renderingFailed = true;
            LOGGER.error("HUD rendering subsystem failed; disabling this overlay for the session", failure);
        }
    }

    private void drawFrame(Canvas canvas, int width) {
        var client = Minecraft.getInstance();
        if (!ClientCompat.inGame(client) || client.player == null || !config.showHud) return;
        int w = Math.max(0, Math.min(width - 12, 192));
        if (w < 18) return;
        int blockedHeight = blocked.isEmpty() ? 0 : 13;
        canvas.fill(5, 5, 5 + w, 24 + blockedHeight, 0xD9131522);
        canvas.text(layoutStatus(w, client), 11, 10, config.enabled ? 0xFFE3DFFF : 0xFFA5A6B1);
        if (active && total > 0) {
            canvas.fill(10, 21, w, 23, 0xFF404155);
            canvas.fill(10, 21, 10 + (w - 10) * cursor / total, 23, 0xFFAC93FF);
        }
        if (!blocked.isEmpty()) canvas.text(layoutBlocked(w, client), 11, 26, 0xFFFFC282);
    }

    private String layoutStatus(int width, Minecraft client) {
        if (statusWidth != width || statusSource != status || suffixSource != suffix) {
            int available = Math.max(0, width - 14 - client.font.width(suffix));
            renderedStatus = client.font.plainSubstrByWidth(status, available) + suffix;
            statusWidth = width;
            statusSource = status;
            suffixSource = suffix;
        }
        return renderedStatus;
    }

    private String layoutBlocked(int width, Minecraft client) {
        if (blockedWidth != width || blockedSource != blocked) {
            renderedBlocked = client.font.plainSubstrByWidth(blocked, Math.max(0, width - 12));
            blockedWidth = width;
            blockedSource = blocked;
        }
        return renderedBlocked;
    }
}
