package dev.pvpmacro;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/**
 * 26.3 replaced GLFW with SDL and moved Fabric's keybinding registration to
 * fabric-key-mapping-api-v1. KeyMapping is scoped to the in-game context so a
 * typing screen never triggers a macro.
 */
final class KeyDefaults {
    private KeyDefaults() {
    }

    static InputConstants.Type inputType() {
        return InputConstants.Type.KEYBOARD;
    }

    static KeyMapping register(KeyMapping mapping) {
        return KeyMappingHelper.registerKeyMapping(mapping, KeyMappingContext.IN_GAME);
    }

    static InputConstants.Key bound(KeyMapping mapping) {
        return KeyMappingHelper.getBoundKeyOf(mapping);
    }
}
