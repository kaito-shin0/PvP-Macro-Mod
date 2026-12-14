package dev.pvpmacro;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** 1.21.11 uses the GLFW-style key type and namespaced key categories. */
final class KeyDefaults {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("pvpmacro", "controls"));

    private KeyDefaults() {
    }

    static InputConstants.Type inputType() {
        return InputConstants.Type.KEYSYM;
    }

    static KeyMapping createPressMapping(String name, int code, boolean register, Runnable onPress) {
        KeyMapping mapping = new PressKeyMapping(name, inputType(), code, CATEGORY, onPress);
        return register ? KeyBindingHelper.registerKeyBinding(mapping) : mapping;
    }

    static InputConstants.Key bound(KeyMapping mapping) {
        return KeyBindingHelper.getBoundKeyOf(mapping);
    }

    private static final class PressKeyMapping extends KeyMapping {
        private final Runnable onPress;

        PressKeyMapping(String name, InputConstants.Type type, int code, Category category, Runnable onPress) {
            super(name, type, code, category);
            this.onPress = onPress;
        }

        @Override public void setDown(boolean down) {
            if (down && !isDown()) onPress.run();
            super.setDown(down);
        }
    }
}
