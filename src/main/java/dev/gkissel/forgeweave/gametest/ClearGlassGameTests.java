package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.network.connection.ConnectionType;
import io.netty.buffer.Unpooled;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SelectableRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeaconBeamOwner;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ConnectedGlassBlock;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * Covers issue #275: clear glass and its 16 clear stained glass colors, upstream 1.12's {@code
 * BlockClearGlass}/{@code BlockClearStainedGlass} (NOTICE.md). {@link #clearGlassAndEveryStainedColorArePlaceableBlocks}
 * is the direct registration regression -- it fails on the pre-fix code, where {@code
 * ForgeweaveBlocks} has no {@code CLEAR_GLASS}/{@code CLEAR_STAINED_GLASS_*} fields to place at all.
 * The other two pin the two upstream recipe paths (furnace smelt, shaped stained-glass craft) down
 * through the real {@code RecipeManager}, the same shape {@code GroutGameTests} uses for grout.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ClearGlassGameTests {

    @GameTest(template = "empty")
    public static void clearGlassAndEveryStainedColorArePlaceableBlocks(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 1, 1), ForgeweaveBlocks.CLEAR_GLASS.get());
        helper.assertBlockPresent(ForgeweaveBlocks.CLEAR_GLASS.get(), new BlockPos(1, 1, 1));

        List<ForgeweaveBlocks.StainedGlassColor> colors = ForgeweaveBlocks.clearStainedGlassColors();
        helper.assertTrue(colors.size() == 16, "expected 16 clear stained glass colors, found " + colors.size());

        for (int i = 0; i < colors.size(); i++) {
            BlockPos pos = new BlockPos(2 + i, 1, 1);
            helper.setBlock(pos, colors.get(i).block().get());
            helper.assertBlockPresent(colors.get(i).block().get(), pos);
        }

        helper.succeed();
    }

    /**
     * Issue #951: a pane's six {@code connected_*} flags follow its same-block neighbours, which is
     * what picks the connected-texture frame for each face. Upstream answers this in
     * {@code getActualState}; on 1.21 it is {@code updateShape}, reached here through the ordinary
     * block-placement update the helper's {@code setBlock} performs.
     */
    @GameTest(template = "empty")
    public static void connectedFlagsFollowSameBlockNeighbours(GameTestHelper helper) {
        BlockPos west = new BlockPos(1, 1, 1);
        BlockPos middle = new BlockPos(2, 1, 1);
        BlockPos east = new BlockPos(3, 1, 1);

        helper.setBlock(west, ForgeweaveBlocks.CLEAR_GLASS.get());
        helper.setBlock(middle, ForgeweaveBlocks.CLEAR_GLASS.get());
        helper.setBlock(east, ForgeweaveBlocks.CLEAR_STAINED_GLASS_RED.get());

        helper.assertTrue(helper.getBlockState(west).getValue(ConnectedGlassBlock.CONNECTED_EAST),
                "clear glass next to clear glass must connect east");
        helper.assertFalse(helper.getBlockState(middle).getValue(ConnectedGlassBlock.CONNECTED_EAST),
                "clear glass must not connect to a stained pane; upstream's canConnect is same-block only");
        helper.assertFalse(helper.getBlockState(west).getValue(ConnectedGlassBlock.CONNECTED_UP),
                "a side with nothing on it must stay unconnected");

        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void clearGlassSmeltsFromAGlassBlock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack glass = new ItemStack(Blocks.GLASS);

        ItemStack smelted = level.recipeAccess()
                .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(glass), level)
                .map(match -> match.value().assemble(new SingleRecipeInput(glass)))
                .orElse(ItemStack.EMPTY);

        helper.assertTrue(smelted.is(ForgeweaveBlocks.CLEAR_GLASS.get().asItem()),
                "expected furnace-smelting glass to give clear glass, got " + smelted);

        helper.succeed();
    }

    /** Every one of the 16 colors crafts from 8 clear glass + its own dye, matching upstream's shape. */
    @GameTest(template = "empty")
    public static void everyStainedColorCraftsFromClearGlassAndItsDye(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack clearGlass = new ItemStack(ForgeweaveBlocks.CLEAR_GLASS.get());

        List<String> failures = new ArrayList<>();
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            ItemStack dye = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(color.dye().getName() + "_dye")));
            CraftingInput input = CraftingInput.of(3, 3, List.of(
                    clearGlass, clearGlass, clearGlass,
                    clearGlass, dye, clearGlass,
                    clearGlass, clearGlass, clearGlass));

            ItemStack crafted = level.recipeAccess()
                    .getRecipeFor(RecipeType.CRAFTING, input, level)
                    .map(match -> match.value().assemble(input))
                    .orElse(ItemStack.EMPTY);

            if (!crafted.is(color.block().get().asItem()) || crafted.getCount() != 8) {
                failures.add(color.dye().getName() + " -> " + crafted);
            }
        }

        helper.assertTrue(failures.isEmpty(),
                "expected 8 clear glass + dye to craft 8 stained glass of that color; failures: " + failures);
        helper.succeed();
    }

    /** Issue #1282: the bordered, borderless and glinting forms of all 17 glasses cut into each other, 1:1. */
    @GameTest(template = "empty")
    public static void everyClearGlassFormCutsIntoTheOthers(GameTestHelper helper) {
        List<String> failures = new ArrayList<>();
        for (List<Block> forms : glassForms()) {
            for (Block from : forms) {
                forms.stream().filter(to -> to != from).forEach(to -> assertCuts(helper, from, to, failures));
            }
        }
        helper.assertTrue(failures.isEmpty(), "missing or wrong stonecutting recipes: " + failures);
        helper.succeed();
    }

    /**
     * Issue #1336, {@code borderlessGlass} off: no glass cuts into a borderless one, not even for
     * Create's saw, which reads only the ingredient. The viewers hide all 102 conversions and the
     * creative tab lists no borderless glass. A borderless glass a player already has still places,
     * drops itself and cuts back into the ordinary glass. Back on, everything cuts again with no reload.
     */
    @GameTest(template = "empty")
    public static void borderlessGlassOffStopsCuttingItButKeepsWhatExists(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Collection<RecipeHolder<StonecutterRecipe>> recipes =
                helper.getLevel().recipeAccess().recipeMap().byType(RecipeType.STONECUTTING);
        List<String> failures = new ArrayList<>();
        helper.assertTrue(RecipeViewerContent.disabledStonecutting(recipes).isEmpty(),
                "with the toggle on, the viewers must hide nothing");
        helper.assertValueEqual(borderlessInTab(helper), 34L, "borderless glasses in the creative tab");

        ForgeweaveConfig.BORDERLESS_GLASS.set(false);
        try {
            for (List<Block> forms : glassForms()) {
                Block ordinary = forms.get(0);
                for (Block from : forms) {
                    List<ItemStack> cuts = cuts(helper, from);
                    boolean expected = from == ordinary ? cuts.isEmpty()
                            : cuts.size() == 1 && cuts.get(0).is(ordinary.asItem());
                    if (!expected) {
                        failures.add(from + " cuts into " + cuts);
                    }
                }
                Block borderless = forms.get(1);
                helper.setBlock(pos, borderless);
                List<ItemStack> drops = Block.getDrops(helper.getBlockState(pos), helper.getLevel(),
                        helper.absolutePos(pos), null, null, ItemStack.EMPTY);
                if (drops.size() != 1 || !drops.get(0).is(borderless.asItem())) {
                    failures.add(borderless + " dropped " + drops);
                }
            }
            long open = recipes.stream()
                    .filter(holder -> !ContentFamilies.itemEnabled(
                            holder.value().assemble(new SingleRecipeInput(ItemStack.EMPTY))))
                    .filter(holder -> holder.value().input().items()
                            .anyMatch(item -> holder.value().input().test(new ItemStack(item))))
                    .count();
            helper.assertValueEqual(open, 0L, "switched-off cuts with an ingredient something can satisfy");
            helper.assertValueEqual(RecipeViewerContent.disabledStonecutting(recipes).size(), 102,
                    "stonecutting recipes the viewers hide");
            helper.assertValueEqual(borderlessInTab(helper), 0L, "borderless glasses in the creative tab");
        } finally {
            ForgeweaveConfig.BORDERLESS_GLASS.set(true);
        }
        for (List<Block> forms : glassForms()) {
            assertCuts(helper, forms.get(0), forms.get(1), failures);
            assertCuts(helper, forms.get(0), forms.get(2), failures);
        }
        helper.assertTrue(failures.isEmpty(), failures.toString());
        helper.succeed();
    }

    private static long borderlessInTab(GameTestHelper helper) {
        List<ItemStack> shown = new ArrayList<>();
        ForgeweaveCreativeTab.addGeneralItems(new CreativeModeTab.ItemDisplayParameters(FeatureFlags.VANILLA_SET, true,
                helper.getLevel().registryAccess()), (stack, visibility) -> shown.add(stack), false);
        List<Item> borderless = glassForms().stream().flatMap(forms -> forms.stream().skip(1)).map(Block::asItem).toList();
        return shown.stream().filter(stack -> borderless.contains(stack.getItem())).count();
    }

    private static void assertCuts(GameTestHelper helper, Block from, Block to, List<String> failures) {
        List<ItemStack> results = cuts(helper, from);
        if (results.stream().noneMatch(result -> result.is(to.asItem()) && result.getCount() == 1)) {
            failures.add(from + " -> " + to + ", got " + results);
        }
    }

    /**
     * Everything a stonecutter makes of {@code from}, read off the real menu, which never calls
     * {@code Recipe#matches}. Also checks that {@code matches} and the list a client gets agree with it:
     * the client's menu filters its own copy, and the two pick a recipe by index.
     */
    private static List<ItemStack> cuts(GameTestHelper helper, Block from) {
        ItemStack stack = new ItemStack(from);
        SingleRecipeInput input = new SingleRecipeInput(stack);
        StonecutterMenu menu = new StonecutterMenu(0, helper.makeMockPlayer(GameType.SURVIVAL).getInventory());
        menu.getSlot(StonecutterMenu.INPUT_SLOT).set(stack);
        List<ItemStack> results = menu.getVisibleRecipes().entries().stream()
                .map(entry -> entry.recipe().recipe().orElseThrow().value().assemble(input))
                .toList();

        long matching = helper.getLevel().recipeAccess().recipeMap()
                .getRecipesFor(RecipeType.STONECUTTING, input, helper.getLevel()).count();
        helper.assertValueEqual(matching, (long) results.size(), "stonecutting recipes matching " + from);

        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),
                helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        StreamCodec<RegistryFriendlyByteBuf, SelectableRecipe.SingleInputSet<StonecutterRecipe>> codec =
                SelectableRecipe.SingleInputSet.noRecipeCodec();
        codec.encode(buffer, helper.getLevel().recipeAccess().stonecutterRecipes());
        helper.assertValueEqual(codec.decode(buffer).selectByInput(stack).size(), results.size(),
                "cuts of " + from + " on the client");
        return results;
    }

    /** Issue #1282: all 34 borderless glasses place, drop themselves by hand and hide the faces they share. */
    @GameTest(template = "empty")
    public static void everyBorderlessGlassDropsItselfAndHidesSharedFaces(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        List<String> failures = new ArrayList<>();
        for (List<Block> forms : glassForms()) {
            for (Block block : forms.subList(1, forms.size())) {
                helper.setBlock(pos, block);
                BlockState state = helper.getBlockState(pos);
                List<ItemStack> drops = Block.getDrops(state, helper.getLevel(), helper.absolutePos(pos), null, null, ItemStack.EMPTY);
                if (drops.size() != 1 || !drops.get(0).is(block.asItem()) || drops.get(0).getCount() != 1) {
                    failures.add(block + " dropped " + drops);
                }
                if (forms.stream().anyMatch(other ->
                        state.skipRendering(other.defaultBlockState(), Direction.EAST) != (other == block))) {
                    failures.add(block + " must hide a face only against its own kind");
                }
            }
        }
        helper.assertTrue(failures.isEmpty(), failures.toString());
        helper.succeed();
    }

    /** All 48 stained glasses give a beacon beam their own tint, as 1.12's did; the plain ones leave it alone. */
    @GameTest(template = "empty")
    public static void everyStainedGlassHasItsBeaconColor(GameTestHelper helper) {
        List<String> failures = new ArrayList<>();
        for (Block plain : glassForms().get(0)) {
            if (beaconColor(helper, plain) != null) {
                failures.add(plain + " must not color the beam");
            }
        }
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            for (Block block : List.of(color.block().get(), color.borderless().get(), color.glinting().get())) {
                Integer beam = beaconColor(helper, block);
                if (beam == null || beam != ARGB.opaque(color.tint())) {
                    failures.add(block + " gives " + beam);
                }
            }
        }
        helper.assertTrue(failures.isEmpty(), failures.toString());
        helper.succeed();
    }

    private static Integer beaconColor(GameTestHelper helper, Block block) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        return block.defaultBlockState().getBeaconColorMultiplier(helper.getLevel(), pos, pos.below());
    }

    /** A real beacon under a red, a plain and a blue glass: red from the first on, then the mix of both. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aBeaconBeamTakesTheColorsOfTheGlassAboveIt(GameTestHelper helper) {
        BlockPos beacon = new BlockPos(2, 2, 2);
        BlockPos.betweenClosed(1, 1, 1, 3, 1, 3).forEach(pos -> helper.setBlock(pos, Blocks.IRON_BLOCK));
        helper.setBlock(beacon, Blocks.BEACON);
        helper.setBlock(beacon.above(1), ForgeweaveBlocks.CLEAR_STAINED_GLASS_RED.get());
        helper.setBlock(beacon.above(2), ForgeweaveBlocks.CLEAR_GLASS.get());
        helper.setBlock(beacon.above(3), ForgeweaveBlocks.CLEAR_STAINED_GLASS_BLUE.get());

        int red = 0xff993333;
        int mixed = ARGB.average(red, 0xff334cb2);
        helper.succeedWhen(() -> {
            BeaconBlockEntity entity = helper.getBlockEntity(beacon, BeaconBlockEntity.class);
            List<Integer> colors = entity.getBeamSections().stream()
                    .map(BeaconBeamOwner.Section::getColor).toList();
            helper.assertTrue(colors.size() == 3 && colors.get(1) == red && colors.get(2) == mixed,
                    "the beam's colors are " + colors.stream().map(Integer::toHexString).toList());
        });
    }

    /** The bordered, borderless and glinting form of each of the 17 glasses, in that order. */
    private static List<List<Block>> glassForms() {
        List<List<Block>> forms = new ArrayList<>();
        forms.add(List.of(ForgeweaveBlocks.CLEAR_GLASS.get(), ForgeweaveBlocks.BORDERLESS_CLEAR_GLASS.get(),
                ForgeweaveBlocks.GLINTING_BORDERLESS_CLEAR_GLASS.get()));
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            forms.add(List.of(color.block().get(), color.borderless().get(), color.glinting().get()));
        }
        return forms;
    }
}
