package dev.gkissel.forgeweave.gametest;

import java.util.Arrays;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * Elementarium rewrites every recipe as it loads: a result that is one of its metals becomes its own item,
 * and an item ingredient becomes the item's tag. Our cobalt recipes must not make metal that way. The usual
 * GameTest server has no Elementarium, so there this only checks that our own wire is worth its three nuggets.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ElementariumCobaltGameTests {
    private static final TagKey<Item> SMALL_DUSTS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "small_dusts/cobalt"));

    @GameTest(template = "empty")
    public static void cobaltRecipesMakeNoMetal(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        boolean elementarium = ModList.get().isLoaded("elementarium");
        boolean wire = false;
        for (RecipeHolder<CraftingRecipe> holder : helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!holder.id().getNamespace().equals(Forgeweave.MODID)) {
                continue;
            }
            ItemStack result = holder.value().getResultItem(registries);
            if (holder.id().getPath().equals("cobalt_wire")) {
                wire = true;
                helper.assertTrue(result.getItemHolder().getRegisteredName().equals(elementarium ? "elementarium:cobalt_wire" : "forgeweave:cobalt_wire"),
                        "the wire recipe gives " + result);
                int melted = MeltingRecipe.find(registries, result).map(MeltingRecipe::amount).orElse(0);
                helper.assertTrue(melted == 48, "three nuggets, 48 mB, make " + result + ", which melts into " + melted);
            }
            if (elementarium) {
                for (Ingredient ingredient : holder.value().getIngredients()) {
                    helper.assertTrue(Arrays.stream(ingredient.getItems()).noneMatch(stack -> stack.is(SMALL_DUSTS)),
                            holder.id() + " takes Elementarium's small dusts, four to a dust, as thirds of one");
                }
            }
        }
        helper.assertTrue(wire, "the cobalt wire recipe is gone");
        helper.succeed();
    }

    private ElementariumCobaltGameTests() {}
}
