package dev.gkissel.forgeweave.fabric.registry;

import java.util.Set;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Makes block entity types the way NeoForge's constructor takes them, see {@code calls.txt}. */
public final class BlockEntityTypes {
    public static <T extends BlockEntity> BlockEntityType<T> of(BlockEntityType.BlockEntitySupplier<? extends T> factory,
            Block... blocks) {
        return new BlockEntityType<>(factory, Set.of(blocks));
    }

    private BlockEntityTypes() {}
}
