package dev.gkissel.forgeweave.item;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.client.StationText;
import dev.gkissel.forgeweave.menu.PartBuilderRecipes;

/**
 * A casting cast, whose hover text also quotes how many ingots of metal one pour uses. The number
 * comes from the casting recipes the cast feeds, so a datapack that changes a recipe changes the
 * tooltip with it.
 */
public class CastItem extends DescribedItem {

    public CastItem(Properties properties) {
        this(properties, "tooltip.forgeweave.cast");
    }

    protected CastItem(Properties properties, String tooltipKey) {
        super(properties, tooltipKey);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        // Null when a tooltip is built with no level loaded (TooltipContext.EMPTY).
        HolderLookup.Provider registries = context.registries();
        if (registries == null) {
            return;
        }
        registries.lookup(CastingRecipe.REGISTRY).ifPresent(recipes -> {
            Iterable<CastingRecipe> all = recipes.listElements().map(Holder::value)::iterator;
            mostUsedAmount(all, stack).ifPresent(amount -> tooltip.accept(
                    Component.translatable("tooltip.forgeweave.cast_cost",
                            StationText.formatNumber(amount / (float) PartBuilderRecipes.INGOT_VALUE))
                            .withStyle(ChatFormatting.GRAY)));
        });
    }

    /**
     * The amount more than half the recipes through {@code cast} pour. Most rather than only, because
     * the ingot cast also makes a seared brick from half an ingot of seared stone, and that should not
     * hide the 1 every metal uses. Empty without such a majority: the gem cast pours 666 for an emerald,
     * 100 for quartz and 72 for coal, and no one of those is an honest single answer.
     */
    static OptionalInt mostUsedAmount(Iterable<CastingRecipe> recipes, ItemStack cast) {
        Map<Integer, Integer> uses = new HashMap<>();
        for (CastingRecipe recipe : recipes) {
            if (recipe.cast().filter(ingredient -> ingredient.test(cast)).isPresent()) {
                uses.merge(recipe.amount(), 1, Integer::sum);
            }
        }
        int total = uses.values().stream().mapToInt(Integer::intValue).sum();
        return uses.keySet().stream().filter(amount -> uses.get(amount) * 2 > total).mapToInt(Integer::intValue).findFirst();
    }
}
