package dev.gkissel.forgeweave.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToIntFunction;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * The walls of a smeltery wear the tier of the core they are built around (maintainer request,
 * 2026-09-05, widened to every wall block on 2026-09-06). Every block {@code SmelteryScan} accepts
 * in a wall or floor -- the twelve plain seared blocks and the thirteen decorative ones, seared glass, the tank, gauge and window,
 * the drain, duct and chute, the energized tank -- carries {@link #TIER} or {@link #LOOK}; swap a Standard Core for a Nether Core, or
 * pour a core up a tier ({@code CoreTransformRecipe}), and the whole shell takes that tier's look,
 * spreading out from the core block by block. Only the look changes: same blocks, same scan, same block entities and contents, and a
 * broken block still drops its plain item. A block that keeps a look a player crafted onto it is left
 * alone.
 *
 * <p>The spread is server-side scheduling, not a ticking block entity: the core's scan (the one
 * moment it already knows its shell) calls {@link #spreadTier}, which schedules one block tick per
 * mismatched block, at the time the change gets there ({@link TierPath}). Each block's own
 * {@code tick} then calls {@link #flip}, which swaps the state. How the change looks is up to each
 * client ({@link TierSpread}). A block placed later into a formed tiered smeltery is caught by the
 * next scan the same way.
 *
 * <p>Two smelteries may share plain wall blocks. Those wear the tier of the one that has been formed the
 * longest ({@link SmelteryControllerBlockEntity#formedBefore}), and the other leaves them alone. When the
 * older one breaks or gets a new core, it loses its place, and the next scan of the other takes the wall over.
 *
 * <p>Faucets and channels hang outside the shell, so the wave never reaches them. They carry the
 * property too and copy the tier of the block that feeds them in {@code updateShape}, which the
 * flip of that block triggers.
 */
public final class SearedTier {
    /** The tier of the working parts a player cannot give a look of their own: Casters, energized tank, faucet, channel. */
    public static final EnumProperty<SmelteryCore> TIER = EnumProperty.create("tier", SmelteryCore.class);

    /**
     * The same for the building blocks, tanks, glass, drain, duct and chute, which can also keep a look a
     * player gave them ({@link SearedLook}). It has the same name and its first four values are the four
     * tiers, so blocks saved before looks existed load unchanged. The channel already has 1296 states, which
     * is why the parts above do without the extra values.
     */
    public static final EnumProperty<SearedLook> LOOK = EnumProperty.create("tier", SearedLook.class);

    /**
     * The look of the seared stairs and slabs. They hang outside every wall and floor, so no core paints
     * them and {@link #hasTier} is false for them: they are plain, or a player gave them a look. Plain ones
     * already look like the Standard tier for good, so they need no kept Standard value, which saves a fifth
     * of the states.
     */
    public static final EnumProperty<SearedLook> TRIM_LOOK = EnumProperty.create("tier", SearedLook.class,
            look -> look == SearedLook.STANDARD || look.kept() && look != SearedLook.KEPT_STANDARD);

    // ponytail: transient and server-only. A chunk unloading mid-wave just drops its pending flips;
    // the core's next formed scan reschedules whatever is still mismatched.
    private static final Map<GlobalPos, SmelteryCore> PENDING = new ConcurrentHashMap<>();

    private SearedTier() {}

    /** {@code state} at the standard tier -- what every tiered block registers as its default. */
    public static BlockState standard(BlockState state) {
        return withTier(state, SmelteryCore.STANDARD);
    }

    /** The property {@code state} has its look in, or {@code null} for a block that takes none. */
    @Nullable
    public static EnumProperty<SearedLook> lookProperty(BlockState state) {
        return state.hasProperty(LOOK) ? LOOK : state.hasProperty(TRIM_LOOK) ? TRIM_LOOK : null;
    }

    /** Whether {@code state} is of a block that wears a tier at all. */
    public static boolean hasTier(BlockState state) {
        return state.hasProperty(LOOK) || state.hasProperty(TIER);
    }

    /** The tier {@code state} wears, standard for a block that has none. */
    public static SmelteryCore tierOf(BlockState state) {
        if (state.hasProperty(LOOK)) {
            return state.getValue(LOOK).tier();
        }
        return state.hasProperty(TIER) ? state.getValue(TIER) : SmelteryCore.STANDARD;
    }

    /** {@code state} painted in {@code tier}, or unchanged for a block that wears none. */
    public static BlockState withTier(BlockState state, SmelteryCore tier) {
        if (state.hasProperty(LOOK)) {
            return state.setValue(LOOK, SearedLook.painted(tier));
        }
        return state.trySetValue(TIER, tier);
    }

    /** Whether a core of {@code tier} has painted {@code state}, or it is painted like it: not if the block keeps its own look. */
    public static boolean wears(BlockState state, SmelteryCore tier) {
        return hasTier(state) && tierOf(state) == tier && !(state.hasProperty(LOOK) && state.getValue(LOOK).kept());
    }

    /** Whether a core of {@code tier} has to repaint {@code state}: not if the block keeps its own look. */
    public static boolean needsPaint(BlockState state, SmelteryCore tier) {
        return hasTier(state) && tierOf(state) != tier && !(state.hasProperty(LOOK) && state.getValue(LOOK).kept());
    }

    /**
     * Schedules every tiered block in {@code structure}'s shell (floor and walls, corners included)
     * whose tier is not that of {@code core} to flip, one by one on the way out from the core
     * ({@link TierPath}). It skips a block that keeps a look of its own and one that is also part of a smeltery
     * formed before this one. Blocks already waiting on a tick keep their slot and only have their
     * target updated, so a core swapped twice inside one wave still ends on the last tier. The level's
     * own tick list says who is waiting: a block replaced mid-wave leaves its {@link #PENDING} entry
     * behind without a tick to serve it.
     */
    static void spreadTier(ServerLevel level, SmelteryControllerBlockEntity core, SmelteryStructure structure) {
        SmelteryCore tier = core.core();
        List<BlockPos> mismatched = new ArrayList<>();
        BlockPos min = structure.interiorMin().offset(-1, -1, -1);
        BlockPos max = structure.interiorMax().offset(1, 0, 1);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (structure.containsInterior(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (needsPaint(state, tier)) {
                mismatched.add(pos.immutable());
            }
        }
        if (mismatched.isEmpty()) {
            return;
        }
        List<SmelteryStructure> older = olderNeighbours(level, core, mismatched);
        if (older == null) {
            return;
        }
        mismatched.removeIf(pos -> older.stream().anyMatch(other -> paints(other, pos)));
        if (mismatched.isEmpty()) {
            return;
        }
        ToIntFunction<BlockPos> delays = TierPath.from(core.getBlockPos(), structure);
        for (BlockPos pos : mismatched) {
            PENDING.put(GlobalPos.of(level.dimension(), pos), tier);
            Block block = level.getBlockState(pos).getBlock();
            if (!level.getBlockTicks().hasScheduledTick(pos, block)) {
                level.scheduleTick(pos, block, delays.applyAsInt(pos));
            }
        }
    }

    /** Whether the smeltery with this {@code structure} gives {@code pos} its tier. It has no ceiling to paint. */
    private static boolean paints(SmelteryStructure structure, BlockPos pos) {
        return pos.getY() <= structure.interiorMax().getY() && structure.containsShell(pos);
    }

    /**
     * The smelteries formed before {@code core}'s that are near enough to share one of {@code blocks}, or
     * {@code null} while a chunk that could hold one is not loaded: the core then asks again on its next scan.
     * That wait is rare. A chunk that ticks entities keeps the two chunks on each side of it loaded, and no such
     * core is further away.
     *
     * <p>ponytail: goes through the block entities of at most nine chunks, but only for a smeltery with a
     * block in the wrong tier. One that shares no wall gets here only while it changes tier. Index the cores by
     * chunk if this ever shows up in a profile.
     */
    @Nullable
    private static List<SmelteryStructure> olderNeighbours(ServerLevel level, SmelteryControllerBlockEntity core, List<BlockPos> blocks) {
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : blocks) {
            minX = Math.min(minX, pos.getX());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        // A core stands in its own wall, so it is at most this far from any block of its shell.
        int reach = SmelteryScan.MAX_SIZE + 1;
        List<SmelteryStructure> older = new ArrayList<>();
        for (int x = SectionPos.blockToSectionCoord(minX - reach); x <= SectionPos.blockToSectionCoord(maxX + reach); x++) {
            for (int z = SectionPos.blockToSectionCoord(minZ - reach); z <= SectionPos.blockToSectionCoord(maxZ + reach); z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    return null;
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (blockEntity instanceof SmelteryControllerBlockEntity other && other.formedBefore(core)) {
                        older.add(other.lastStructure());
                    }
                }
            }
        }
        return older;
    }

    /**
     * A tiered block's scheduled tick: takes this position's pending tier, if any, and applies it.
     * Same block, so a block entity and its contents survive the state change.
     */
    public static void flip(BlockState state, ServerLevel level, BlockPos pos) {
        SmelteryCore tier = PENDING.remove(GlobalPos.of(level.dimension(), pos));
        if (tier == null || !needsPaint(state, tier)) {
            return;
        }
        level.setBlock(pos, withTier(state, tier), Block.UPDATE_ALL);
    }
}
