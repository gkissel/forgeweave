package dev.gkissel.forgeweave.caster;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

import dev.gkissel.forgeweave.block.CasterHost;
import dev.gkissel.forgeweave.block.SmelteryIoBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryStructure;
import dev.gkissel.forgeweave.block.TransferBridge;

/**
 * The side settings of a wall block (issue #986): what each of its six faces lets through, and whether
 * it pushes and pulls by itself. Made for the seared Caster and for any later wall block that faces out
 * of its multiblock and moves items.
 *
 * <p>The faces are named from the block's front, so the settings turn with it. The owner asks
 * {@link #mode(Direction)} when it hands out a capability, and {@link #pushTargets()} and
 * {@link #pullSources()} when it moves items itself.
 *
 * <p>Neither of those ever offers a block of the owner's own multiblock, where a chute would melt the
 * casts again, nor a hopper about to put the item straight back.
 */
public final class BlockSides {
    /** The faces of a block that looks at you. Left and right are yours, not the block's. */
    public enum Face implements StringRepresentable {
        FRONT("front"), BACK("back"), LEFT("left"), RIGHT("right"), TOP("top"), BOTTOM("bottom");

        private final String name;

        Face(String name) {
            this.name = name;
        }

        /** Where this face points on a block whose front points to {@code front}. */
        public Direction toward(Direction front) {
            return switch (this) {
                case FRONT -> front;
                case BACK -> front.getOpposite();
                case LEFT -> front.getClockWise();
                case RIGHT -> front.getCounterClockWise();
                case TOP -> Direction.UP;
                case BOTTOM -> Direction.DOWN;
            };
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    private static final int FACES = Face.values().length;

    /** Button ids for {@link #press}: a face's ordinal goes to its next mode, plus this to the one before. */
    public static final int PREVIOUS_BUTTON = FACES;
    public static final int PULL_BUTTON = 2 * FACES;
    public static final int PUSH_BUTTON = PULL_BUTTON + 1;
    /** How many button ids a menu has to set aside. */
    public static final int BUTTONS = PUSH_BUTTON + 1;

    private static final String TAG_PULL = "pull";
    private static final String TAG_PUSH = "push";

    private final SmelteryIoBlockEntity owner;
    private final SideMode defaultFront;
    private final Runnable onNeighbourChanged;
    private final Runnable onChanged;
    private final SideMode[] modes = new SideMode[FACES];
    private final Map<Direction, BlockCapabilityCache<ResourceHandler<ItemResource>, Direction>> neighbours = new EnumMap<>(Direction.class);
    private boolean pull;
    private boolean push;

    /**
     * @param defaultFront       what the front starts as; the other faces start the same on every block
     * @param onNeighbourChanged told when an inventory next to the owner comes or goes
     * @param onChanged          told when a setting changes, after the owner's capabilities were dropped
     */
    public BlockSides(SmelteryIoBlockEntity owner, SideMode defaultFront, Runnable onNeighbourChanged, Runnable onChanged) {
        this.owner = owner;
        this.defaultFront = defaultFront;
        this.onNeighbourChanged = onNeighbourChanged;
        this.onChanged = onChanged;
        restoreDefaults();
    }

    private void restoreDefaults() {
        for (Face face : Face.values()) {
            modes[face.ordinal()] = defaultMode(face);
        }
        pull = false;
        push = true;
    }

    /** Like a vanilla furnace: in through the top and the sides, out through the front and the bottom. */
    private SideMode defaultMode(Face face) {
        return switch (face) {
            case FRONT -> defaultFront;
            case BACK -> SideMode.OFF;
            case LEFT, RIGHT, TOP -> SideMode.INPUT;
            case BOTTOM -> SideMode.OUTPUT;
        };
    }

    // ------------------------------------------------------------------ settings

    public SideMode mode(Face face) {
        return modes[face.ordinal()];
    }

    /** The mode of the face that points to {@code side}. */
    public SideMode mode(Direction side) {
        return mode(faceAt(side));
    }

    /** The face that points to {@code side}. */
    public Face faceAt(Direction side) {
        Direction front = front();
        return Arrays.stream(Face.values()).filter(face -> face.toward(front) == side).findFirst().orElseThrow();
    }

    public void setMode(Face face, SideMode mode) {
        if (modes[face.ordinal()] != mode) {
            modes[face.ordinal()] = mode;
            changed();
        }
    }

    public boolean pulls() {
        return pull;
    }

    public void setPulls(boolean pull) {
        this.pull = pull;
        changed();
    }

    public boolean pushes() {
        return push;
    }

    public void setPushes(boolean push) {
        this.push = push;
        changed();
    }

    /** Does what a button says. Returns whether it was one of these; the id comes from a client. */
    public boolean press(int button) {
        if (button < 0 || button >= BUTTONS) {
            return false;
        }
        if (button == PULL_BUTTON) {
            setPulls(!pull);
        } else if (button == PUSH_BUTTON) {
            setPushes(!push);
        } else {
            Face face = Face.values()[button % FACES];
            choose(face, mode(face).after(button < PREVIOUS_BUTTON ? 1 : -1));
        }
        return true;
    }

    /** {@link #setMode} for whoever uses the block. Returns whether there is anything to set on that face. */
    public boolean choose(Face face, SideMode mode) {
        if (facesInside(face)) {
            return false;
        }
        setMode(face, mode);
        return true;
    }

    /** Whether {@code face} looks into the multiblock, where there is nothing to set. */
    public boolean facesInside(Face face) {
        Level level = owner.getLevel();
        BlockPos core = owner.core();
        SmelteryStructure structure = level != null && core != null && level.isLoaded(core)
                && level.getBlockEntity(core) instanceof CasterHost host ? host.structure() : null;
        return structure != null && structure.containsInterior(owner.getBlockPos().relative(face.toward(front())));
    }

    /** What the player's panel shows. */
    public SidesView view() {
        Level level = owner.getLevel();
        int inside = 0;
        List<Component> neighbourNames = new ArrayList<>();
        for (Face face : Face.values()) {
            BlockPos pos = owner.getBlockPos().relative(face.toward(front()));
            boolean known = level != null && level.isLoaded(pos) && !level.getBlockState(pos).isAir();
            neighbourNames.add(known ? level.getBlockState(pos).getBlock().getName() : Component.empty());
            inside |= facesInside(face) ? 1 << face.ordinal() : 0;
        }
        return new SidesView(owner.getBlockState(), List.of(modes), inside, pull, push, neighbourNames);
    }

    private Direction front() {
        return owner.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
    }

    /** Whoever kept a handler for a face has to ask again. */
    private void changed() {
        if (owner.getLevel() != null) {
            owner.getLevel().invalidateCapabilities(owner.getBlockPos());
        }
        onChanged.run();
    }

    // ------------------------------------------------------------------ the inventories next door

    /**
     * An inventory next door.
     *
     * @param network whose it is, see {@link OrderNetworks}, or {@code null}
     */
    public record Neighbour(IItemHandler items, @Nullable String network) {}

    /** Where finished items may go right now, front first. Empty while Push is off. */
    public List<Neighbour> pushTargets() {
        return push ? neighbours(SideMode::gives, true) : List.of();
    }

    /** Where items may be taken from right now. A face that also gives doesn't pull, or it would take back what it gave. */
    public List<IItemHandler> pullSources() {
        return pull ? neighbours(mode -> mode == SideMode.INPUT, false).stream().map(Neighbour::items).toList() : List.of();
    }

    private List<Neighbour> neighbours(Predicate<SideMode> wanted, boolean pushing) {
        List<Neighbour> found = new ArrayList<>();
        if (!(owner.getLevel() instanceof ServerLevel level)) {
            return found;
        }
        Direction front = front();
        for (Face face : Face.values()) {
            Direction side = face.toward(front);
            BlockPos pos = owner.getBlockPos().relative(side);
            if (!wanted.test(mode(face)) || !level.isLoaded(pos) || isOwnMultiblock(level, pos)
                    || pushing && isHopperInto(level.getBlockState(pos), side.getOpposite())) {
                continue;
            }
            ResourceHandler<ItemResource> handler = neighbours.computeIfAbsent(side, key -> BlockCapabilityCache.create(
                    Capabilities.Item.BLOCK, level, pos, key.getOpposite(), () -> !owner.isRemoved(),
                    onNeighbourChanged)).getCapability();
            if (handler != null) {
                found.add(new Neighbour(TransferBridge.oldItems(handler), OrderNetworks.at(level, pos, side.getOpposite())));
            }
        }
        return found;
    }

    private boolean isOwnMultiblock(Level level, BlockPos pos) {
        return pos.equals(owner.core())
                || level.getBlockEntity(pos) instanceof SmelteryIoBlockEntity io && Objects.equals(io.core(), owner.core());
    }

    private static boolean isHopperInto(BlockState state, Direction side) {
        return state.getBlock() instanceof HopperBlock && state.getValue(HopperBlock.FACING) == side;
    }

    // ------------------------------------------------------------------ persistence

    public void save(ValueOutput output) {
        for (Face face : Face.values()) {
            output.putString(face.getSerializedName(), mode(face).getSerializedName());
        }
        output.putBoolean(TAG_PULL, pull);
        output.putBoolean(TAG_PUSH, push);
    }

    /** Reads what {@link #save} wrote. Anything missing gets its default. */
    public void load(ValueInput input) {
        restoreDefaults();
        for (Face face : Face.values()) {
            modes[face.ordinal()] = SideMode.parse(input.getStringOr(face.getSerializedName(), ""), mode(face));
        }
        pull = input.getBooleanOr(TAG_PULL, false);
        push = input.getBooleanOr(TAG_PUSH, true);
    }
}
