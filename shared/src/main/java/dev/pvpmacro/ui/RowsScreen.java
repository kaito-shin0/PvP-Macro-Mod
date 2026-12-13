package dev.pvpmacro.ui;

import dev.pvpmacro.ClientCompat;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/** Reflow in scaled GUI pixels. Only visible rows have widgets, so offscreen items can't steal focus. */
abstract class RowsScreen extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger("pvpmacro");
    protected static final net.minecraft.resources.Identifier CHEST = net.minecraft.resources.Identifier.fromNamespaceAndPath("pvpmacro", "textures/gui/chest.png");
    protected static final int LILAC = 0xFFC0ADFF, MINT = 0xFF86E4BD, WHITE = 0xFFF9F8FF, MUTED = 0xFFBBBED1, WARN = 0xFFFFBE80;
    protected Screen parent;
    protected int x, w, top, bottom, size, first, count, offset, footer, pitch;
    private final List<Row> rows = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private int chestY, chestSize, tabX, tabWidth;
    private boolean paintFailed;

    @FunctionalInterface protected interface Row { void at(int y); }
    private record Label(int x, int y, String text, int color) {}

    protected RowsScreen(Screen parent) {
        super(Component.literal("PvP Macro Controller"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return parent != null && parent.isPauseScreen(); }

    protected void leave() {
        Screen target = parent;
        parent = null;
        if (target != null) ClientCompat.openScreen(minecraft, target);
    }

    protected abstract void build();
    protected abstract void drawStatus(Canvas canvas);

    @Override protected final void init() {
        labels.clear();
        rows.clear();
        chestSize = tabWidth = 0;
        w = Math.min(478, width - 24);
        x = (width - w) / 2;
        int panel = Math.min(height - 8, 435);
        top = (height - panel) / 2;
        bottom = top + panel;
        size = panel >= 270 ? 26 : panel >= 210 ? 22 : 18;
        pitch = size + 4;
        footer = bottom - size - 6;
        first = top + size * 2 + 31;
        count = Math.max(1, (footer - first - 16) / pitch);
        build();
        int max = Math.max(0, rows.size() - count);
        offset = Math.clamp(offset, 0, max);
        for (int i = offset; i < Math.min(offset + count, rows.size()); i++) {
            int y = first + (i - offset) * pitch;
            if (chestSize > 0 && y >= chestY) y += chestSize + 1;
            rows.get(i).at(y);
        }
        if (max > 0) {
            int paging = Math.min(93, w / 3);
            int prev = x + w - paging;
            button(prev, top + size + 10, 23, "<", "Previous rows", () -> scroll(-count)).active = offset > 0;
            button(x + w - 23, top + size + 10, 23, ">", "More rows", () -> scroll(count)).active = offset < max;
            center(prev + paging / 2, top + size + 10 + (size - 8) / 2, fit((offset + 1) + "-" + Math.min(rows.size(), offset + count), paging - 49), MUTED);
        }
    }

    protected int navWidth() { return w - (rows.size() > count ? Math.min(93, w / 3) + 4 : 0); }
    protected void row(Row row) { rows.add(row); }
    protected void artRows(int height) {
        chestY = first + rows.size() * pitch;
        chestSize = pitch * height - 1;
    }
    protected void markTab(int x, int w) { tabX = x; tabWidth = w; }
    protected void refresh() { rebuildWidgets(); }
    protected void info(String text) { label(x, first - 13, fit(text, w), MUTED); }
    protected void label(int left, int y, String text, int color) { labels.add(new Label(left, y, text, color)); }
    protected void center(int mid, int y, String text, int color) { label(mid - font.width(text) / 2, y, text, color); }
    protected String fit(String text, int width) {
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))) + "...";
    }

    protected Button button(int left, int y, int width, String title, String help, Runnable onClick) {
        String caption = fit(title, width - 7);
        String hint = title.equals(caption) ? help : title + (help.isEmpty() ? "" : "\n" + help);
        Button widget = Button.builder(Component.literal(caption), b -> onClick.run()).bounds(left, y, width, size).build();
        if (!hint.isBlank()) widget.setTooltip(Tooltip.create(Component.literal(hint)));
        return addRenderableWidget(widget);
    }

    protected void full(String title, String help, Runnable click) { row(y -> button(x, y, w, title, help, click)); }

    protected void pair(String a, String hintA, Runnable clickA, String b, String hintB, Runnable clickB) {
        row(y -> {
            int left = (w - 4) / 2;
            button(x, y, left, a, hintA, clickA);
            button(x + left + 4, y, w - left - 4, b, hintB, clickB);
        });
    }

    private boolean scroll(int amount) {
        int next = Math.clamp(offset + amount, 0, Math.max(0, rows.size() - count));
        if (next == offset) return false;
        offset = next;
        refresh();
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        return dy != 0 && scroll(dy < 0 ? 1 : -1);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_PAGEUP) return scroll(-count);
        if (event.key() == InputConstants.KEY_PAGEDOWN) return scroll(count);
        return super.keyPressed(event);
    }

    final void paint(Canvas canvas) {
        if (paintFailed) return;
        try {
            paintFrame(canvas);
        } catch (RuntimeException failure) {
            paintFailed = true;
            LOGGER.error("Settings GUI decoration failed; disabling custom painting for this screen", failure);
        }
    }

    private void paintFrame(Canvas canvas) {
        canvas.fill(0, 0, width, height, 0x780D0E1A);
        canvas.fill(x - 8, top, x + w + 8, bottom, 0xF5151726);
        canvas.fill(x - 8, top, x + w + 8, top + 2, 0xFFA38AFF);
        canvas.fill(x - 8, first - 18, x + w + 8, footer - 17, 0xCE222539);
        if (tabWidth > 0) canvas.fill(tabX, first - 21, tabX + tabWidth, first - 19, LILAC);
        if (chestSize > 0) canvas.chest(x + (w - chestSize) / 2, chestY, chestSize);
        if (rows.size() > count) {
            int track = footer - first - 18;
            int marker = Math.max(6, track * count / rows.size());
            int y = first + offset * (track - marker) / (rows.size() - count);
            canvas.fill(x + w + 3, first, x + w + 5, first + track, 0xFF40425A);
            canvas.fill(x + w + 3, y, x + w + 5, y + marker, LILAC);
        }
        for (var label : labels) canvas.text(label.text(), label.x(), label.y(), label.color());
        drawStatus(canvas);
    }
}