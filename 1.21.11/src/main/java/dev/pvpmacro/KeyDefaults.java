package dev.pvpmacro;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;

/** 1.21.11 uses the legacy GLFW-style KEYSYM input type. */
final class KeyDefaults {
    private KeyDefaults() {
    }

    static InputConstants.Type inputType() {
        return InputConstants.Type.KEYSYM;
    }

    static KeyMapping register(KeyMapping mapping) {
        return KeyBindingHelper.registerKeyBinding(mapping);
    }

    static InputConstants.Key bound(KeyMapping mapping) {
        return KeyBindingHelper.getBoundKeyOf(mapping);
    }
}
