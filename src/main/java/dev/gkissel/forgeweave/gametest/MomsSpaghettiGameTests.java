package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.DryingRackBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.MomsSpaghettiItem;

/**
 * Upstream 1.12's Mom's Spaghetti chain, end to end: hard wheat sticks from chest loot soak on a
 * casting table, dry on a Drying Rack, cook in a furnace, then take sauce, meat and wheat in a
 * crafting grid (upstream's tool-station modifiers and repair).
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class MomsSpaghettiGameTests {

    private static final int FIFTEEN_MINUTES = 15 * 60 * 20;
    private static final net.minecraft.resources.ResourceKey<LootTable> HARD_SPAGHETTI_TABLE =
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "chests/hard_spaghetti"));

    @GameTest(template = "empty")
    public static void hardSticksSoakDryAndCookIntoMomsSpaghetti(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();

        CastingRecipe soak = CastingRecipe.find(level.registryAccess().registryOrThrow(CastingRecipe.REGISTRY),
                CastingRecipe.Station.TABLE, new ItemStack(ForgeweaveItems.HARD_SPAGHETTI.get()), Fluids.WATER);
        helper.assertTrue(soak != null, "hard sticks soak in water on a casting table");
        helper.assertTrue(soak.result().is(ForgeweaveItems.SOGGY_SPAGHETTI.get()), "into soggy noodles");
        helper.assertValueEqual(soak.amount(), 3000, "in upstream's 3 buckets");
        helper.assertValueEqual(soak.time(), Optional.of(FIFTEEN_MINUTES), "for upstream's 15 minutes");
        helper.assertTrue(soak.consumesCast(), "the sticks are used up");

        BlockPos rackPos = new BlockPos(1, 2, 1);
        helper.setBlock(rackPos, ForgeweaveBlocks.DRYING_RACK.get());
        DryingRackBlockEntity rack = helper.getBlockEntity(rackPos);
        rack.itemHandler().insertItem(DryingRackBlockEntity.SLOT_INPUT, soak.result().copy(), false);
        helper.assertValueEqual(rack.maxTime(), FIFTEEN_MINUTES, "soggy noodles dry for 15 minutes");
        for (int i = 0; i < FIFTEEN_MINUTES; i++) {
            rack.serverTick();
        }
        helper.assertTrue(rack.output().is(ForgeweaveItems.COLD_SPAGHETTI.get()), "into cold dried noodles");

        ItemStack cooked = level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(rack.output()), level)
                .map(holder -> holder.value().getResultItem(level.registryAccess()))
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(cooked.is(ForgeweaveItems.MOMS_SPAGHETTI.get()), "a furnace cooks them into Mom's Spaghetti");
        helper.assertValueEqual(MomsSpaghettiItem.uses(cooked), MomsSpaghettiItem.MAX_USES, "with 100 noms");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sauceThenThreeMeatsRaiseTheFoodValues(GameTestHelper helper) {
        ItemStack plain = new ItemStack(ForgeweaveItems.MOMS_SPAGHETTI.get());
        assertFood(helper, plain, 2, 0.2f);

        helper.assertTrue(craft(helper, plain, Items.COOKED_BEEF, Items.COOKED_CHICKEN, Items.COOKED_PORKCHOP).isEmpty(),
                "meat needs the sauce first, as upstream");
        ItemStack sauced = craft(helper, plain, Items.BEETROOT_SOUP);
        helper.assertTrue(MomsSpaghettiItem.toppings(sauced).sauce(), "beetroot soup adds sauce");
        assertFood(helper, sauced, 2, 0.4f);
        helper.assertTrue(craft(helper, sauced, Items.BEETROOT_SOUP).isEmpty(), "sauce goes on once");

        helper.assertTrue(craft(helper, sauced, Items.COOKED_BEEF, Items.COOKED_BEEF, Items.COOKED_CHICKEN).isEmpty(),
                "two kinds of meat are not enough");
        ItemStack done = craft(helper, sauced, Items.COOKED_BEEF, Items.COOKED_MUTTON, Items.COOKED_RABBIT);
        helper.assertTrue(MomsSpaghettiItem.toppings(done).meat(), "three different cooked meats add meat");
        assertFood(helper, done, 3, 0.4f);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void eatingSpendsANomAndWheatPutsItBack(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getFoodData().setFoodLevel(10);
        ItemStack spaghetti = new ItemStack(ForgeweaveItems.MOMS_SPAGHETTI.get());

        ItemStack after = spaghetti.getItem().finishUsingItem(spaghetti, helper.getLevel(), player);
        helper.assertTrue(after == spaghetti && !after.isEmpty(), "eating never uses the bowl up");
        helper.assertValueEqual(MomsSpaghettiItem.uses(after), MomsSpaghettiItem.MAX_USES - 1, "one nom spent");
        helper.assertValueEqual(player.getFoodData().getFoodLevel(), 12, "for upstream's 2 nourishment");

        helper.assertTrue(craft(helper, after, Items.WHEAT, Items.WHEAT).isEmpty(),
                "more wheat than missing noms is refused");
        ItemStack refilled = craft(helper, after, Items.WHEAT);
        helper.assertValueEqual(MomsSpaghettiItem.uses(refilled), MomsSpaghettiItem.MAX_USES, "one wheat, one nom");

        ItemStack empty = new ItemStack(ForgeweaveItems.MOMS_SPAGHETTI.get());
        empty.setDamageValue(MomsSpaghettiItem.MAX_USES);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, empty);
        helper.assertTrue(!empty.getItem().use(helper.getLevel(), player, net.minecraft.world.InteractionHand.MAIN_HAND)
                .getResult().consumesAction(), "with no noms left it cannot be eaten");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theChestPoolOnlyEverHoldsHardSticks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LootTable table = level.getServer().reloadableRegistries().getLootTable(HARD_SPAGHETTI_TABLE);
        helper.assertTrue(table != LootTable.EMPTY, "the hard spaghetti chest table loads");
        int found = 0;
        for (int roll = 0; roll < 2000; roll++) {
            for (ItemStack stack : table.getRandomItems(new LootParams.Builder(level).create(LootContextParamSets.EMPTY))) {
                helper.assertTrue(stack.is(ForgeweaveItems.HARD_SPAGHETTI.get()), "only hard sticks, got " + stack);
                found++;
            }
        }
        // 5% of 2000 rolls is 100; anywhere near that proves the chance, not a 0% or 100% table.
        helper.assertTrue(found > 50 && found < 200, "about 5% of rolls drop sticks, got " + found + " of 2000");
        helper.succeed();
    }

    private static ItemStack craft(GameTestHelper helper, ItemStack spaghetti, ItemLike... others) {
        List<ItemStack> items = new ArrayList<>();
        items.add(spaghetti.copy());
        for (ItemLike other : others) {
            items.add(new ItemStack(other));
        }
        while (items.size() < 9) {
            items.add(ItemStack.EMPTY);
        }
        CraftingInput grid = CraftingInput.of(3, 3, items);
        ServerLevel level = helper.getLevel();
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .map(holder -> holder.value().assemble(grid, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    private static void assertFood(GameTestHelper helper, ItemStack stack, int nutrition, float modifier) {
        FoodProperties food = stack.get(DataComponents.FOOD);
        helper.assertTrue(food != null, "Mom's Spaghetti is food");
        helper.assertValueEqual(food.nutrition(), nutrition, "nourishment");
        helper.assertTrue(Math.abs(food.saturation() - nutrition * modifier * 2f) < 1e-4f,
                "saturation for modifier " + modifier + ", got " + food.saturation());
    }
}
