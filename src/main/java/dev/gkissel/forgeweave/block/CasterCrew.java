package dev.gkissel.forgeweave.block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The Casters and Caster Hubs in the walls of one multiblock, which is how they find each other (issue
 * #986). Not saved: they sign up on every scan. One that is gone, or that another multiblock has claimed,
 * is struck off the next time somebody asks. One in an unloaded chunk stays on the list and is left out.
 */
public final class CasterCrew {
    /** From the top of the wall down, so the Hub's list and its "Fill first" always go the same way. */
    private static final Comparator<BlockPos> ORDER =
            Comparator.<BlockPos>comparingInt(pos -> -pos.getY()).thenComparing(Comparator.naturalOrder());

    private final BlockEntity host;
    private final Set<BlockPos> members = new TreeSet<>(ORDER);
    /** The last answer to {@link #casters()}. A pipe asks once for every slot it looks at. */
    private List<CasterBlockEntity> casters = List.of();
    private long castersTick = Long.MIN_VALUE;

    CasterCrew(BlockEntity host) {
        this.host = host;
    }

    void join(BlockPos pos) {
        if (members.add(pos.immutable())) {
            castersTick = Long.MIN_VALUE;
        }
    }

    /** Every loaded Caster, from the top of the wall down. */
    public List<CasterBlockEntity> casters() {
        Level level = host.getLevel();
        if (level == null) {
            return List.of();
        }
        if (castersTick != level.getGameTime() || casters.stream().anyMatch(BlockEntity::isRemoved)) {
            casters = List.copyOf(members(level, CasterBlockEntity.class));
            castersTick = level.getGameTime();
        }
        return casters;
    }

    /** Has every Hub look again. */
    void wakeHubs() {
        Level level = host.getLevel();
        if (level != null && !level.isClientSide()) {
            members(level, CasterHubBlockEntity.class).forEach(CasterPartBlockEntity::wake);
        }
    }

    private <T extends CasterPartBlockEntity> List<T> members(Level level, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (BlockPos pos : List.copyOf(members)) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof CasterPartBlockEntity part) || !host.getBlockPos().equals(part.core())) {
                members.remove(pos);
            } else if (type.isInstance(part)) {
                found.add(type.cast(part));
            }
        }
        return found;
    }
}
