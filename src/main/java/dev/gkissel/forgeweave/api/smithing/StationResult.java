package dev.gkissel.forgeweave.api.smithing;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * What came of working at a station. Exactly one of {@link #action} and {@link #refusal} is null.
 *
 * @param action   what was done, or {@code null} if it was refused
 * @param output   the finished item, empty if it was refused
 * @param returned what comes back besides: the parts a swap took out, the shards left over from a part, or the
 *                 dry sponge of a Modifier Worktable
 * @param used     how many items it takes from each input, in the order they were given; empty if refused
 * @param refusal  why not, in the words the station's screen shows a player, or {@code null} if it was done.
 *                 Where the screen says nothing and just stays empty, this says that the items make nothing
 */
public record StationResult(@Nullable Action action, ItemStack output, List<ItemStack> returned, List<Integer> used,
        @Nullable Component refusal) {

    /** What a station did with its inputs. */
    public enum Action {
        /** Made a part from a pattern and material. */
        MAKE_PART,
        /** Built a tool or armor piece from parts. */
        ASSEMBLE,
        /** Gave a damaged or broken tool durability back. */
        REPAIR,
        /** Put new parts into a finished tool. */
        SWAP_PARTS,
        /** Added to a finished tool: a modifier, an embossment or a sharpening kit's fortification. */
        MODIFY,
        /** Cut a pattern at a Stencil Table. */
        MAKE_PATTERN,
        /** Took a level off a modifier at a Modifier Worktable, moved one in the list, or hid or showed how they look. */
        REWORK_MODIFIERS
    }

    public StationResult {
        returned = List.copyOf(returned);
        used = List.copyOf(used);
    }

    /** Whether it was done, or would be if this was simulated. */
    public boolean succeeded() {
        return action != null;
    }
}
