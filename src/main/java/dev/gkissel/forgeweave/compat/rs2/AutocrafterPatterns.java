package dev.gkissel.forgeweave.compat.rs2;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import com.refinedmods.refinedstorage.api.autocrafting.Ingredient;
import com.refinedmods.refinedstorage.api.autocrafting.Pattern;
import com.refinedmods.refinedstorage.api.autocrafting.PatternType;
import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import com.refinedmods.refinedstorage.common.autocrafting.autocrafter.AutocrafterBlockEntity;
import com.refinedmods.refinedstorage.common.support.AbstractDirectionalBlock;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;

/** Reads the patterns in Refined Storage's Autocrafters (issue #1330). */
final class AutocrafterPatterns {
    /**
     * The patterns of the Autocrafter at {@code first}, and of every one that faces it or another of these.
     * Refined Storage calls that a chain, and the last one hands over the items for all.
     */
    static List<PatternInputs> sentThrough(Level level, BlockPos first) {
        List<PatternInputs> patterns = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(Set.of(first));
        Deque<BlockPos> chain = new ArrayDeque<>(List.of(first));
        while (!chain.isEmpty()) {
            BlockPos pos = chain.remove();
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof AutocrafterBlockEntity autocrafter)) {
                continue;
            }
            autocrafter.getPatternContainer().forEach(stack -> RefinedStorageApi.INSTANCE.getPattern(stack, level)
                    .filter(pattern -> pattern.layout().type() == PatternType.EXTERNAL)
                    .ifPresent(pattern -> patterns.add(inputs(pattern))));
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

    private static PatternInputs inputs(Pattern pattern) {
        List<PatternInputs.Slot> items = new ArrayList<>();
        boolean itemsOnly = true;
        for (Ingredient ingredient : pattern.layout().ingredients()) {
            Set<net.neoforged.neoforge.transfer.item.ItemResource> choices = ingredient.inputs().stream()
                    .filter(ItemResource.class::isInstance).map(ItemResource.class::cast)
                    .map(item -> net.neoforged.neoforge.transfer.item.ItemResource.of(item.toItemStack()))
                    .collect(Collectors.toSet());
            if (choices.isEmpty()) {
                itemsOnly = false;
            } else {
                items.add(new PatternInputs.Slot(ingredient.amount(), choices));
            }
        }
        return new PatternInputs(items, itemsOnly);
    }

    private AutocrafterPatterns() {}
}
