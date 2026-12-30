package dev.gkissel.forgeweave.tool;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Asks before an effect changes a block, or uses a block or an entity, other than the one the player clicked.
 * The game asks for the clicked one. Everything else an effect reaches is asked for here, one at a time and in
 * the name of whoever caused it, through the events NeoForge posts for the same action done by hand. So any mod
 * that listens to those has its say, and none is named here.
 *
 * <p>Ask last, right before the change and after any roll: a listener may take the question for the deed. A
 * refusal costs nothing, so charge durability, energy and experience after the answer.
 *
 * <p>Damage is not asked for here. {@code LivingEntity#hurt} asks by itself, given a source that names the
 * attacker. See {@code combat.Refusal} for what comes with the damage.
 */
public final class AreaPermission {

    /** Whether {@code breaker} may break the block at {@code pos}. Only a player is asked about. */
    public static boolean mayBreak(ServerLevel level, BlockPos pos, @Nullable LivingEntity breaker) {
        if (!(breaker instanceof ServerPlayer player)) {
            return true;
        }
        return player.mayInteract(level, pos) && AoeHarvest.withoutArea(() -> !CommonHooks.fireBlockBreak(level,
                player.gameMode.getGameModeForPlayer(), player, pos, level.getBlockState(pos)).isCanceled());
    }

    /** Whether {@code placer} may put {@code placed} at {@code pos}. */
    public static boolean mayPlace(ServerLevel level, BlockPos pos, BlockState placed, @Nullable LivingEntity placer) {
        return !(placer instanceof Player player && !player.mayInteract(level, pos))
                && !NeoForge.EVENT_BUS.post(new Placing(level, pos, placed, placer)).isCanceled();
    }

    /** {@link #mayPlace}, and {@link #mayBreak} too if there is a block at {@code pos} that would be gone. */
    public static boolean mayReplace(ServerLevel level, BlockPos pos, BlockState placed, @Nullable LivingEntity placer) {
        return (level.getBlockState(pos).isAir() || mayBreak(level, pos, placer)) && mayPlace(level, pos, placed, placer);
    }

    /** Whether {@code player} may use the item in {@code hand} on the block at {@code pos}. */
    public static boolean mayUseItemOn(Player player, InteractionHand hand, BlockPos pos, Direction face) {
        if (!mayInteract(player, pos)) {
            return false;
        }
        PlayerInteractEvent.RightClickBlock click = CommonHooks.onRightClickBlock(player, hand, pos, clickOn(pos, face));
        return !click.isCanceled() && !click.getUseItem().isFalse();
    }

    /**
     * Whether {@code player} may open the block at {@code pos}. The click has no item in it: the player holds
     * whatever they hold, but nobody is using that on the block.
     */
    public static boolean mayOpen(Player player, BlockPos pos, Direction face) {
        if (!mayInteract(player, pos)) {
            return false;
        }
        PlayerInteractEvent.RightClickBlock click = new PlayerInteractEvent.RightClickBlock(player,
                InteractionHand.MAIN_HAND, pos, clickOn(pos, face)) {
            @Override
            public ItemStack getItemStack() {
                return ItemStack.EMPTY;
            }
        };
        NeoForge.EVENT_BUS.post(click);
        return !click.isCanceled() && !click.getUseBlock().isFalse();
    }

    private static boolean mayInteract(Player player, BlockPos pos) {
        return !(player.level() instanceof ServerLevel level) || player.mayInteract(level, pos);
    }

    private static BlockHitResult clickOn(BlockPos pos, Direction face) {
        return new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
    }

    /**
     * Whether a tool used in {@code context} may turn its block from {@code before} into {@code after}. Follow a
     * yes with {@link #place}. No also if a listener changed the block meanwhile.
     *
     * @param extra whether it is not the block the player clicked, whose click the game has asked for
     */
    static boolean mayTransform(ServerLevel level, UseOnContext context, BlockState before, BlockState after, boolean extra) {
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        return (!extra || player == null || mayUseItemOn(player, context.getHand(), pos, context.getClickedFace()))
                && mayPlace(level, pos, after, player) && level.getBlockState(pos) == before;
    }

    /**
     * Runs {@code change}, whose blocks have all been asked for. NeoForge would ask again when the item's use is
     * over, for all of them at once, so it does not get to see them.
     */
    static void place(ServerLevel level, Runnable change) {
        boolean captured = level.captureBlockSnapshots;
        level.captureBlockSnapshots = false;
        try {
            change.run();
        } finally {
            level.captureBlockSnapshots = captured;
        }
    }

    /**
     * Runs {@code use}, a right click of {@code player}'s tool that asks for the blocks or entities it reaches. A
     * listener that hears of one may use the tool on it, and that must not start the use over, so a use from
     * within another fails before it asks anything. The outer one goes on with what is left. A client asks nobody.
     */
    static InteractionResult withoutRepeat(@Nullable Player player, Supplier<InteractionResult> use) {
        if (!(player instanceof ServerPlayer)) {
            return use.get();
        }
        if (!USING.add(player)) {
            return InteractionResult.FAIL;
        }
        try {
            return use.get();
        } finally {
            USING.remove(player);
        }
    }

    /** Whose tool is asking right now. Server thread only. */
    private static final Set<Player> USING = new HashSet<>();

    /** Whether {@code player} may use the item in {@code hand} on {@code entity}. */
    public static boolean mayUseItemOn(Player player, InteractionHand hand, Entity entity) {
        return CommonHooks.onInteractEntity(player, entity, hand) == null;
    }

    /**
     * Runs {@code change}, vanilla code that places blocks without asking, and then asks for each block it
     * placed in the name of {@code placer}. Neither clients nor neighbours hear of one that is refused. This is
     * what NeoForge does around an item used on a block ({@code CommonHooks#onPlaceItemIntoWorld}).
     */
    public static void askForEachBlock(ServerLevel level, @Nullable LivingEntity placer, Runnable change) {
        if (level.captureBlockSnapshots) {
            change.run(); // inside somebody else's capture, who will ask
            return;
        }
        List<BlockSnapshot> placed;
        level.captureBlockSnapshots = true;
        try {
            change.run();
        } finally {
            level.captureBlockSnapshots = false;
            placed = List.copyOf(level.capturedBlockSnapshots);
            level.capturedBlockSnapshots.clear();
        }
        List<BlockSnapshot> refused = new ArrayList<>();
        List<BlockSnapshot> allowed = new ArrayList<>();
        for (BlockSnapshot before : placed) {
            boolean isRefused = placer instanceof Player player && !player.mayInteract(level, before.getPos())
                    || EventHooks.onBlockPlace(placer, before, Direction.UP);
            (isRefused ? refused : allowed).add(before);
        }
        for (BlockSnapshot before : refused.reversed()) { // the last first, for a block that changed twice
            level.restoringBlockSnapshots = true;
            before.restore(before.getFlags() | Block.UPDATE_CLIENTS);
            level.restoringBlockSnapshots = false;
        }
        for (BlockSnapshot before : allowed) {
            BlockPos pos = before.getPos();
            BlockState now = level.getBlockState(pos);
            now.onPlace(level, pos, before.getState(), false);
            level.markAndNotifyBlock(pos, level.getChunkAt(pos), before.getState(), now, before.getFlags(), 512);
        }
    }

    /**
     * The question before a block is placed. NeoForge's own event reads the placed block from the world, which
     * still has the old one, and a listener that looks at it would answer for the wrong block.
     */
    private static final class Placing extends BlockEvent.EntityPlaceEvent {
        private final BlockState placed;

        Placing(ServerLevel level, BlockPos pos, BlockState placed, @Nullable Entity placer) {
            super(BlockSnapshot.create(level.dimension(), level, pos), level.getBlockState(pos.below()), placer);
            this.placed = placed;
        }

        @Override
        public BlockState getState() {
            return placed;
        }

        @Override
        public BlockState getPlacedBlock() {
            return placed;
        }
    }

    private AreaPermission() {}
}
