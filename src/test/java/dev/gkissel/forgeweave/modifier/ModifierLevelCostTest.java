package dev.gkissel.forgeweave.modifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * The amounts a recipe viewer and the guide book show, for the shapes a recipe can have. {@code
 * gametest.ModifierLevelCostGameTests} pays every loaded recipe's amounts in at the real station.
 */
class ModifierLevelCostTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aBlockAndItsItemEachShowWhatTheyTake() {
        ModifierLevelCost page = only(recipe("haste", 1, 250, reagent(Items.REDSTONE, 1), reagent(Items.REDSTONE_BLOCK, 9)));

        assertEquals("50 redstone", text(page.way(0)));
        assertEquals("5 redstone_block, 5 redstone", text(page.way(1)), "5 blocks are 45, and 6 would start the next level");
        assertEquals(5, page.levelCap());
        assertEquals(List.of("per_level"), keys(page.levelLines()));
    }

    /** Luck's recipe says 60, 120 and 180, but a tool gains a level of Luck every 60 units. */
    @Test
    void luckShowsTheLevelsTheToolShows() {
        ModifierLevelCost page = only(new ModifierRecipe(id("luck"),
                List.of(reagent(Items.LAPIS_LAZULI, 1), reagent(Items.LAPIS_BLOCK, 9)), 1, 360, List.of(60, 120, 180)));

        assertEquals("60 lapis_lazuli", text(page.way(0)));
        assertEquals("6 lapis_block, 6 lapis_lazuli", text(page.way(1)));
        assertEquals(6, page.levelCap());
    }

    @Test
    void costCountsTheItemsOfOneLevel() {
        ModifierLevelCost page = only(recipe("mypack:drill", 16, 3, reagent(Items.POINTED_DRIPSTONE, 1)));

        assertEquals("16 pointed_dripstone", text(page.way(0)));
        assertEquals(List.of("per_level"), keys(page.levelLines()));
    }

    @Test
    void anAndRecipeShowsTheAmountOfEveryReagent() {
        ModifierLevelCost page = only(new ModifierRecipe(id("mypack:homing"),
                List.of(reagent(Items.HEART_OF_THE_SEA, 1), reagent(Items.PRISMARINE_CRYSTALS, 8)), 1, 1, List.of(), true));

        assertEquals("1 heart_of_the_sea, 8 prismarine_crystals", text(page.way(0)));
        assertFalse(page.together());
        assertTrue(page.levelLines().isEmpty(), "one level, nothing to tell apart");
    }

    @Test
    void levelsWithTheirOwnCostGetTheirOwnPage() {
        List<ModifierLevelCost> pages = pages(new ModifierRecipe(id("mypack:slow_start"),
                List.of(reagent(Items.LAPIS_LAZULI, 1)), 1, 280, List.of(60, 60, 160)));

        assertEquals(2, pages.size());
        assertEquals("60 lapis_lazuli", text(pages.get(0).way(0)));
        assertEquals(List.of("per_level", "levels"), keys(pages.get(0).levelLines()));
        assertEquals("64 lapis_lazuli, 64 lapis_lazuli, 32 lapis_lazuli", text(pages.get(1).way(0)));
        assertEquals(List.of("one_level"), keys(pages.get(1).levelLines()));
        assertEquals(3, pages.get(1).firstLevel());
    }

    /** Surgebound's shape: a recipe per level, each of which only buys its own. */
    @Test
    void aLadderOfRecipesNamesTheLevelEachOneBuys() {
        List<ModifierRecipe> ladder = List.of(recipe("surgebound", 1, 1, reagent(Items.COAL, 1)),
                recipe("surgebound", 4, 2, reagent(Items.DIAMOND, 1)));

        ModifierLevelCost second = ModifierLevelCost.of(ladder, ladder.get(1)).getFirst();

        assertEquals(1, ModifierLevelCost.of(ladder, ladder.get(1)).size());
        assertEquals("4 diamond", text(second.way(0)));
        assertEquals(2, second.firstLevel());
        assertEquals(2, second.levelCap());
    }

    /** Ender pearls stack to 16, so 40 of them take three slots. */
    @Test
    void moreThanAStackGoesIntoMoreSlots() {
        ModifierLevelCost page = only(recipe("mypack:blink", 40, 1, reagent(Items.ENDER_PEARL, 1), reagent(Items.CHORUS_FRUIT, 1)));

        assertEquals("16 ender_pearl, 16 ender_pearl, 8 ender_pearl", text(page.way(0)));
        assertEquals("40 chorus_fruit", text(page.way(1)));
        assertTrue(ModifierLevelCost.fits(page.way(0)));
    }

    @Test
    void whatTheStationCannotHoldIsOneShortNumber() {
        ModifierLevelCost page = only(recipe("mypack:hoard", 1250, 1, reagent(Items.COBBLESTONE, 1)));

        ItemStack stack = page.way(0).getFirst();
        assertEquals("1250 cobblestone", text(page.way(0)));
        assertFalse(ModifierLevelCost.fits(page.way(0)));
        assertTrue(ModifierLevelCost.isShortened(stack));
        assertEquals("1.2k", ModifierLevelCost.shortCount(stack.getCount()));
        assertEquals("1k", ModifierLevelCost.shortCount(1000));
        assertEquals("12k", ModifierLevelCost.shortCount(12_500));
        assertEquals("2.5M", ModifierLevelCost.shortCount(2_500_000));
        assertEquals(List.of("exact_count"), keys(ModifierLevelCost.exactLine(stack)));
    }

    /** Nothing smaller makes up the last 2 of 10 units, so it takes a third block. */
    @Test
    void aLevelThatWholeItemsMissTakesOneMore() {
        assertEquals("3 quartz_block", text(only(new ModifierRecipe(id("mypack:edge"),
                List.of(reagent(Items.QUARTZ_BLOCK, 4)), 1, 10, List.of(10))).way(0)));
    }

    private static ModifierLevelCost only(ModifierRecipe recipe) {
        List<ModifierLevelCost> pages = pages(recipe);
        assertEquals(1, pages.size(), "every level costs the same, so one page");
        return pages.getFirst();
    }

    private static List<ModifierLevelCost> pages(ModifierRecipe recipe) {
        return ModifierLevelCost.of(List.of(recipe), recipe);
    }

    private static ModifierRecipe recipe(String modifier, int cost, int maxLevel, ModifierRecipe.Reagent... reagents) {
        return new ModifierRecipe(id(modifier), List.of(reagents), cost, maxLevel, List.of());
    }

    private static ModifierRecipe.Reagent reagent(Item item, int units) {
        return new ModifierRecipe.Reagent(Ingredient.of(item), units);
    }

    private static ResourceLocation id(String id) {
        return id.contains(":") ? ResourceLocation.parse(id) : ResourceLocation.fromNamespaceAndPath("forgeweave", id);
    }

    private static String text(List<ItemStack> stacks) {
        return String.join(", ", stacks.stream().filter(stack -> !stack.isEmpty())
                .map(stack -> stack.getCount() + " " + stack.getItemHolder().unwrapKey().orElseThrow().location().getPath()).toList());
    }

    private static List<String> keys(List<Component> lines) {
        return lines.stream().map(line -> ((TranslatableContents) line.getContents()).getKey())
                .map(key -> key.substring(key.lastIndexOf('.') + 1)).toList();
    }
}
