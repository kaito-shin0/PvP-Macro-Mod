package dev.pvpmacro.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pvpmacro.Hotkeys;
import dev.pvpmacro.PvpMacroClient;
import dev.pvpmacro.config.ConfigStore;
import dev.pvpmacro.config.ProfileJson;
import dev.pvpmacro.engine.ControllerConfig;
import dev.pvpmacro.engine.MacroProfile;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Small, single-purpose forms keep mobile keyboards and destructive prompts away from the list. */
abstract class FormScreen extends RowsScreen {
    protected final ConfigStore store;
    protected final Hotkeys keys;
    protected final ControllerConfig config;
    protected MacroProfile profile;
    private enum Modal { TEXT, KEY, CONFIRM, DISCARD }
    private Modal modal;
    private int restoreOffset;
    private String caption, description, original, draft;
    private int maxLength, delta, min, max;
    private boolean allowBlank, decimal;
    private EditBox edit;
    private boolean focusEdit;
    private Consumer<String> onValue;
    private KeyMapping target;
    private Runnable confirmed;
    private String feedback = "";
    private long expires;

    protected FormScreen(Screen parent, ConfigStore store, Hotkeys keys) {
        super(parent);
        this.store = store;
        this.keys = keys;
        config = store.config();
    }

    protected abstract void content();
    protected abstract void back();
    protected abstract String status();

    protected void say(String text) { feedback = text; expires = PvpMacroClient.now() + 4000; }

    protected void save() {
        if (store.save()) say("Saved automatically");
        keys.refresh();
    }

    protected void changed() { save(); refresh(); }

    @Override protected final void build() {
        profile = config.activeProfile();
        if (modal == null) content();
        else dialog();
    }

    @Override protected final void drawStatus(Canvas canvas) {
        String text = status();
        int color = config.enabled ? MINT : WARN;
        if (!store.warning().isEmpty()) { text = store.warning(); color = WARN; }
        if (!store.failure().isEmpty()) { text = store.failure(); color = WARN; }
        if (PvpMacroClient.now() < expires && (modal != null || store.failure().isEmpty())) { text = feedback; color = LILAC; }
        canvas.text(fit(text, w), x, footer - 12, color);
    }

    protected void field(String title, String hint, String value, int limit, boolean optional, Consumer<String> accept) {
        delta = 0;
        openInput(title, hint, value, limit, optional, accept);
    }

    private void openInput(String title, String hint, String value, int limit, boolean optional, Consumer<String> accept) {
        original = draft = value;
        maxLength = limit;
        allowBlank = optional;
        onValue = accept;
        show(Modal.TEXT, title, hint);
    }

    protected void time(String title, String help, int ms, int maxValue, IntConsumer accept) {
        full(title + ": " + ms + " ms", help, () -> number(title, help, ms, 0, maxValue, 50, false, value -> accept.accept(value.intValue())));
    }

    protected void angle(String title, String help, float value, int low, int high, Consumer<Float> accept) {
        full(title + ": " + dev.pvpmacro.engine.MacroAction.degrees(value), help,
                () -> number(title, help, value, low, high, 5, true, accept));
    }

    protected void number(String title, String hint, float value, int low, int high, int step, boolean decimals, Consumer<Float> accept) {
        delta = step;
        decimal = decimals;
        min = low;
        max = high;
        openInput(title, hint, numeric(value), 12, false, s -> accept.accept(Float.parseFloat(s)));
    }

    private static String numeric(float n) { return (int) n == n ? "" + (int) n : Float.toString(n); }

    protected void bind(String label, KeyMapping mapping) {
        target = mapping;
        show(Modal.KEY, label, "Press a keyboard key. Esc cancels. Choose a key not already used in Controls or another profile.");
    }

    protected void confirm(String label, String prompt, Runnable onYes) {
        confirmed = onYes;
        show(Modal.CONFIRM, label, prompt);
    }

    private void show(Modal type, String title, String hint) {
        restoreOffset = offset;
        offset = 0;
        expires = 0;
        modal = type;
        caption = title;
        description = hint;
        refresh();
    }

    private void hide() {
        modal = null;
        offset = restoreOffset;
        edit = null;
        focusEdit = false;
        expires = 0;
    }

    @Override public final void onClose() {
        if (modal == null) { back(); return; }
        if (modal == Modal.TEXT && !draft.equals(original)) modal = Modal.DISCARD;
        else if (modal == Modal.DISCARD) modal = Modal.TEXT;
        else hide();
        refresh();
    }

    private void submit() {
        String text = draft.strip();
        if ((!allowBlank && text.isEmpty()) || !ProfileJson.clean(text, maxLength)) {
            say("Enter valid text first");
            return;
        }
        if (delta > 0) {
            try {
                if (!text.matches(decimal ? "-?[0-9]+(\\.[0-9]+)?" : "[0-9]+")) throw new NumberFormatException();
                float n = Float.parseFloat(text);
                if (!Float.isFinite(n) || n < min || n > max) throw new NumberFormatException();
            } catch (NumberFormatException error) { say("Enter a number from " + min + " to " + max); return; }
        }
        hide();
        onValue.accept(text);
        changed();
    }

    private void adjust(int amount) {
        try { edit.setValue(numeric(Math.clamp(Float.parseFloat(draft) + amount, min, max))); }
        catch (NumberFormatException ex) { edit.setValue(original); }
    }

    private void dialog() {
        boolean discard = modal == Modal.DISCARD;
        label(x, top + 12, fit(discard ? "Discard unsaved changes?" : caption, w), WHITE);
        int half = (w - 4) / 2;
        String hint = discard ? "Your edits to this field have not been applied." : description;
        int lineCount = Math.min(3, (first - (top + size + 5) - (delta > 0 && modal == Modal.TEXT ? 14 : 0)) / 10);
        for (int i = 0; i < lineCount && !hint.isEmpty(); i++) {
            String part = font.plainSubstrByWidth(hint, w);
            if (i == lineCount - 1) part = fit(hint, w);
            else if (part.length() < hint.length() && part.lastIndexOf(' ') > 0) part = part.substring(0, part.lastIndexOf(' '));
            hint = hint.substring(Math.min(hint.length(), part.length())).stripLeading();
            label(x, top + size + 5 + i * 10, part, MUTED);
        }
        if (modal == Modal.KEY) {
            center(x + w / 2, first + 4, "Waiting for a key...", LILAC);
            if (target == null) button(x + half + 4, footer, w - half - 4, "Clear key", "Leave this profile unbound", () -> {
                profile.key = "";
                hide();
                changed();
            });
        } else if (modal == Modal.TEXT) {
            if (delta > 0) info("Allowed: " + min + " to " + max);
            int pad = delta > 0 ? 46 : 0;
            edit = new EditBox(font, x + pad, first, w - 2 * pad, size, Component.literal(caption));
            edit.setMaxLength(maxLength);
            edit.setValue(draft);
            edit.setResponder(value -> draft = value);
            addRenderableWidget(edit);
            focusEdit = true;
            if (delta > 0) {
                button(x, first, 42, "-" + delta, "Decrease", () -> adjust(-delta));
                button(x + w - 42, first, 42, "+" + delta, "Increase", () -> adjust(delta));
            }
            button(x + half + 4, footer, w - half - 4, "Apply", "Save and return", this::submit);
        } else {
            center(x + w / 2, first + 6, discard ? "Discard this edit?" : "Please confirm this change.", WARN);
            button(x + half + 4, footer, w - half - 4, discard ? "Discard" : "Confirm", "", () -> {
                hide();
                if (discard) refresh(); else confirmed.run();
            });
        }
        button(x, footer, half, discard ? "Keep editing" : "Cancel", "Return without applying", this::onClose);
    }

    @Override public void tick() {
        if (focusEdit && edit != null && modal == Modal.TEXT) {
            setFocused(edit);
            edit.setFocused(true);
            focusEdit = false;
        }
    }

    @Override protected boolean handleKeyPressed(int keyCode, int scanCode, int modifiers) {
        if (modal == Modal.KEY && keyCode != InputConstants.KEY_ESCAPE) {
            String error = keys.assign(target, target == null ? profile : null, keyCode, scanCode, modifiers);
            if (error.isEmpty()) { hide(); changed(); }
            else say(error + ". Try another key.");
            return true;
        }
        if (modal == Modal.TEXT && (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)) {
            submit();
            return true;
        }
        return super.handleKeyPressed(keyCode, scanCode, modifiers);
    }
}