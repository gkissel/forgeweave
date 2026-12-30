package play;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;

/** The physical key behind a key mapping, which the game keeps to itself. */
final class Keys {
    static InputConstants.Key bound(KeyMapping mapping) {
        return InputConstants.getKey(mapping.saveString());
    }

    private Keys() {}
}
