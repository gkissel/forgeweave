package dev.gkissel.forgeweave.recipe;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.HolderLookup;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.MomsSpaghettiItem;
import dev.gkissel.forgeweave.item.MomsSpaghettiItem.Toppings;

/**
 * Upstream's three tool-station operations on Mom's Spaghetti, done in a crafting grid because
 * Forgeweave's modifiers only apply to tools. One spaghetti plus:
 *
 * <ul>
 *   <li>beetroot soup, and nothing else: adds sauce ({@code ModSpaghettiSauce}, one soup);
 *   <li>three or more cooked meats of at least three different kinds, once sauced: adds meat
 *       ({@code ModSpaghettiMeat}'s "all the meat" rule, meats from {@link #MEATS});
 *   <li>wheat only: restores one use per wheat ({@code ItemMomsSpaghetti#repair}). Refuses more wheat
 *       than there are uses missing, so no wheat is wasted.
 * </ul>
 */
public class MomsSpaghettiRecipe extends CustomRecipe {

    /** Upstream's {@code listAllmeatcooked} ({@code TinkerOredict.COOKED_MEAT}). */
    public static final TagKey<Item> MEATS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "spaghetti_meats"));
    private static final int MEAT_KINDS = 3;

    public MomsSpaghettiRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !result(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return result(input);
    }

    /** The topped or refilled spaghetti {@code input} makes, or empty when it makes nothing. */
    static ItemStack result(CraftingInput input) {
        ItemStack spaghetti = ItemStack.EMPTY;
        int soup = 0;
        int wheat = 0;
        int meats = 0;
        Set<Item> meatKinds = new HashSet<>();
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.is(ForgeweaveItems.MOMS_SPAGHETTI.get())) {
                if (!spaghetti.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                spaghetti = stack;
            } else if (stack.is(Items.BEETROOT_SOUP)) {
                soup++;
            } else if (stack.is(Items.WHEAT)) {
                wheat++;
            } else if (stack.is(MEATS)) {
                meats++;
                meatKinds.add(stack.getItem());
            } else {
                return ItemStack.EMPTY;
            }
        }
        if (spaghetti.isEmpty()) {
            return ItemStack.EMPTY;
        }
        Toppings toppings = MomsSpaghettiItem.toppings(spaghetti);
        if (soup == 1 && wheat == 0 && meats == 0 && !toppings.sauce()) {
            return MomsSpaghettiItem.withToppings(spaghetti.copy(), new Toppings(true, toppings.meat()));
        }
        if (meats > 0 && soup == 0 && wheat == 0 && toppings.sauce() && !toppings.meat()
                && meatKinds.size() >= MEAT_KINDS) {
            return MomsSpaghettiItem.withToppings(spaghetti.copy(), new Toppings(true, true));
        }
        if (wheat > 0 && soup == 0 && meats == 0 && wheat <= spaghetti.getDamageValue()) {
            ItemStack refilled = spaghetti.copy();
            refilled.setDamageValue(spaghetti.getDamageValue() - wheat);
            return refilled;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ForgeweaveRecipeSerializers.MOMS_SPAGHETTI.get();
    }
}
