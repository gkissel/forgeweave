package dev.gkissel.forgeweave.block;

import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;

/**
 * Which way a {@link SlimeChannelBlock} flows, relative to the side it lies against. Ported from
 * upstream 1.12's {@code BlockSlimeChannel.ChannelDirection} (NOTICE.md), in the same order, which is
 * a clockwise turn in steps of 45 degrees. On a floor or a ceiling the names are compass directions;
 * on a wall, north is up and west is left as seen by someone facing that wall.
 */
public enum ChannelDirection implements StringRepresentable {
    SOUTH,
    SOUTHWEST,
    WEST,
    NORTHWEST,
    NORTH,
    NORTHEAST,
    EAST,
    SOUTHEAST;

    private static final ChannelDirection[] VALUES = values();

    /** The direction {@code index} eighths of a turn clockwise from south. */
    public static ChannelDirection fromIndex(int index) {
        return VALUES[Math.floorMod(index, VALUES.length)];
    }

    public ChannelDirection getOpposite() {
        return fromIndex(ordinal() + 4);
    }

    public ChannelDirection rotate90() {
        return fromIndex(ordinal() + 2);
    }

    public boolean isDiagonal() {
        return ordinal() % 2 != 0;
    }

    /** The world direction a channel on {@code side} flows, or null for a diagonal. */
    @Nullable
    public Direction getFlow(Direction side) {
        return isDiagonal() ? null : straightFlow(side);
    }

    /** One world direction for a straight channel on {@code side}, two for a diagonal one. */
    public List<Direction> getFlows(Direction side) {
        return switch (this) {
            case NORTHWEST -> List.of(NORTH.straightFlow(side), WEST.straightFlow(side));
            case NORTHEAST -> List.of(NORTH.straightFlow(side), EAST.straightFlow(side));
            case SOUTHWEST -> List.of(SOUTH.straightFlow(side), WEST.straightFlow(side));
            case SOUTHEAST -> List.of(SOUTH.straightFlow(side), EAST.straightFlow(side));
            default -> List.of(straightFlow(side));
        };
    }

    private Direction straightFlow(Direction side) {
        if (side.getAxis() == Direction.Axis.Y) {
            return switch (this) {
                case NORTH -> Direction.NORTH;
                case SOUTH -> Direction.SOUTH;
                case WEST -> Direction.WEST;
                default -> Direction.EAST;
            };
        }
        return switch (this) {
            case NORTH -> Direction.UP;
            case SOUTH -> Direction.DOWN;
            case WEST -> side.getCounterClockWise();
            default -> side.getClockWise();
        };
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
