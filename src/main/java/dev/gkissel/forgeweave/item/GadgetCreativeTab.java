package dev.gkissel.forgeweave.item;

import net.minecraft.world.item.ItemStack;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Adds the restored Tinkers' Construct 2 gadgets (Drying Rack, jerky and Mom's Spaghetti) to the
 * General creative tab. Kept as its own listener so the big display-items classes stay untouched.
 */
@EventBusSubscriber(modid = Forgeweave.MODID)
public final class GadgetCreativeTab {
    private GadgetCreativeTab() {}

    @SubscribeEvent
    public static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTab() != ForgeweaveCreativeTab.GENERAL.get()) {
            return;
        }
        event.accept(new ItemStack(ForgeweaveItems.DRYING_RACK.get()));
        event.accept(new ItemStack(ForgeweaveItems.JERKY_MONSTER.get()));
        event.accept(new ItemStack(ForgeweaveItems.JERKY_BEEF.get()));
        event.accept(new ItemStack(ForgeweaveItems.JERKY_CHICKEN.get()));
        event.accept(new ItemStack(ForgeweaveItems.JERKY_PORK.get()));
        event.accept(new ItemStack(ForgeweaveItems.JERKY_MUTTON.get()));
        event.accept(new ItemStack(ForgeweaveItems.JERKY_RABBIT.get()));
        event.accept(new ItemStack(ForgeweaveItems.JERKY_FISH.get()));
        event.accept(new ItemStack(ForgeweaveItems.JERKY_SALMON.get()));
        event.accept(new ItemStack(ForgeweaveItems.JERKY_CLOWNFISH.get()));
        event.accept(new ItemStack(ForgeweaveItems.JERKY_PUFFERFISH.get()));
        event.accept(new ItemStack(ForgeweaveItems.SPAGHETTI_HARD.get()));
        event.accept(new ItemStack(ForgeweaveItems.SPAGHETTI_SOGGY.get()));
        event.accept(new ItemStack(ForgeweaveItems.SPAGHETTI_COLD.get()));
        event.accept(new ItemStack(ForgeweaveItems.MOMS_SPAGHETTI.get()));
    }
}
