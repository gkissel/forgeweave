package dev.gkissel.forgeweave.block;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import net.neoforged.neoforge.items.IItemHandler;

import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.menu.StationGroup;
import dev.gkissel.forgeweave.tool.AreaPermission;

/**
 * The horizontal-neighbor item-handler scan every station's side-inventory GUI panel is built from
 * (docs/SCOPE.md issue #40, extended to the Part Builder and Tool Station in the same issue's
 * follow-up) -- the first of the four horizontal neighbors exposing an item-handler capability wins.
 *
 * <p>Upstream 1.12 has two different neighbor-finding rules, not one, and this class keeps them as
 * two different methods rather than folding them together:
 *
 * <ul>
 *   <li>{@link #findExternal}: {@code ContainerCraftingStation}'s scan (NOTICE.md) -- for a station
 *       whose side panel is meant to reach something <em>outside</em> its own workshop, so it skips
 *       any neighbor that is itself a member of the opened station's {@code StationGroup} (that
 *       neighbor gets its own workshop tab instead -- upstream's {@code tinkerStationBlocks}
 *       exclusion, parity audit T74/issue #505) and anything named by {@link
 *       ForgeweaveConfig#CRAFTING_STATION_BLACKLIST} (upstream's {@code craftingStationBlacklist},
 *       "mainly for compatibility"). {@link CraftingStationBlockEntity} and {@link
 *       ToolStationBlockEntity} both want this -- upstream has no Tool Station side panel at all, but
 *       Forgeweave's is the same "connect an external chest" feature as the Crafting Station's own
 *       (both classes' javadoc cross-reference each other), so it gets the same fix.
 *   <li>{@link #find}: upstream {@code ContainerPartBuilder}/{@code ContainerStencilTable}'s {@code
 *       detectTE(TilePatternChest.class)} -- the <em>opposite</em> rule, deliberately requiring the
 *       Pattern Chest to be a workshop member, so this keeps the old, non-excluding scan. {@link
 *       PartBuilderBlockEntity} and {@link StencilTableBlockEntity} use this one; excluding group
 *       members here would break their already-shipped pattern-chest sidebar (issue #78/#306), since
 *       a Pattern Chest next to either is a {@code StationGroup} member by definition.
 * </ul>
 */
public final class SideInventory {
    private SideInventory() {}

    /**
     * Who is opening a station right now, and whether they may open each neighbour asked about so far. A
     * station's menu and the data sent with it look for the neighbour more than once. Server thread only.
     */
    @Nullable
    private static Player opener;
    private static final Map<BlockPos, Boolean> OPENS = new HashMap<>();

    /**
     * Runs {@code open}, in which {@link #find} and {@link #findExternal} pass over a neighbour that
     * {@code player} may not open by hand, as if it were not there.
     */
    public static void openedBy(Player player, Runnable open) {
        opener = player;
        try {
            open.run();
        } finally {
            opener = null;
            OPENS.clear();
        }
    }

    private static boolean mayOpen(BlockPos pos, Direction face) {
        if (opener == null) {
            return true;
        }
        Boolean opens = OPENS.get(pos);
        if (opens == null) {
            opens = AreaPermission.mayOpen(opener, pos, face);
            OPENS.put(pos, opens);
        }
        return opens;
    }

    /** The adjacent block's item handler to expose in a station GUI's side panel, or {@code null} if none qualifies. */
    @Nullable
    public static IItemHandler find(BlockEntity blockEntity) {
        Direction direction = findDirection(blockEntity, false);
        return direction == null ? null : handlerAt(blockEntity, direction);
    }

    /** {@link #find}, but excluding the opened station's own workshop group and the blacklist -- see class javadoc. */
    @Nullable
    public static IItemHandler findExternal(BlockEntity blockEntity) {
        Direction direction = findDirection(blockEntity, true);
        return direction == null ? null : handlerAt(blockEntity, direction);
    }

    /**
     * Where {@link #find}'s handler came from, or {@code null} if there is none -- so a caller can ask
     * what kind of block it actually is (the Part Builder's pattern-chest sidebar, issue #78, only
     * appears when the neighbour feeding the side panel is a Pattern Chest).
     */
    @Nullable
    public static BlockPos findPos(BlockEntity blockEntity) {
        Direction direction = findDirection(blockEntity, false);
        return direction == null ? null : blockEntity.getBlockPos().relative(direction);
    }

    @Nullable
    private static Direction findDirection(BlockEntity blockEntity, boolean external) {
        Level level = blockEntity.getLevel();
        if (level == null) {
            return null;
        }
        BlockPos pos = blockEntity.getBlockPos();
        List<BlockPos> ownGroup = external ? StationGroup.resolve(level, pos) : List.of();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos neighborPos = pos.relative(direction);
            if (external && (ownGroup.contains(neighborPos) || blacklisted(level, neighborPos))) {
                continue;
            }
            if (handlerAt(blockEntity, direction) != null && mayOpen(neighborPos, direction.getOpposite())) {
                return direction;
            }
        }
        return null;
    }

    /** Upstream {@code ContainerCraftingStation#blacklisted}: registry name first, then classname. */
    private static boolean blacklisted(Level level, BlockPos pos) {
        List<? extends String> blacklist = ForgeweaveConfig.read(ForgeweaveConfig.CRAFTING_STATION_BLACKLIST);
        if (blacklist.isEmpty()) {
            return false;
        }
        BlockEntity neighbor = level.getBlockEntity(pos);
        if (neighbor == null) {
            return false;
        }
        Identifier registryName = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(neighbor.getType());
        if (registryName != null && blacklist.contains(registryName.toString())) {
            return true;
        }
        return blacklist.contains(neighbor.getClass().getName());
    }

    @Nullable
    private static IItemHandler handlerAt(BlockEntity blockEntity, Direction direction) {
        Level level = blockEntity.getLevel();
        BlockPos neighborPos = blockEntity.getBlockPos().relative(direction);
        return TransferBridge.itemsAt(level, neighborPos, direction.getOpposite());
    }

    /**
     * The slot-count ceiling a {@link #find}-fed side panel (Part Builder, Stencil Table) must
     * pre-build for {@code sideInventory} (issue #756): a Forgeweave chest keeps growing its {@link
     * IItemHandler} while the panel's menu is open -- including through insertions made via that
     * very panel -- because its backing {@link net.minecraft.world.SimpleContainer} array is always
     * {@link ChestBlockEntity#MAX_SLOTS} regardless of the chest's current logical size ({@link
     * ChestBlockEntity} class javadoc). A slot count captured once at menu-open time (plain {@link
     * IItemHandler#getSlots()}) leaves any slot the chest grows into afterward unbacked by a {@code
     * Slot} in the already-open menu -- unreachable until the GUI is reopened, the reported defect.
     * Building the whole {@value ChestBlockEntity#MAX_SLOTS}-slot range up front sidesteps that,
     * mirroring what {@code ChestMenu} already does for the chest's own GUI.
     *
     * <p>Any other neighbor's {@link IItemHandler#getSlots()} cannot change once queried -- nothing
     * else in Forgeweave grows -- so its current count is already the safe ceiling; padding a static,
     * differently-sized handler (a vanilla chest, a hopper) out to 256 would instead let the panel
     * address slot indices the real handler doesn't have.
     */
    public static int maxSlots(BlockEntity blockEntity, @Nullable IItemHandler sideInventory) {
        if (sideInventory == null) {
            return 0;
        }
        BlockPos sidePos = findPos(blockEntity);
        Level level = blockEntity.getLevel();
        if (sidePos != null && level != null && level.getBlockEntity(sidePos) instanceof ChestBlockEntity) {
            return ChestBlockEntity.MAX_SLOTS;
        }
        return sideInventory.getSlots();
    }
}
