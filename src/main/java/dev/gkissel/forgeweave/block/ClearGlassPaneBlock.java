package dev.gkissel.forgeweave.block;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The pane form of clear glass and of its 16 stained colors (issue #1494). It attaches the way every
 * vanilla pane does, which is what {@link IronBarsBlock} supplies, and keeps vanilla's 32 block states.
 *
 * <p>The full block stores its neighbours in the state ({@link ConnectedGlassBlock}). Doing that here
 * would take 2048 states per color, so {@link #shape} answers the same question at render time instead,
 * for {@code client.model.ConnectedPaneBakedModel}.
 */
public class ClearGlassPaneBlock extends IronBarsBlock {

    /** The bit {@link Shape#above()} and {@link Shape#below()} use for the pane's middle post. */
    public static final int POST = 1 << 4;

    @Nullable
    private final Integer beaconColor;

    /** @param beaconColor the color this pane gives a beacon beam, or null to leave the beam alone */
    public ClearGlassPaneBlock(@Nullable Integer beaconColor, Properties properties) {
        super(properties);
        this.beaconColor = beaconColor;
    }

    @Nullable
    @Override
    public Integer getBeaconColorMultiplier(BlockState state, LevelReader level, BlockPos pos, BlockPos beaconPos) {
        return beaconColor;
    }

    /**
     * What one placed pane has around it. Each value is a set of {@link #bit arm bits}.
     *
     * @param arms    the arms this pane has
     * @param joined  the arms that run on into the same pane, so no frame line is drawn there
     * @param covered the arms whose end touches any pane that reaches back, so no end face is drawn
     * @param above   the parts the same pane above continues, {@link #POST} included
     * @param below   the parts the same pane below continues, {@link #POST} included
     */
    public record Shape(int arms, int joined, int covered, int above, int below) {

        public boolean arm(Direction side) {
            return (arms & bit(side)) != 0;
        }
    }

    public static int bit(Direction side) {
        return 1 << side.get2DDataValue();
    }

    /** The shape {@code state} has with nothing known about its neighbours. */
    public static Shape isolatedShape(BlockState state) {
        return new Shape(arms(state), 0, 0, 0, 0);
    }

    /** The shape of the pane {@code state} at {@code pos}, read from its six neighbours. */
    public static Shape shape(BlockGetter level, BlockPos pos, BlockState state) {
        int arms = arms(state);
        int joined = 0;
        int covered = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if ((arms & bit(side)) == 0) {
                continue;
            }
            BlockState neighbour = level.getBlockState(pos.relative(side));
            if (neighbour.getBlock() instanceof IronBarsBlock
                    && neighbour.getValue(PROPERTY_BY_DIRECTION.get(side.getOpposite()))) {
                covered |= bit(side);
                if (neighbour.is(state.getBlock())) {
                    joined |= bit(side);
                }
            }
        }
        return new Shape(arms, joined, covered, continued(level.getBlockState(pos.above()), state, arms),
                continued(level.getBlockState(pos.below()), state, arms));
    }

    private static int continued(BlockState other, BlockState state, int arms) {
        return other.is(state.getBlock()) ? POST | (arms & arms(other)) : 0;
    }

    private static int arms(BlockState state) {
        int arms = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (state.getValue(PROPERTY_BY_DIRECTION.get(side))) {
                arms |= bit(side);
            }
        }
        return arms;
    }
}
