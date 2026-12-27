package dev.gkissel.forgeweave.block;

import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The slime channel (issue #1497): half a block of running slime that pushes whatever is inside it.
 * It lies on a floor, a wall or a ceiling, flows in one of eight directions there, turns corners into
 * the next channel and stops while it has a redstone signal. Ported from upstream 1.12's
 * {@code BlockSlimeChannel} and {@code TileSlimeChannel} (NOTICE.md).
 *
 * <p>Upstream keeps the side and direction in a tile entity because 1.12 metadata has no room for
 * them, and works the connection out while drawing. A block state holds all of it here, so there is no
 * block entity. Upstream also tells the game that an entity in the slime is in water; that half is
 * {@link SlimeChannelMovement}.
 */
public class SlimeChannelBlock extends Block {

    public static final MapCodec<SlimeChannelBlock> CODEC = simpleCodec(SlimeChannelBlock::new);

    /** How a channel turns a corner into another one: upstream's {@code ChannelConnected}. */
    public enum Connection implements StringRepresentable {
        /** A plain half block. */
        NONE,
        /** The channel behind lies on the wall this one flows towards, so only a quarter is left. */
        INNER,
        /** The channel in front lies on the wall this one flows from, so a quarter is added to reach it. */
        OUTER;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** The face of the block the slime lies against. */
    public static final DirectionProperty SIDE = DirectionProperty.create("side");
    public static final EnumProperty<ChannelDirection> DIRECTION =
            EnumProperty.create("direction", ChannelDirection.class);
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    public static final EnumProperty<Connection> CONNECTED =
            EnumProperty.create("connected", Connection.class);

    /** Speed added each tick by every channel an entity touches, in blocks per tick. */
    private static final double SPEED = 0.01D;
    private static final double ITEM_SPEED = SPEED * 1.5D;
    /** Upward flow is this much stronger, to make up for gravity. */
    private static final double UPWARD_FACTOR = 3.0D;

    public SlimeChannelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(SIDE, Direction.DOWN)
                .setValue(DIRECTION, ChannelDirection.NORTH)
                .setValue(POWERED, false)
                .setValue(CONNECTED, Connection.NONE));
    }

    @Override
    protected MapCodec<? extends SlimeChannelBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SIDE, DIRECTION, POWERED, CONNECTED);
    }

    // ---- placement and connections ----

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction side = context.getClickedFace().getOpposite();
        BlockPos pos = context.getClickedPos();
        BlockState state = defaultBlockState()
                .setValue(SIDE, side)
                .setValue(DIRECTION, placementDirection(side, context.getClickLocation().subtract(Vec3.atLowerCornerOf(pos)),
                        context.getRotation(), context.isSecondaryUseActive()))
                .setValue(POWERED, context.getLevel().hasNeighborSignal(pos));
        return connect(state, context.getLevel(), pos);
    }

    /**
     * The flow of a channel placed on {@code side} with a click at {@code hit}: the third of the face
     * that was clicked, or the way the player looks for the middle of it. Sneaking turns it around.
     */
    public static ChannelDirection placementDirection(Direction side, Vec3 hit, float yRot, boolean sneaking) {
        int x = (int) (hit.x * 16);
        int z = (int) (hit.z * 16);
        int u = switch (side) {
            case SOUTH -> 15 - x;
            case WEST -> 15 - z;
            case EAST -> z;
            default -> x;
        };
        int v = side.getAxis() == Direction.Axis.Y ? z : 15 - (int) (hit.y * 16);
        ChannelDirection direction;
        if (v < 5) {
            direction = u < 5 ? ChannelDirection.NORTHWEST : u > 10 ? ChannelDirection.NORTHEAST : ChannelDirection.NORTH;
        } else if (v > 10) {
            direction = u < 5 ? ChannelDirection.SOUTHWEST : u > 10 ? ChannelDirection.SOUTHEAST : ChannelDirection.SOUTH;
        } else if (u < 5) {
            direction = ChannelDirection.WEST;
        } else if (u > 10) {
            direction = ChannelDirection.EAST;
        } else {
            direction = ChannelDirection.fromIndex(Mth.floor(yRot * 8.0F / 360.0F + 0.5D));
            // On a wall, looking straight at it means up.
            direction = switch (side) {
                case SOUTH -> direction.getOpposite();
                case WEST -> direction.rotate90();
                case EAST -> direction.rotate90().getOpposite();
                default -> direction;
            };
        }
        return sneaking ? direction.getOpposite() : direction;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor level,
            BlockPos pos, BlockPos facingPos) {
        return facing.getAxis() == state.getValue(SIDE).getAxis() ? connect(state, level, pos) : state;
    }

    /** Upstream's {@code getActualState}: a whole piece in front wins over a partial one behind. */
    private static BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
        Direction side = state.getValue(SIDE);
        Direction flow = state.getValue(DIRECTION).getFlow(side);
        BlockState front = level.getBlockState(pos.relative(side.getOpposite()));
        BlockState back = level.getBlockState(pos.relative(side));
        Connection connection = Connection.NONE;
        if (flow != null && front.getBlock() instanceof SlimeChannelBlock && front.getValue(SIDE).getOpposite() == flow) {
            connection = Connection.OUTER;
        } else if (flow != null && back.getBlock() instanceof SlimeChannelBlock && back.getValue(SIDE) == flow) {
            connection = Connection.INNER;
        }
        return state.setValue(CONNECTED, connection);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return turned(state, rotation::rotate);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return turned(state, mirror::mirror);
    }

    private static BlockState turned(BlockState state, UnaryOperator<Direction> turn) {
        Direction side = state.getValue(SIDE);
        Direction newSide = turn.apply(side);
        List<Direction> flows = state.getValue(DIRECTION).getFlows(side).stream().map(turn).toList();
        for (ChannelDirection direction : ChannelDirection.values()) {
            List<Direction> candidate = direction.getFlows(newSide);
            if (candidate.size() == flows.size() && candidate.containsAll(flows)) {
                return state.setValue(SIDE, newSide).setValue(DIRECTION, direction);
            }
        }
        return state;
    }

    // ---- redstone ----

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        updatePower(state, level, pos);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos neighbourPos,
            boolean movedByPiston) {
        updatePower(state, level, pos);
    }

    private static void updatePower(BlockState state, Level level, BlockPos pos) {
        boolean powered = level.hasNeighborSignal(pos);
        if (!level.isClientSide && powered != state.getValue(POWERED)) {
            level.setBlockAndUpdate(pos, state.setValue(POWERED, powered));
        }
    }

    // ---- flow ----

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (state.getValue(POWERED)) {
            return;
        }
        Direction side = state.getValue(SIDE);
        List<Direction> flows = state.getValue(DIRECTION).getFlows(side);
        AABB corner = corner(state);
        boolean inFlow = entity.getBoundingBox().intersects(main(state).move(pos));
        boolean inCorner = corner != null && entity.getBoundingBox().intersects(corner.move(pos));
        if (!inFlow && !inCorner) {
            return;
        }
        if (entity.isAlive()) {
            entity.setAirSupply(entity.getMaxAirSupply());
        }
        entity.clearFire();
        entity.resetFallDistance();
        if (!movesHere(entity)) {
            return;
        }

        // Slime is thick: falling through it takes twice the effort, unless it flows down itself.
        boolean falling = entity.getDeltaMovement().y < 0
                && (inFlow ? !flows.contains(Direction.DOWN) : side != Direction.DOWN);
        if (falling) {
            entity.setDeltaMovement(entity.getDeltaMovement().multiply(1.0D, 0.5D, 1.0D));
        }
        boolean item = entity instanceof ItemEntity;
        double speed = item ? ITEM_SPEED : SPEED;
        Vec3 push = Vec3.ZERO;
        if (inFlow) {
            for (Direction flow : flows) {
                push = push.add(push(flow, speed));
            }
        }
        if (inCorner) {
            push = push.add(push(side, speed));
        }
        if (item && push.y > 0) {
            entity.setOnGround(false);
        }
        entity.setDeltaMovement(entity.getDeltaMovement().add(push));
    }

    private static Vec3 push(Direction flow, double speed) {
        return Vec3.atLowerCornerOf(flow.getNormal()).scale(flow == Direction.UP ? speed * UPWARD_FACTOR : speed);
    }

    /**
     * Whether this side of the game moves {@code entity}. A player and anything they steer move on
     * their own client, so the push is theirs to predict and the server only checks where they end up;
     * mobs move on the server. Items and other loose things move on both.
     */
    static boolean movesHere(Entity entity) {
        if (entity instanceof Player player) {
            return player.isLocalPlayer();
        }
        return !(entity instanceof LivingEntity || entity.getControllingPassenger() != null)
                || entity.isControlledByLocalInstance();
    }

    /** Whether {@code box} reaches into this channel's slime at {@code pos}, running or not. */
    static boolean contains(BlockState state, BlockPos pos, AABB box) {
        AABB corner = corner(state);
        return box.intersects(main(state).move(pos)) || corner != null && box.intersects(corner.move(pos));
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false; // upstream's Material.CLAY blocks movement as far as path finding goes
    }

    // ---- shape ----

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.create(main(state));
    }

    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        AABB corner = corner(state);
        VoxelShape main = Shapes.create(main(state));
        return corner == null ? main : Shapes.or(main, Shapes.create(corner));
    }

    /** Hides a face that the slime of the same channel next to it covers whole. */
    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacent, Direction face) {
        if (!adjacent.is(this)) {
            return false;
        }
        for (int octant = 0; octant < 8; octant++) {
            if (onSide(octant, face) && fills(state, octant) && !fills(adjacent, octant ^ 1 << face.getAxis().ordinal())) {
                return false;
            }
        }
        return true;
    }

    /** Whether the slime fills {@code octant}, an eighth of the block with one bit for x, y and z each. */
    private static boolean fills(BlockState state, int octant) {
        Direction side = state.getValue(SIDE);
        Direction flow = state.getValue(DIRECTION).getFlow(side);
        Connection connection = flow == null ? Connection.NONE : state.getValue(CONNECTED);
        return onSide(octant, side)
                ? connection != Connection.INNER || onSide(octant, flow)
                : connection == Connection.OUTER && !onSide(octant, flow);
    }

    private static boolean onSide(int octant, Direction side) {
        return (octant >> side.getAxis().ordinal() & 1) == (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0);
    }

    /** The half block against {@link #SIDE}, or the quarter an inner corner leaves of it. */
    private static AABB main(BlockState state) {
        Direction side = state.getValue(SIDE);
        AABB half = half(side);
        Direction flow = state.getValue(DIRECTION).getFlow(side);
        return state.getValue(CONNECTED) == Connection.INNER && flow != null ? half.intersect(half(flow)) : half;
    }

    /** The quarter an outer corner adds, above the back of the channel; null for the other shapes. */
    @Nullable
    private static AABB corner(BlockState state) {
        Direction side = state.getValue(SIDE);
        Direction flow = state.getValue(DIRECTION).getFlow(side);
        return state.getValue(CONNECTED) == Connection.OUTER && flow != null
                ? half(side.getOpposite()).intersect(half(flow.getOpposite())) : null;
    }

    private static AABB half(Direction side) {
        return new AABB(side.getStepX() > 0 ? 0.5D : 0, side.getStepY() > 0 ? 0.5D : 0, side.getStepZ() > 0 ? 0.5D : 0,
                side.getStepX() < 0 ? 0.5D : 1, side.getStepY() < 0 ? 0.5D : 1, side.getStepZ() < 0 ? 0.5D : 1);
    }

    /** Upstream's {@code tile.tconstruct.slime_channel.tooltip}. */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.forgeweave.slime_channel"));
    }
}
