package dev.gkissel.forgeweave.compat.rs2;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.refinedmods.refinedstorage.api.autocrafting.Ingredient;
import com.refinedmods.refinedstorage.api.autocrafting.PatternLayout;
import com.refinedmods.refinedstorage.api.autocrafting.PatternType;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.resource.ResourceKey;
import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import com.refinedmods.refinedstorage.common.autocrafting.autocrafter.AutocrafterBlockEntity;
import com.refinedmods.refinedstorage.common.support.AbstractDirectionalBlock;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;

/**
 * Reads in Refined Storage's Autocrafters what the items they hand over are for (issue #1330). Their API
 * doesn't tell, so this needs classes of the mod itself. Any version may change those, and then
 * {@link CasterPatternSink} does without this.
 */
final class AutocrafterPatterns {
    /**
     * What the Autocrafter at {@code first} wants for {@code handedOver}, or nothing if none of its patterns
     * asks for just that or if two that do want different things. If they only differ in how many, the
     * lowest number counts. The list is empty if they want something that isn't an item.
     */
    static Optional<List<ItemStack>> resultOf(Level level, BlockPos first, Collection<ResourceAmount> handedOver) {
        Map<ResourceKey, Long> wanted = null;
        for (PatternLayout pattern : sentThrough(level, first)) {
            if (!isMadeOf(pattern, handedOver)) {
                continue;
            }
            Map<ResourceKey, Long> outputs = new LinkedHashMap<>();
            pattern.outputs().forEach(output -> outputs.merge(output.resource(), output.amount(), Long::sum));
            if (wanted == null) {
                wanted = outputs;
            } else if (wanted.keySet().equals(outputs.keySet())) {
                wanted.replaceAll((resource, amount) -> Math.min(amount, outputs.get(resource)));
            } else {
                return Optional.empty();
            }
        }
        return Optional.ofNullable(wanted).map(AutocrafterPatterns::items);
    }

    /**
     * The processing patterns of the Autocrafter at {@code first}, and of every one that faces it or another
     * of these. Refined Storage calls that a chain, and the last one hands over the items for all.
     */
    private static List<PatternLayout> sentThrough(Level level, BlockPos first) {
        List<PatternLayout> patterns = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(Set.of(first));
        Deque<BlockPos> chain = new ArrayDeque<>(List.of(first));
        while (!chain.isEmpty()) {
            BlockPos pos = chain.remove();
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof AutocrafterBlockEntity autocrafter)) {
                continue;
            }
            // Its patterns and upgrades. Nothing else that is public lists the patterns, and this drops nothing.
            autocrafter.getDrops().forEach(stack -> RefinedStorageApi.INSTANCE.getPattern(stack, level)
                    .filter(pattern -> pattern.layout().type() == PatternType.EXTERNAL)
                    .ifPresent(pattern -> patterns.add(pattern.layout())));
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                if (level.isLoaded(next) && AbstractDirectionalBlock.tryExtractDirection(level.getBlockState(next)) == side.getOpposite()
                        && seen.add(next)) {
                    chain.add(next);
                }
            }
        }
        return patterns;
    }

    /** Whether {@code handedOver} is all that {@code pattern} asks for and nothing else. A slot of it can allow several items. */
    private static boolean isMadeOf(PatternLayout pattern, Collection<ResourceAmount> handedOver) {
        return handedOver.stream().mapToLong(ResourceAmount::amount).sum()
                == pattern.ingredients().stream().mapToLong(Ingredient::amount).sum()
                && handedOver.stream().allMatch(given -> given.amount() <= pattern.ingredients().stream()
                        .filter(slot -> slot.inputs().contains(given.resource())).mapToLong(Ingredient::amount).sum());
    }

    private static List<ItemStack> items(Map<ResourceKey, Long> wanted) {
        List<ItemStack> items = new ArrayList<>();
        for (Map.Entry<ResourceKey, Long> output : wanted.entrySet()) {
            if (!(output.getKey() instanceof ItemResource item)) {
                return List.of();
            }
            items.add(item.toItemStack().copyWithCount((int) Math.min(output.getValue(), Integer.MAX_VALUE)));
        }
        return items;
    }

    private AutocrafterPatterns() {}
}
