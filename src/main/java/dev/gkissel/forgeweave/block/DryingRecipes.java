package dev.gkissel.forgeweave.block;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Drying Rack recipes, ported from Tinkers' Construct 2 (1.12.2) {@code TinkerGadgets#registerDrying}
 * (branch 1.12 @ c01173c, MIT). The table is built in code, like the upstream registration calls;
 * times are upstream's own tick counts (20 ticks = 1 second).
 */
public final class DryingRecipes {
    /** One drying row: what comes out, and how many ticks the rack takes. */
    public record Recipe(ItemStack output, int time) {}

    private static final Map<Item, Recipe> RECIPES = new HashMap<>();

    static {
        final int jerkyTime = 20 * 60 * 5; // 5 minutes
        add(Items.ROTTEN_FLESH, ForgeweaveItems.JERKY_MONSTER.get(), jerkyTime);
        add(Items.BEEF, ForgeweaveItems.JERKY_BEEF.get(), jerkyTime);
        add(Items.CHICKEN, ForgeweaveItems.JERKY_CHICKEN.get(), jerkyTime);
        add(Items.PORKCHOP, ForgeweaveItems.JERKY_PORK.get(), jerkyTime);
        add(Items.MUTTON, ForgeweaveItems.JERKY_MUTTON.get(), jerkyTime);
        add(Items.RABBIT, ForgeweaveItems.JERKY_RABBIT.get(), jerkyTime);
        add(Items.COD, ForgeweaveItems.JERKY_FISH.get(), jerkyTime);
        add(Items.SALMON, ForgeweaveItems.JERKY_SALMON.get(), jerkyTime);
        add(Items.TROPICAL_FISH, ForgeweaveItems.JERKY_CLOWNFISH.get(), jerkyTime);
        add(Items.PUFFERFISH, ForgeweaveItems.JERKY_PUFFERFISH.get(), jerkyTime);

        // Slime balls dry into the five slime drops (upstream: SLIME_BALL, matSlimeBallBlue,
        // matSlimeBallPurple, matSlimeBallBlood, matSlimeBallMagma).
        add(Items.SLIME_BALL, ForgeweaveItems.slimeDrop(SlimeColour.GREEN).get(), jerkyTime);
        add(ForgeweaveItems.slimeBallItem(SlimeColour.BLUE).get(), ForgeweaveItems.slimeDrop(SlimeColour.BLUE).get(), jerkyTime);
        add(ForgeweaveItems.slimeBallItem(SlimeColour.PURPLE).get(), ForgeweaveItems.slimeDrop(SlimeColour.PURPLE).get(), jerkyTime);
        add(ForgeweaveItems.slimeBallItem(SlimeColour.BLOOD).get(), ForgeweaveItems.slimeDrop(SlimeColour.BLOOD).get(), jerkyTime);
        add(ForgeweaveItems.slimeBallItem(SlimeColour.MAGMA).get(), ForgeweaveItems.slimeDrop(SlimeColour.MAGMA).get(), jerkyTime);

        // Cooked meat dries into leather (upstream's leatherDryingRecipe option, default on).
        final int leatherTime = (int) (20 * 60 * 8.5);
        add(Items.COOKED_BEEF, Items.LEATHER, leatherTime);
        add(Items.COOKED_CHICKEN, Items.LEATHER, leatherTime);
        add(Items.COOKED_COD, Items.LEATHER, leatherTime);
        add(Items.COOKED_MUTTON, Items.LEATHER, leatherTime);
        add(Items.COOKED_PORKCHOP, Items.LEATHER, leatherTime);
        add(Items.COOKED_RABBIT, Items.LEATHER, leatherTime);

        // Mom's Spaghetti: wet noodles hung up to dry (15 minutes, upstream registerDryingRecipe).
        add(ForgeweaveItems.SPAGHETTI_SOGGY.get(), ForgeweaveItems.SPAGHETTI_COLD.get(), 15 * 60 * 20);
    }

    private DryingRecipes() {}

    private static void add(Item input, Item output, int time) {
        RECIPES.put(input, new Recipe(new ItemStack(output), time));
    }

    /** The drying row for an input stack, or null when it does not dry. */
    public static Recipe find(ItemStack input) {
        if (input == null || input.isEmpty()) {
            return null;
        }
        return RECIPES.get(input.getItem());
    }
}
