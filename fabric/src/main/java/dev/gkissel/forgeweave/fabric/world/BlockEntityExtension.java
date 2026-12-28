package dev.gkissel.forgeweave.fabric.world;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.blockgetter.v2.RenderDataBlockEntity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Added to {@code BlockEntity}. */
public interface BlockEntityExtension extends RenderDataBlockEntity {
    /** Runs once the block entity is in its level and may look at its neighbours. */
    default void onLoad() {}

    /** What this block entity offers changed. */
    default void invalidateCapabilities() {
        BlockEntity self = (BlockEntity) this;
        if (self.getLevel() != null) {
            self.getLevel().invalidateCapabilities(self.getBlockPos());
        }
    }

    /** What the block's model asks about this one. */
    default ModelData getModelData() {
        return ModelData.EMPTY;
    }

    /** {@link #getModelData}, by the name Fabric's renderer asks for it. */
    @Override
    default Object getRenderData() {
        ModelData data = getModelData();
        return data == ModelData.EMPTY ? null : data;
    }

    /** The model data changed: draws the block again. */
    default void requestModelDataUpdate() {
        BlockEntity self = (BlockEntity) this;
        if (self.getLevel() != null && self.getLevel().isClientSide()) {
            self.getLevel().sendBlockUpdated(self.getBlockPos(), self.getBlockState(), self.getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }

    /** Calls {@link #onLoad} at the start of the first tick after each of our block entities loads. */
    final class Loading {
        private static final Map<Level, List<BlockEntity>> WAITING = new WeakHashMap<>();

        public static void install() {
            ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> add(blockEntity, level));
            ServerTickEvents.START_LEVEL_TICK.register(Loading::run);
        }

        public static synchronized void add(BlockEntity blockEntity, Level level) {
            if (blockEntity.getClass().getName().startsWith("dev.gkissel.forgeweave.")) {
                WAITING.computeIfAbsent(level, key -> new ArrayList<>()).add(blockEntity);
            }
        }

        public static void run(Level level) {
            List<BlockEntity> loaded;
            synchronized (Loading.class) {
                loaded = WAITING.remove(level);
            }
            if (loaded != null) {
                for (BlockEntity blockEntity : loaded) {
                    if (!blockEntity.isRemoved()) {
                        blockEntity.onLoad();
                    }
                }
            }
        }

        private Loading() {}
    }
}
