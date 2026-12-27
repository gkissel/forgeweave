package dev.gkissel.forgeweave.modifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;

/**
 * Which modifier takes the place of which (issue #1498, maintainer decision; upstream has no such rule).
 * Applying one from {@link #REPLACES} takes every weaker one off the piece and gives its slots back,
 * ingredients excluded. The other way round is refused ({@link ModifierCompatibility#refusal}): a piece
 * never takes a modifier that something already on it replaces.
 *
 * <p>The table is the whole rule. Nothing else in the mod names a pair.
 */
public final class ModifierReplacement {

    /**
     * What each modifier replaces directly. {@link #replacedBy} follows the chain, so a modifier also
     * replaces whatever the ones it lists replace.
     */
    private static final Map<ResourceLocation, Set<ResourceLocation>> REPLACES = Map.of(
            ForgeweaveModifiers.CREATIVE_FLIGHT_ID, Set.of(ForgeweaveModifiers.ELYTRA_FLIGHT_ID),
            ForgeweaveModifiers.ELYTRA_FLIGHT_ID, Set.of(WornModifiers.DOUBLE_JUMP_ID, WornModifiers.SLOW_GLIDE_ID));

    /** Every modifier {@code id} takes the place of, however long the chain. */
    public static Set<ResourceLocation> replacedBy(ResourceLocation id) {
        Set<ResourceLocation> direct = REPLACES.get(id);
        if (direct == null) {
            return Set.of();
        }
        Set<ResourceLocation> all = new LinkedHashSet<>(direct);
        direct.forEach(weaker -> all.addAll(replacedBy(weaker)));
        return all;
    }

    /** Whether {@code stronger} takes the place of {@code weaker}. */
    public static boolean replaces(ResourceLocation stronger, ResourceLocation weaker) {
        return REPLACES.containsKey(stronger) && replacedBy(stronger).contains(weaker);
    }

    /**
     * Whether buying {@code weaker} along with {@code stronger} throws its reagents away. Creative flight
     * asks for the elytra flight it replaces, so that pair is no waste.
     */
    public static boolean wastes(ResourceLocation stronger, ResourceLocation weaker) {
        return replaces(stronger, weaker) && !needsFirst(stronger, weaker);
    }

    private static boolean needsFirst(ResourceLocation stronger, ResourceLocation weaker) {
        Modifier modifier = ForgeweaveModifiers.get(stronger);
        return modifier != null && modifier.requiresElytraFlightFirst()
                && weaker.equals(ForgeweaveModifiers.ELYTRA_FLIGHT_ID);
    }

    /** What has to go on before {@code id} and comes off again when it does, or nothing. */
    static List<ResourceLocation> neededFirst(ResourceLocation id) {
        return replacedBy(id).stream().filter(weaker -> needsFirst(id, weaker)).toList();
    }

    /** {@code tool} with everything {@code incoming} replaces taken off: the same stack when that is nothing. */
    static ItemStack makeRoomFor(ItemStack tool, ResourceLocation incoming) {
        return without(tool, replacedBy(incoming));
    }

    /**
     * {@code tool} with every modifier taken off that another one on it replaces, or the same stack.
     * Pieces made before the rule can carry both.
     */
    static ItemStack settled(ItemStack tool) {
        return without(tool, outranked(tool));
    }

    /**
     * {@link #settled} in place, for a carried piece ({@code ArmorPieceItem#inventoryTick}). Answers
     * whether anything changed, so a piece that is already right is never written.
     */
    public static boolean settle(ItemStack stack) {
        Set<ResourceLocation> gone = outranked(stack);
        if (gone.isEmpty()) {
            return false;
        }
        remove(stack, gone);
        return true;
    }

    /**
     * What going from {@code before} to {@code after} takes off because something on {@code after}
     * replaces it. The station lists these before the player takes the result.
     */
    public static List<ModifierEntry> lost(ItemStack before, ItemStack after) {
        List<ModifierEntry> lost = new ArrayList<>();
        for (ModifierEntry entry : ForgeweaveModifiers.of(before)) {
            if (ForgeweaveModifiers.entry(after, entry.id()) == null && isOutranked(after, entry.id())) {
                lost.add(entry);
            }
        }
        return lost;
    }

    private static Set<ResourceLocation> outranked(ItemStack stack) {
        Set<ResourceLocation> gone = Set.of();
        for (ModifierEntry entry : ForgeweaveModifiers.of(stack)) {
            if (REPLACES.containsKey(entry.id())) {
                for (ResourceLocation weaker : replacedBy(entry.id())) {
                    if (ForgeweaveModifiers.entry(stack, weaker) != null) {
                        gone = gone.isEmpty() ? new LinkedHashSet<>() : gone;
                        gone.add(weaker);
                    }
                }
            }
        }
        return gone;
    }

    private static boolean isOutranked(ItemStack stack, ResourceLocation id) {
        return ForgeweaveModifiers.of(stack).stream().anyMatch(entry -> replaces(entry.id(), id));
    }

    private static ItemStack without(ItemStack tool, Set<ResourceLocation> ids) {
        if (ForgeweaveModifiers.of(tool).stream().noneMatch(entry -> ids.contains(entry.id()))) {
            return tool;
        }
        ItemStack result = tool.copy();
        remove(result, ids);
        return result;
    }

    /**
     * Takes {@code ids} off {@code stack}. The slots come back by themselves, since a free slot is one
     * no entry occupies. A level that came from fusion never took a slot: it was matched by a granted
     * one ({@code ForgeweaveDataComponents#GRANTED_SLOTS}), which has to go with it, or fusing and
     * replacing in turn would add a slot each round.
     */
    private static void remove(ItemStack stack, Set<ResourceLocation> ids) {
        Map<ResourceLocation, Integer> rungs =
                new HashMap<>(stack.getOrDefault(ForgeweaveDataComponents.FUSION_LEVELS.get(), Map.of()));
        int granted = stack.getOrDefault(ForgeweaveDataComponents.GRANTED_SLOTS.get(), 0);
        List<ModifierEntry> kept = new ArrayList<>();
        for (ModifierEntry entry : ForgeweaveModifiers.of(stack)) {
            if (!ids.contains(entry.id())) {
                kept.add(entry);
                continue;
            }
            Integer fused = rungs.remove(entry.id());
            if (fused != null) {
                granted -= ForgeweaveModifiers.occupiedSlots(entry.id(), entry.level())
                        - ForgeweaveModifiers.occupiedSlots(entry.id(), Math.max(0, entry.level() - fused));
            }
        }
        stack.set(ForgeweaveDataComponents.MODIFIERS.get(), List.copyOf(kept));
        if (rungs.isEmpty()) {
            stack.remove(ForgeweaveDataComponents.FUSION_LEVELS.get());
        } else {
            stack.set(ForgeweaveDataComponents.FUSION_LEVELS.get(), Map.copyOf(rungs));
        }
        if (granted > 0) {
            stack.set(ForgeweaveDataComponents.GRANTED_SLOTS.get(), granted);
        } else {
            stack.remove(ForgeweaveDataComponents.GRANTED_SLOTS.get());
        }
        ModifierApplication.rebake(stack);
    }

    private ModifierReplacement() {}
}
