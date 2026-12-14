package dev.pvpmacro;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/**
 * 26.3 replaced GLFW with SDL and moved Fabric's keybinding registration to
 * fabric-key-mapping-api-v1. KeyMapping is scoped to the in-game context so a
 * typing screen never triggers a macro.
 */
final class KeyDefaults {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("pvpmacro", "controls"));

    private KeyDefaults() {
    }

    static InputConstants.Type inputType() {
        return InputConstants.Type.KEYBOARD;
    }

    static KeyMapping createPressMapping(String name, int code, boolean register, Runnable onPress) {
        KeyMapping mapping = new PressKeyMapping(name, inputType(), code, CATEGORY, onPress);
        return register ? KeyMappingHelper.registerKeyMapping(mapping, KeyMappingContext.IN_GAME) : mapping;
    }

    static InputConstants.Key bound(KeyMapping mapping) {
        return KeyMappingHelper.getBoundKeyOf(mapping);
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
