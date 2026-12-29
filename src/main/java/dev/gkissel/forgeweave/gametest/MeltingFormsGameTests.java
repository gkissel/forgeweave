package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.MaterialForm;
import dev.gkissel.forgeweave.material.MaterialForms;
import dev.gkissel.forgeweave.recipe.MeltingForms;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * {@link MeltingForms} against the shipped rows and live tags. Bronze stands in for a metal only an
 * unlisted mod supplies: the fixture datapack tags vanilla items as its ingot, plate, gear, rod, nugget
 * and raw ore (src/gametest/resources/README.md), and no row of ours names the last five.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class MeltingFormsGameTests {

    /**
     * Not metal, and older than this rule: the cobblestone cast is worth the other 72 mB, gravel and
     * amethyst melt into something other than what they turn into, and all three rows predate the forms.
     */
    private static boolean otherInputPays(ItemStack result) {
        return result.is(ForgeweaveItems.SEARED_COBBLESTONE.get()) || result.is(Items.COARSE_DIRT) || result.is(Items.TINTED_GLASS);
    }

    @GameTest(template = "empty")
    public static void aTaggedFormMeltsFromItsIngotRowAlone(GameTestHelper helper) {
        Fluid bronze = ForgeweaveFluids.BRONZE.still().get();
        assertMelts(helper, new ItemStack(Items.POISONOUS_POTATO), bronze, 144, false); // plate
        assertMelts(helper, new ItemStack(Items.ARMADILLO_SCUTE), bronze, 576, false); // gear
        assertMelts(helper, new ItemStack(Items.FISHING_ROD), bronze, 72, false); // rod
        // Nothing tags a bronze ore, so this raw bronze was crafted and the ore bonus stays off.
        assertMelts(helper, new ItemStack(Items.GLOW_INK_SAC), bronze, 144, false);
        assertMelts(helper, new ItemStack(Items.SPONGE), bronze, 1296, false);

        ItemStack named = new ItemStack(Items.POISONOUS_POTATO, 16);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("plate"));
        // Nor is a dirty dust of a metal without an ore the end of an ore chain.
        assertMelts(helper, new ItemStack(Items.MUSIC_DISC_WARD), bronze, 144, false);
        assertMelts(helper, named, bronze, 144, false);
        helper.succeed();
    }

    /** A worn item has lost metal, a metal with no ingot row has nowhere to go, and redstone is no metal. */
    @GameTest(template = "empty")
    public static void whatIsNotAWholeFormOfALoadedMetalDoesNotMelt(GameTestHelper helper) {
        ItemStack worn = new ItemStack(Items.FISHING_ROD);
        worn.setDamageValue(1);
        assertMeltsIntoNothing(helper, worn);
        assertMeltsIntoNothing(helper, new ItemStack(Items.BEETROOT_SEEDS)); // c:dusts/lead, with no lead ingot anywhere
        assertMeltsIntoNothing(helper, new ItemStack(Items.STICK));
        MeltingRecipe redstone = find(helper, new ItemStack(Items.REDSTONE)).orElseThrow();
        helper.assertTrue(redstone.fluid() == ForgeweaveFluids.REDCINDER.still().get(),
                "c:dusts/redstone must keep redstone's own row, found " + redstone);
        helper.succeed();
    }

    /**
     * Mekanism 10.8 tags its clumps, crystals and dirty dusts {@code mekanism:clumps/<metal>} and so on. No
     * row names bronze's crystal or cobalt's dirty dust, so their prices come from the ingot rows, and the
     * dirty dust still grows with the core.
     */
    @GameTest(template = "empty")
    public static void aFormOnlyMekanismsOwnTagNamesMelts(GameTestHelper helper) {
        assertMelts(helper, new ItemStack(Items.MUSIC_DISC_CAT), ForgeweaveFluids.BRONZE.still().get(), 144, false); // crystal
        ItemStack dirtyCobalt = new ItemStack(Items.MUSIC_DISC_FAR);
        assertMelts(helper, dirtyCobalt, ForgeweaveFluids.COBALT.still().get(), 144, false, true);
        helper.assertValueEqual(SmelteryControllerBlockEntity.meltAmount(find(helper, dirtyCobalt).orElseThrow(),
                SmelteryCore.DEEP.yieldMultiplier()), 288, "dirty cobalt dust in a Deep Core");
        helper.succeed();
    }

    /** A nugget only a tag names pours, plain and through clay, and the block nobody tags has no row. */
    @GameTest(template = "empty")
    public static void aTaggedNuggetPours(GameTestHelper helper) {
        Registry<CastingRecipe> casting = helper.getLevel().registryAccess().lookupOrThrow(CastingRecipe.REGISTRY);
        for (String row : List.of("nugget_bronze_common", "clay_nugget_bronze_common")) {
            CastingRecipe recipe = casting.getValue(id(row));
            helper.assertTrue(recipe != null && recipe.result().is(Items.DRAGON_EGG) && recipe.amount() == 16,
                    "expected " + row + " to pour the tagged nugget, found " + recipe);
        }
        helper.assertTrue(casting.getValue(id("block_bronze_common")) == null, "no mod tags a bronze block");
        helper.assertTrue(casting.getValue(id("nugget_tin_common")) == null, "no mod supplies tin");
        helper.succeed();
    }

    /**
     * Every form Forgeweave makes melts at its {@link MaterialForm#meltAmount()}, into its own metal and by
     * the same amount in every core. Dirty dust alone grows with the core, from one ingot to two.
     */
    @GameTest(template = "empty")
    public static void everyForgeweaveFormMeltsAtItsOwnPrice(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        Registry<MeltingRecipe> rows = registries.lookupOrThrow(MeltingRecipe.REGISTRY);
        int checked = 0;
        for (MaterialForms.FormedMaterial material : MaterialForms.ALL) {
            MeltingRecipe unit = rows.getValue(id(material.id() + "_ingot"));
            if (unit == null) {
                continue; // Its mod is absent, or it is a gem (brimspar).
            }
            for (MaterialForm form : material.forms()) {
                ItemStack stack = new ItemStack(ForgeweaveItems.materialForm(material.id(), form).get());
                boolean dirty = form == MaterialForm.DIRTY_DUST;
                assertMelts(helper, stack, unit.fluid(), form.meltAmount(), false, dirty);
                int[] dirtyDust = {144, 192, 240, 288};
                for (SmelteryCore core : SmelteryCore.values()) {
                    helper.assertValueEqual(SmelteryControllerBlockEntity.meltAmount(find(helper, stack).orElseThrow(), core.yieldMultiplier()),
                            dirty ? dirtyDust[core.ordinal()] : form.meltAmount(), stack + " in a " + core.id());
                }
                checked++;
            }
        }
        helper.assertTrue(checked > 200, "expected the whole roster of forms, checked " + checked);
        assertMelts(helper, new ItemStack(ForgeweaveItems.materialForm("brimspar", MaterialForm.SMALL_DUST).get()),
                ForgeweaveFluids.BRIMSPAR.still().get(), 48, false);
        helper.succeed();
    }

    /**
     * Issue #1709: every ore of ours that drops a raw item packs nine of them into one block and back,
     * the block drops itself, and both melt into the same metal in every core, ore bonus included.
     */
    @GameTest(template = "empty")
    public static void nineRawItemsAndTheirBlockAreWorthTheSame(GameTestHelper helper) {
        Map<Item, BlockItem> blocks = new LinkedHashMap<>();
        blocks.put(ForgeweaveItems.RAW_COBALT.get(), ForgeweaveItems.RAW_COBALT_BLOCK.get());
        blocks.put(ForgeweaveItems.RAW_ARDITE.get(), ForgeweaveItems.RAW_ARDITE_BLOCK.get());
        for (TrackBOre ore : TrackBOre.ALL) {
            if (!ore.dropsCrystal()) {
                blocks.put(ForgeweaveItems.trackBRawItem(ore.id()).get(), ForgeweaveItems.trackBRawBlockItem(ore.id()).get());
            }
        }
        blocks.forEach((raw, block) -> {
            helper.assertTrue(ItemStack.matches(craft(helper, 3, Collections.nCopies(9, new ItemStack(raw))), new ItemStack(block)),
                    "nine " + raw + " must craft one " + block);
            helper.assertTrue(ItemStack.matches(craft(helper, 1, List.of(new ItemStack(block))), new ItemStack(raw, 9)),
                    "one " + block + " must craft nine " + raw);

            BlockState state = block.getBlock().defaultBlockState();
            List<ItemStack> drops = Block.getDrops(state, helper.getLevel(), helper.absolutePos(BlockPos.ZERO), null, null, ItemStack.EMPTY);
            helper.assertTrue(drops.size() == 1 && ItemStack.matches(drops.getFirst(), new ItemStack(block)),
                    block + " must drop itself, dropped " + drops);

            MeltingRecipe one = find(helper, new ItemStack(raw)).orElseThrow();
            assertMelts(helper, new ItemStack(block), one.fluid(), 9 * MeltingRecipe.VALUE_INGOT, true);
            MeltingRecipe nine = find(helper, new ItemStack(block)).orElseThrow();
            for (SmelteryCore core : SmelteryCore.values()) {
                helper.assertValueEqual(SmelteryControllerBlockEntity.meltAmount(nine, core.yieldMultiplier()),
                        9 * SmelteryControllerBlockEntity.meltAmount(one, core.yieldMultiplier()), block + " in a " + core.id());
            }
        });
        helper.succeed();
    }

    private static ItemStack craft(GameTestHelper helper, int size, List<ItemStack> grid) {
        CraftingInput input = CraftingInput.of(size, size, grid);
        return helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    /**
     * Cast, then melt: no pour gives back more of a metal than it took. Walks every casting row that
     * loaded, all the tool parts included.
     */
    @GameTest(template = "empty")
    public static void noCastMeltsBackIntoMoreThanWasPoured(GameTestHelper helper) {
        int checked = 0;
        List<String> gains = new ArrayList<>();
        for (var entry : helper.getLevel().registryAccess().lookupOrThrow(CastingRecipe.REGISTRY).entrySet()) {
            CastingRecipe cast = entry.getValue();
            Optional<MeltingRecipe> melt = find(helper, cast.result());
            if (cast.fluid().isEmpty() || melt.isEmpty() || melt.get().fluid() != cast.fluid().get()
                    || otherInputPays(cast.result())) {
                continue;
            }
            checked++;
            if (melt.get().ore() || melt.get().processedOre() || melt.get().amount() * cast.result().getCount() > cast.amount()) {
                gains.add(entry.getKey().identifier() + ": " + cast.amount() + " mB in, " + melt.get().amount() + " out");
            }
        }
        helper.assertTrue(gains.isEmpty(), "casting then melting gains metal: " + gains);
        helper.assertTrue(checked > 1000, "expected to walk the casting rows, checked " + checked);
        helper.succeed();
    }

    /**
     * Craft, then melt: for every crafting recipe whose result melts, the ingredients hold at least as
     * much of that metal. A tag ingredient counts as its least valuable item, which is what caught three
     * of another mod's small dusts making a whole dust.
     */
    @GameTest(template = "empty")
    public static void noCraftMeltsBackIntoMoreThanItsIngredients(GameTestHelper helper) {
        int checked = 0;
        List<String> gains = new ArrayList<>();
        for (RecipeHolder<CraftingRecipe> holder : helper.getLevel().recipeAccess().recipeMap().byType(RecipeType.CRAFTING)) {
            ItemStack result = holder.value().display().stream().findFirst().map(display -> display.result()
                    .resolveForFirstStack(SlotDisplayContext.fromLevel(helper.getLevel()))).orElse(ItemStack.EMPTY);
            Optional<MeltingRecipe> melt = find(helper, result);
            if (melt.isEmpty() || otherInputPays(result)) {
                continue;
            }
            int in = 0;
            for (Ingredient ingredient : holder.value().placementInfo().ingredients()) {
                in += ingredient.items().mapToInt(item -> find(helper, new ItemStack(item))
                        .filter(found -> found.fluid() == melt.get().fluid()).map(MeltingRecipe::amount).orElse(0)).min().orElse(0);
            }
            if (in == 0) {
                continue; // Made from something else: seared bricks, glass, armor with no metal row.
            }
            checked++;
            if (melt.get().processedOre() || melt.get().amount() * result.getCount() > in) {
                gains.add(holder.id() + ": " + in + " mB in, " + melt.get().amount() * result.getCount() + " out");
            }
        }
        helper.assertTrue(gains.isEmpty(), "crafting then melting gains metal: " + gains);
        helper.assertTrue(checked > 200, "expected to walk the metal crafting recipes, checked " + checked);
        helper.succeed();
    }

    /** A viewer lists each form once, with the price {@code find} gives it, and never beside a row for the same item. */
    @GameTest(template = "empty")
    public static void viewersListEveryDerivedFormOnce(GameTestHelper helper) {
        Map<Identifier, MeltingRecipe> rows = new LinkedHashMap<>();
        helper.getLevel().registryAccess().lookupOrThrow(MeltingRecipe.REGISTRY).entrySet()
                .forEach(entry -> rows.put(entry.getKey().identifier(), entry.getValue()));
        Set<Item> seen = new HashSet<>();
        for (MeltingRecipe display : MeltingForms.displays(rows)) {
            helper.assertTrue(display.input().items().findAny().isPresent(), "an empty row for " + display.fluid());
            for (ItemStack stack : display.input().items().map(ItemStack::new).toList()) {
                helper.assertTrue(seen.add(stack.getItem()), stack + " is listed twice");
                helper.assertTrue(MeltingRecipe.resolve(rows, stack).isEmpty(), stack + " already has a row");
                assertMelts(helper, stack, display.fluid(), display.amount(), display.ore(), display.processedOre());
            }
        }
        helper.assertTrue(seen.contains(Items.POISONOUS_POTATO), "expected the bronze plate to be listed");
        helper.assertTrue(seen.contains(ForgeweaveItems.materialForm("steel", MaterialForm.GEAR).get()), "expected the steel gear");
        helper.assertTrue(!seen.contains(Items.BEETROOT_SEEDS), "lead has no ingot, so its dust must stay out");
        helper.succeed();
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static Optional<MeltingRecipe> find(GameTestHelper helper, ItemStack stack) {
        return MeltingRecipe.find(helper.getLevel().registryAccess(), stack);
    }

    private static void assertMelts(GameTestHelper helper, ItemStack stack, Fluid fluid, int amount, boolean ore) {
        assertMelts(helper, stack, fluid, amount, ore, false);
    }

    private static void assertMelts(GameTestHelper helper, ItemStack stack, Fluid fluid, int amount, boolean ore, boolean processedOre) {
        MeltingRecipe recipe = find(helper, stack).orElseThrow(() -> new AssertionError(stack + " does not melt"));
        helper.assertTrue(recipe.fluid() == fluid && recipe.amount() == amount && recipe.ore() == ore && recipe.processedOre() == processedOre,
                "expected " + stack + " to melt into " + amount + " mB, found " + recipe);
    }

    private static void assertMeltsIntoNothing(GameTestHelper helper, ItemStack stack) {
        find(helper, stack).ifPresent(recipe -> {
            throw new AssertionError(stack + " melts into " + recipe);
        });
    }
}
