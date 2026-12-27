package dev.gkissel.forgeweave.compat.excessiveutilities;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Knows Excessive Utilities' unstable ingot while it counts down (issue #1482). It explodes 10 seconds
 * after it is crafted, or as soon as its crafter closes the menu, but it only counts inside a player's
 * inventory. Vanilla's crafting table hands its grid back when it closes. The Crafting Station keeps its
 * grid and reaches into the chest beside it, so without a check it would store these ingots for free.
 */
public final class CountingIngots {
    private static final ResourceLocation COUNTDOWN = ResourceLocation.fromNamespaceAndPath("excessive_utilities", "countdown");

    /** Always false without the mod, whose component is then unknown. */
    public static boolean isCounting(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        DataComponentType<?> countdown = BuiltInRegistries.DATA_COMPONENT_TYPE.get(COUNTDOWN);
        return countdown != null && stack.has(countdown);
    }

    private CountingIngots() {}
}
