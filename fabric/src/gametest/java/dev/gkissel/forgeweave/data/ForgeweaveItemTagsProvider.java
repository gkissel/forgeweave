package dev.gkissel.forgeweave.data;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import dev.gkissel.forgeweave.Forgeweave;

/** The one tag the shared GameTests take from the root project's datagen, which is not in the Fabric build. */
public final class ForgeweaveItemTagsProvider {
    public static final TagKey<Item> TAKES_SEARED_LOOK =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "takes_seared_look"));

    private ForgeweaveItemTagsProvider() {}
}
