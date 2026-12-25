package dev.gkissel.forgeweave.compat.rs2;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import com.refinedmods.refinedstorage.api.autocrafting.Ingredient;
import com.refinedmods.refinedstorage.api.autocrafting.Pattern;
import com.refinedmods.refinedstorage.api.autocrafting.PatternType;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import com.refinedmods.refinedstorage.common.autocrafting.autocrafter.AutocrafterBlockEntity;
import com.refinedmods.refinedstorage.common.support.AbstractDirectionalBlock;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;

/**
 * Reads the patterns in Refined Storage's Autocrafters (issue #1330). Their API doesn't tell what the items
 * they hand over are for, so this needs classes of the mod itself. Any version may change those, and then
 * {@link ForgeweaveRs2Compat} does without this.
 */
final class AutocrafterPatterns {
    /**
     * The patterns of the Autocrafter at {@code first}, and of every one that faces it or another of these.
     * Refined Storage calls that a chain, and the last one hands over the items for all.
     */
    static List<SentPattern> sentThrough(Level level, BlockPos first) {
        List<SentPattern> patterns = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(Set.of(first));
        Deque<BlockPos> chain = new ArrayDeque<>(List.of(first));
        while (!chain.isEmpty()) {
            BlockPos pos = chain.remove();
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof AutocrafterBlockEntity autocrafter)) {
                continue;
            }
            autocrafter.getPatternContainer().forEach(stack -> RefinedStorageApi.INSTANCE.getPattern(stack, level)
                    .filter(pattern -> pattern.layout().type() == PatternType.EXTERNAL)
                    .ifPresent(pattern -> patterns.add(read(pattern))));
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

    private static SentPattern read(Pattern pattern) {
        List<SentPattern.Slot> items = new ArrayList<>();
        boolean itemsOnly = true;
        for (Ingredient ingredient : pattern.layout().ingredients()) {
            Set<net.neoforged.neoforge.transfer.item.ItemResource> choices = ingredient.inputs().stream()
                    .filter(ItemResource.class::isInstance).map(ItemResource.class::cast)
                    .map(item -> net.neoforged.neoforge.transfer.item.ItemResource.of(item.toItemStack()))
                    .collect(Collectors.toSet());
            if (choices.isEmpty()) {
                itemsOnly = false;
            } else {
                items.add(new SentPattern.Slot(ingredient.amount(), choices));
            }
        }
        return new SentPattern(items, itemsOnly, outputs(pattern));
    }

    private static Map<net.neoforged.neoforge.transfer.item.ItemResource, Long> outputs(Pattern pattern) {
        Map<net.neoforged.neoforge.transfer.item.ItemResource, Long> outputs = new LinkedHashMap<>();
        for (ResourceAmount output : pattern.layout().outputs()) {
            if (!(output.resource() instanceof ItemResource item)) {
                return Map.of();
            }
            outputs.merge(net.neoforged.neoforge.transfer.item.ItemResource.of(item.toItemStack()), output.amount(), Long::sum);
        }
        return outputs;
    }

    private AutocrafterPatterns() {}
}
