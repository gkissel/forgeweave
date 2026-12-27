package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ClearGlassPaneBlock;
import dev.gkissel.forgeweave.block.ClearGlassPaneBlock.Shape;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/** Issue #1494: the 17 clear glass panes. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ClearGlassPaneGameTests {

    /** Glass block, matching pane, and the dye that makes it, or null for the plain one. */
    private record Pane(Block glass, Block pane, DyeColor dye) {}

    private static List<Pane> panes() {
        List<Pane> panes = new ArrayList<>();
        panes.add(new Pane(ForgeweaveBlocks.CLEAR_GLASS.get(), ForgeweaveBlocks.CLEAR_GLASS_PANE.get(), null));
        ForgeweaveBlocks.clearStainedGlassColors()
                .forEach(color -> panes.add(new Pane(color.block().get(), color.pane().get(), color.dye())));
        return panes;
    }

    /** Vanilla's rule for all 17: a pane reaches for panes of any kind and full blocks, and for nothing else. */
    @GameTest(template = "empty")
    public static void everyPaneConnectsLikeAVanillaOne(GameTestHelper helper) {
        BlockPos middle = new BlockPos(2, 1, 2);
        List<String> failures = new ArrayList<>();
        for (Pane pane : panes()) {
            helper.setBlock(middle.north(), Blocks.GLASS_PANE);
            helper.setBlock(middle.south(), pane.glass());
            helper.setBlock(middle.east(), Blocks.OAK_FENCE);
            helper.setBlock(middle.west(), Blocks.AIR);
            helper.setBlock(middle, pane.pane());
            // setBlock skips placement, so let the neighbours tell the pane about themselves.
            BlockState state = Block.updateFromNeighbourShapes(helper.getBlockState(middle), helper.getLevel(),
                    helper.absolutePos(middle));
            if (!state.getValue(IronBarsBlock.NORTH) || !state.getValue(IronBarsBlock.SOUTH)
                    || state.getValue(IronBarsBlock.EAST) || state.getValue(IronBarsBlock.WEST)) {
                failures.add(state.toString());
            }
            if (!helper.getBlockState(middle.north()).getValue(IronBarsBlock.SOUTH)) {
                failures.add("a vanilla pane must reach back to " + pane.pane());
            }
            helper.setBlock(middle, Blocks.AIR);
        }
        helper.assertTrue(failures.isEmpty(), failures.toString());
        helper.succeed();
    }

    /**
     * The frame lines: only the same pane removes the line between two blocks. Another color, a vanilla
     * pane and a full block keep it, and a pane above counts only for the arms it has too.
     */
    @GameTest(template = "empty")
    public static void theFrameRunsOnOnlyIntoTheSamePane(GameTestHelper helper) {
        Block clear = ForgeweaveBlocks.CLEAR_GLASS_PANE.get();
        BlockPos middle = new BlockPos(2, 1, 2);
        helper.setBlock(middle, clear);
        helper.setBlock(middle.north(), clear);
        helper.setBlock(middle.south(), ForgeweaveBlocks.clearStainedGlassColors().getFirst().pane().get());
        helper.setBlock(middle.east(), Blocks.GLASS_PANE);
        helper.setBlock(middle.west(), ForgeweaveBlocks.CLEAR_GLASS.get());
        helper.setBlock(middle.above(), clear);
        helper.setBlock(middle.north().above(), clear);

        BlockState state = Block.updateFromNeighbourShapes(helper.getBlockState(middle), helper.getLevel(),
                helper.absolutePos(middle));
        helper.setBlock(middle, state);
        int north = ClearGlassPaneBlock.bit(Direction.NORTH);
        int south = ClearGlassPaneBlock.bit(Direction.SOUTH);
        int east = ClearGlassPaneBlock.bit(Direction.EAST);
        int west = ClearGlassPaneBlock.bit(Direction.WEST);
        Shape shape = ClearGlassPaneBlock.shape(helper.getLevel(), helper.absolutePos(middle), helper.getBlockState(middle));
        helper.assertValueEqual(shape, new Shape(north | south | east | west, north, north | south | east,
                ClearGlassPaneBlock.POST | north, 0), "the middle pane's shape");
        helper.succeed();
    }

    /** Six blocks make sixteen panes, and eight clear panes and a dye make eight stained ones. */
    @GameTest(template = "empty")
    public static void panesCraftFromTheirBlockAndFromADye(GameTestHelper helper) {
        ForgeweaveConfig.CLEAR_GLASS_PANES.set(true);
        List<String> failures = new ArrayList<>();
        for (Pane pane : panes()) {
            expect(helper, fromBlocks(helper, pane), pane.pane(), 16, failures);
            if (pane.dye() != null) {
                expect(helper, dyed(helper, pane), pane.pane(), 8, failures);
            }
        }
        helper.assertTrue(failures.isEmpty(), failures.toString());
        helper.succeed();
    }

    /** Sixteen panes melt to exactly the glass of the six blocks they came from, so no loop gains any. */
    @GameTest(template = "empty")
    public static void panesMeltForNoMoreThanTheirBlocks(GameTestHelper helper) {
        List<String> failures = new ArrayList<>();
        for (Pane pane : panes()) {
            int block = melted(helper, pane.glass());
            int one = melted(helper, pane.pane());
            if (one != melted(helper, Blocks.GLASS_PANE) || one == 0 || 16 * one != 6 * block) {
                failures.add(pane.pane() + " melts for " + one + " and its block for " + block);
            }
        }
        helper.assertTrue(failures.isEmpty(), failures.toString());
        helper.succeed();
    }

    private static int melted(GameTestHelper helper, Block block) {
        return MeltingRecipe.find(helper.getLevel().registryAccess(), new ItemStack(block))
                .map(MeltingRecipe::amount).orElse(0);
    }

    /**
     * {@code clearGlassPanes} off: neither recipe works, the viewers hide all 33 and the creative tab
     * lists no pane. One already placed still drops itself, and the vanilla pane still crafts.
     */
    @GameTest(template = "empty")
    public static void panesOffStopsMakingThemButKeepsWhatExists(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        List<String> failures = new ArrayList<>();
        helper.assertValueEqual(inTab(helper), 17L, "panes in the creative tab");
        ForgeweaveConfig.CLEAR_GLASS_PANES.set(false);
        try {
            for (Pane pane : panes()) {
                expect(helper, fromBlocks(helper, pane), Blocks.AIR, 0, failures);
                if (pane.dye() != null) {
                    expect(helper, dyed(helper, pane), Blocks.AIR, 0, failures);
                }
                helper.setBlock(pos, pane.pane());
                List<ItemStack> drops = Block.getDrops(helper.getBlockState(pos), helper.getLevel(),
                        helper.absolutePos(pos), null);
                if (drops.size() != 1 || !drops.getFirst().is(pane.pane().asItem()) || drops.getFirst().getCount() != 1) {
                    failures.add(pane.pane() + " dropped " + drops);
                }
            }
            helper.assertValueEqual(RecipeViewerContent.disabledCrafting(helper.getLevel().getRecipeManager()).stream()
                    .filter(holder -> holder.id().getPath().contains("clear_glass_pane")).count(), 33L,
                    "pane recipes the viewers hide");
            helper.assertValueEqual(inTab(helper), 0L, "panes in the creative tab");
            expect(helper, craft(helper, 3, 2, Collections.nCopies(6, new ItemStack(Items.GLASS))), Blocks.GLASS_PANE, 16, failures);
        } finally {
            ForgeweaveConfig.CLEAR_GLASS_PANES.set(true);
        }
        helper.assertTrue(failures.isEmpty(), failures.toString());
        helper.succeed();
    }

    private static long inTab(GameTestHelper helper) {
        List<ItemStack> shown = new ArrayList<>();
        ForgeweaveCreativeTab.addGeneralItems(new CreativeModeTab.ItemDisplayParameters(FeatureFlags.VANILLA_SET, true,
                helper.getLevel().registryAccess()), (stack, visibility) -> shown.add(stack), false);
        return shown.stream()
                .filter(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("clear_glass_pane")).count();
    }

    private static ItemStack fromBlocks(GameTestHelper helper, Pane pane) {
        return craft(helper, 3, 2, Collections.nCopies(6, new ItemStack(pane.glass())));
    }

    private static ItemStack dyed(GameTestHelper helper, Pane pane) {
        List<ItemStack> grid = new ArrayList<>(Collections.nCopies(9, new ItemStack(ForgeweaveBlocks.CLEAR_GLASS_PANE.get())));
        grid.set(4, new ItemStack(DyeItem.byColor(pane.dye())));
        return craft(helper, 3, 3, grid);
    }

    private static ItemStack craft(GameTestHelper helper, int width, int height, List<ItemStack> grid) {
        CraftingInput input = CraftingInput.of(width, height, grid);
        return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(match -> match.value().assemble(input, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
    }

    private static void expect(GameTestHelper helper, ItemStack crafted, Block block, int count, List<String> failures) {
        if (count == 0 ? !crafted.isEmpty() : !crafted.is(block.asItem()) || crafted.getCount() != count) {
            failures.add("expected " + count + " " + block + ", got " + crafted);
        }
    }

    private ClearGlassPaneGameTests() {}
}
