package dev.gkissel.forgeweave.block;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import org.jetbrains.annotations.Nullable;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Punji Sticks: upstream 1.12's {@code gadgets/block/BlockPunji} (NOTICE.md). Sharpened sugar cane
 * that sits on any sturdy face, floor, ceiling or wall, and hurts whatever walks into it.
 *
 * <ul>
 *   <li>{@link #FACING} points at the block the sticks are stuck to, as upstream's does: a click on
 *       a face places them facing the opposite way, and they pop off once that face is gone.
 *   <li>The contact damage is upstream's {@code onEntityCollidedWithBlock}: 3 cactus damage, plus
 *       1.5 per block fallen and 2 more when the entity lands on them falling, and 1 second of
 *       Slowness II.
 *   <li>{@link #NORTH}, {@link #EAST}, {@link #NORTHEAST} and {@link #NORTHWEST} add the connecting
 *       sticks drawn between neighbours stuck to the same face. Upstream computed them in
 *       {@code getActualState}; here they are state, refreshed by {@link #updateShape} for the two
 *       side neighbours and by {@link #refreshDiagonals} for the corners, which vanilla never
 *       notifies. The four directions are the model's own north and west turned with the model,
 *       see {@link #sides}.
 * </ul>
 */
@EventBusSubscriber(modid = Forgeweave.MODID)
public class PunjiBlock extends Block {

    public static final MapCodec<PunjiBlock> CODEC = simpleCodec(PunjiBlock::new);

    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty NORTHEAST = BooleanProperty.create("northeast");
    public static final BooleanProperty NORTHWEST = BooleanProperty.create("northwest");

    /** Upstream's flat contact damage. */
    public static final float BASE_DAMAGE = 3.0F;
    /** Upstream's extra damage per block fallen. */
    public static final float FALL_DAMAGE_PER_BLOCK = 1.5F;
    /** Upstream's flat extra damage for landing on the sticks while falling. */
    public static final float FALL_DAMAGE_BONUS = 2.0F;
    /** Upstream's Slowness: 20 ticks, amplifier 1 (Slowness II). */
    public static final int SLOWNESS_TICKS = 20;
    public static final int SLOWNESS_AMPLIFIER = 1;

    /** Upstream's {@code BOUNDS}, in pixels, one box per facing. */
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Map.of(
            Direction.DOWN, Block.box(3, 0, 3, 13, 6, 13),
            Direction.UP, Block.box(3, 10, 3, 13, 16, 13),
            Direction.NORTH, Block.box(3, 3, 0, 13, 13, 6),
            Direction.SOUTH, Block.box(3, 3, 10, 13, 13, 16),
            Direction.EAST, Block.box(10, 3, 3, 16, 13, 13),
            Direction.WEST, Block.box(0, 3, 3, 6, 13, 13)));

    public PunjiBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.DOWN)
                .setValue(NORTH, false).setValue(EAST, false)
                .setValue(NORTHEAST, false).setValue(NORTHWEST, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, NORTH, EAST, NORTHEAST, NORTHWEST);
    }

    /**
     * The world directions of the model's north and west for each facing, matching the x/y turns
     * the blockstate gives the model ({@code ForgeweaveBlockStateProvider#punji}): floor unturned,
     * ceiling x 180, walls x 90 and then y 0, 90, 180, 270 for south, west, north, east.
     */
    public static Direction[] sides(Direction facing) {
        return switch (facing) {
            case DOWN -> new Direction[] {Direction.NORTH, Direction.WEST};
            case UP -> new Direction[] {Direction.SOUTH, Direction.WEST};
            case SOUTH -> new Direction[] {Direction.DOWN, Direction.WEST};
            case WEST -> new Direction[] {Direction.DOWN, Direction.NORTH};
            case NORTH -> new Direction[] {Direction.DOWN, Direction.EAST};
            case EAST -> new Direction[] {Direction.DOWN, Direction.SOUTH};
        };
    }

    /** {@code state} with its four connection flags read off the world around {@code pos}. */
    public BlockState connect(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        Direction[] sides = sides(facing);
        BlockPos north = pos.relative(sides[0]);
        return state.setValue(NORTH, sameFacing(level, north, facing))
                .setValue(EAST, sameFacing(level, pos.relative(sides[1]), facing))
                .setValue(NORTHEAST, sameFacing(level, north.relative(sides[1]), facing))
                .setValue(NORTHWEST, sameFacing(level, north.relative(sides[1].getOpposite()), facing));
    }

    private boolean sameFacing(LevelReader level, BlockPos pos, Direction facing) {
        BlockState other = level.getBlockState(pos);
        return other.is(this) && other.getValue(FACING) == facing;
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(FACING, context.getClickedFace().getOpposite());
        return state.canSurvive(context.getLevel(), context.getClickedPos())
                ? connect(state, context.getLevel(), context.getClickedPos())
                : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos support = pos.relative(facing);
        return level.getBlockState(support).isFaceSturdy(level, support, facing.getOpposite());
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction direction, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        if (direction == state.getValue(FACING) && !state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return connect(state, level, pos);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!oldState.is(this)) {
            refreshDiagonals(level, pos, state.getValue(FACING));
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        refreshDiagonals(level, pos, state.getValue(FACING));
    }

    /** Re-reads the connections of the four corner neighbours in the sticks' own plane. */
    private void refreshDiagonals(Level level, BlockPos pos, Direction facing) {
        Direction[] sides = sides(facing);
        for (Direction a : new Direction[] {sides[0], sides[0].getOpposite()}) {
            for (Direction b : new Direction[] {sides[1], sides[1].getOpposite()}) {
                BlockPos corner = pos.relative(a).relative(b);
                BlockState other = level.getBlockState(corner);
                if (other.is(this) && other.getValue(FACING) == facing) {
                    BlockState updated = connect(other, level, corner);
                    if (updated != other) {
                        level.setBlock(corner, updated, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    /** Upstream's contact damage, see the class javadoc. */
    public static float contactDamage(double fallDistance) {
        float damage = BASE_DAMAGE;
        if (fallDistance > 0) {
            damage += (float) fallDistance * FALL_DAMAGE_PER_BLOCK + FALL_DAMAGE_BONUS;
        }
        return damage;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity,
            InsideBlockEffectApplier effectApplier, boolean isPrecise) {
        if (level instanceof ServerLevel serverLevel && entity instanceof LivingEntity living) {
            living.hurtServer(serverLevel, level.damageSources().cactus(), contactDamage(living.fallDistance));
            living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, SLOWNESS_TICKS, SLOWNESS_AMPLIFIER));
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    /**
     * Upstream's {@code tile.tconstruct.punji.tooltip}, added from the tooltip event because 1.21.5
     * dropped {@code Block#appendHoverText} (see {@link SlimeSaplingBlock}).
     */
    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().getItem() instanceof BlockItem item && item.getBlock() instanceof PunjiBlock) {
            List<Component> tooltip = event.getToolTip();
            tooltip.add(Math.min(1, tooltip.size()), Component.translatable("tooltip.forgeweave.punji_sticks"));
        }
    }
}
