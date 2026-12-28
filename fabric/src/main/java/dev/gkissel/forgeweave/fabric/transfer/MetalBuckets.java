package dev.gkissel.forgeweave.fabric.transfer;

import java.util.HashMap;
import java.util.Map;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.base.FullItemFluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;

/**
 * Forgeweave's buckets of molten metal. One holds 1000 mB, which at 144 mB to the ingot is just under seven
 * ingots, so to other mods it holds that much and not the nine ingots Fabric counts to a bucket.
 */
public final class MetalBuckets {
    private static final Identifier FIRST = Identifier.fromNamespaceAndPath("forgeweave", "metal_buckets");

    /** Called once every item is registered. Which fluids are metals comes from a tag, so that is asked at use. */
    public static void register() {
        Map<Fluid, BucketItem> ours = new HashMap<>();
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            if (BuiltInRegistries.ITEM.getValue(fluid.getBucket()) instanceof BucketItem bucket && fluid.isSource(fluid.defaultFluidState())
                    && BuiltInRegistries.FLUID.getKey(fluid).getNamespace().equals("forgeweave")) {
                ours.put(fluid, bucket);
                FluidVariant variant = FluidVariant.of(fluid);
                FluidStorage.ITEM.registerForItems((stack, context) -> new FullItemFluidStorage(context, Items.BUCKET, variant,
                        StorageAdapters.isIngotMetal(variant) ? StorageAdapters.METAL_BUCKET : FluidConstants.BUCKET), bucket);
            }
        }
        // Asked before Fabric's own storage for the empty bucket, which would take nine ingots.
        var empty = FluidStorage.combinedItemApiProvider(Items.BUCKET);
        empty.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
        empty.register(FIRST, context -> new EmptyBucket(context, ours));
    }

    private record EmptyBucket(ContainerItemContext context, Map<Fluid, BucketItem> ours) implements InsertionOnlyStorage<FluidVariant> {
        @Override
        public long insert(FluidVariant resource, long most, TransactionContext transaction) {
            BucketItem full = ours.get(resource.getFluid());
            if (most < StorageAdapters.METAL_BUCKET || full == null
                    || !StorageAdapters.isIngotMetal(resource) || !context.getItemVariant().isOf(Items.BUCKET)) {
                return 0;
            }
            return context.exchange(ItemVariant.of(full), 1, transaction) == 1 ? StorageAdapters.METAL_BUCKET : 0;
        }
    }

    private MetalBuckets() {}
}
