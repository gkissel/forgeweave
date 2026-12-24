package dev.gkissel.forgeweave.gametest;

import java.util.Optional;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * Small stand-ins for 1.21.1 calls that 26.1 removed, shared by the GameTests: day time is now a
 * world clock, item stacks save through their codec, and block entities load from a ValueInput.
 */
final class GameTestCompat {
    private GameTestCompat() {
    }

    /** {@code ServerLevel#setDayTime} plus the sky refresh, so the day/night checks see it this tick. */
    static void setDayTime(ServerLevel level, long time) {
        level.clockManager().setTotalTicks(level.dimensionType().defaultClock().orElseThrow(), time);
        level.environmentAttributes().invalidateTickCache();
        level.updateSkyBrightness();
    }

    /** {@code ItemStack#save(registries)}. */
    static Tag saveStack(HolderLookup.Provider registries, ItemStack stack) {
        return ItemStack.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack)
                .getOrThrow(AssertionError::new);
    }

    /** {@code ItemStack#parse(registries, tag)}. */
    static Optional<ItemStack> parseStack(HolderLookup.Provider registries, Tag tag) {
        return ItemStack.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag).result();
    }

    /** {@code BlockEntity#loadWithComponents(tag, registries)}, the client applying an update packet. */
    static void load(BlockEntity blockEntity, CompoundTag tag, HolderLookup.Provider registries) {
        blockEntity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
    }

    /** {@code Entity#saveWithoutId(tag)}. */
    static CompoundTag save(Entity entity) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
        entity.saveWithoutId(output);
        return output.buildResult();
    }

    /** {@code Entity#load(tag)}. */
    static void load(Entity entity, CompoundTag tag) {
        entity.load(TagValueInput.create(ProblemReporter.DISCARDING, entity.registryAccess(), tag));
    }

    /** {@code AbstractArrow#getBaseDamage}, gone in 26.1: read back from the arrow's own save. */
    static double baseDamage(AbstractArrow arrow) {
        return save(arrow).getDoubleOr("damage", Double.NaN);
    }

    /**
     * A mock player moved into open air. GameTestHelper's mock players spawn at the world origin,
     * which 26.3's test world (flat_all_dimensions: sandstone up to y=3) fills, so a tick there costs
     * 1 suffocation damage and starts the damage cooldown, and an explosion centred on the player
     * sees nothing. 26.2's flat world left the origin empty. Tests that tick the player and measure a
     * blow, or explode at the player, need it out of the wall.
     */
    static <P extends Player> P inAir(P player) {
        player.setPos(0.5D, 8.0D, 0.5D);
        return player;
    }
}
