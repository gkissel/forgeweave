package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredHolder;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.data.ForgeweaveItemTagsProvider;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.SearedLookItem;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;

/**
 * The looks a player crafts onto seared blocks: made in a crafting grid, kept through placing, breaking,
 * picking and cutting, and left alone by the core that repaints every other block of its wall.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SearedLookGameTests {

    private static Map<SearedLook, Item> materials() {
        return Map.of(SearedLook.KEPT_STANDARD, ForgeweaveItems.GROUT.get(), SearedLook.KEPT_NETHER, Items.NETHER_BRICK,
                SearedLook.KEPT_END, Items.END_STONE, SearedLook.KEPT_DEEP, Items.SCULK,
                SearedLook.PALE_END, Items.POPPED_CHORUS_FRUIT, SearedLook.DRAGONBONE, Items.END_ROD,
                SearedLook.DRAGONSCALE, Items.DRAGON_BREATH);
    }

    private static List<Item> blocks() {
        return ForgeweaveItems.ITEMS.getEntries().stream().<Item>map(DeferredHolder::get)
                .filter(SearedLookItem.class::isInstance).toList();
    }

    // ------------------------------------------------------------------------------ crafting

    @GameTest(template = "empty")
    public static void onePieceOfMaterialGivesOneToEightBlocksTheLook(GameTestHelper helper) {
        helper.assertValueEqual(blocks().size(), 32, "blocks that can keep a look");
        helper.assertValueEqual(materials().keySet(), Set.copyOf(SearedLook.KEPT), "looks with a material");
        for (Item block : blocks()) {
            helper.assertTrue(new ItemStack(block).is(ForgeweaveItemTagsProvider.TAKES_SEARED_LOOK), block + " must be in the tag");
            for (SearedLook look : SearedLook.KEPT) {
                for (int count : new int[] {1, 3, 8}) {
                    ItemStack made = craft(helper, grid(new ItemStack(block), count, materials().get(look)));
                    helper.assertTrue(ItemStack.matches(made, look.on(new ItemStack(block, count))),
                            count + " " + block + " with " + materials().get(look) + " gave " + made + " " + made.getComponentsPatch());
                }
            }
        }
        helper.succeed();
    }

    /** From one look to another works too, and a tank keeps the fluid in it. */
    @GameTest(template = "empty")
    public static void aLookReplacesTheOldOneAndNothingElse(GameTestHelper helper) {
        ItemStack tank = SearedLook.KEPT_NETHER.on(new ItemStack(ForgeweaveItems.SEARED_TANK.get()));
        SimpleFluidContent lava = SimpleFluidContent.copyOf(new FluidStack(Fluids.LAVA, 1500));
        tank.set(ForgeweaveDataComponents.FLUID_CONTENT.get(), lava);

        ItemStack made = craft(helper, grid(tank, 1, Items.SCULK));

        helper.assertValueEqual(SearedLook.of(made), SearedLook.KEPT_DEEP, "look of the tank");
        helper.assertValueEqual(made.get(ForgeweaveDataComponents.FLUID_CONTENT.get()), lava, "fluid in the tank");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void whatTheRecipeRefuses(GameTestHelper helper) {
        ItemStack bricks = new ItemStack(ForgeweaveItems.SEARED_BRICKS.get());
        ItemStack brick = new ItemStack(Items.NETHER_BRICK);
        ItemStack nether = SearedLook.KEPT_NETHER.on(bricks.copy());
        assertNoLook(helper, "two kinds of block", bricks, new ItemStack(ForgeweaveItems.SEARED_STONE.get()), brick);
        assertNoLook(helper, "a plain block and one with a look", bricks, SearedLook.KEPT_END.on(bricks.copy()), brick);
        assertNoLook(helper, "two pieces of material", bricks, brick, brick);
        assertNoLook(helper, "the look the block already keeps", nether, brick);
        assertNoLook(helper, "no block", brick);
        assertNoLook(helper, "something else in the grid", bricks, brick, new ItemStack(Items.STICK));
        assertNoLook(helper, "stairs, which have no tier", new ItemStack(ForgeweaveItems.SEARED_STAIRS_BRICKS.get()), brick);
        assertNoLook(helper, "a Caster", new ItemStack(ForgeweaveItems.SEARED_CASTER.get()), brick);
        helper.succeed();
    }

    /** The stonecutter hands the look on, and a plain block still comes out plain. */
    @GameTest(template = "empty")
    public static void theStonecutterKeepsTheLook(GameTestHelper helper) {
        ItemStack bricks = new ItemStack(ForgeweaveItems.SEARED_BRICKS.get());
        for (SearedLook look : SearedLook.KEPT) {
            List<ItemStack> cuts = cuts(helper, look.on(bricks.copy())).stream()
                    .filter(cut -> cut.getItem() instanceof SearedLookItem).toList();
            helper.assertValueEqual(cuts.size(), 23, "patterns cut from " + look);
            cuts.forEach(cut -> helper.assertValueEqual(SearedLook.of(cut), look, "look of " + cut));
        }
        cuts(helper, bricks).forEach(cut -> helper.assertTrue(cut.getComponentsPatch().isEmpty(), cut + " must be plain"));
        helper.succeed();
    }

    // --------------------------------------------------------------------- placing and breaking

    /** Placed with its look, and both breaking and picking it give the same item back. */
    @GameTest(template = "smeltery")
    public static void aBlockTakesItsLookThereAndBack(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 2, 1);
        BlockPos at = helper.absolutePos(pos);
        for (Item item : blocks()) {
            for (SearedLook look : SearedLook.KEPT) {
                helper.setBlock(pos, Blocks.AIR);
                ItemStack stack = look.on(new ItemStack(item));
                place(helper, at, stack.copy());
                BlockState placed = helper.getBlockState(pos);
                helper.assertTrue(placed.is(((BlockItem) item).getBlock()), item + " was not placed, found " + placed);
                helper.assertValueEqual(placed.getValue(SearedTier.LOOK), look, "look of the placed " + item);

                ItemStack picked = placed.getBlock().getCloneItemStack(helper.getLevel(), at, placed);
                helper.assertTrue(ItemStack.matches(picked, stack), "picking " + placed + " gave " + picked);
                ItemStack drop = drop(helper, at, placed);
                helper.assertTrue(ItemStack.isSameItemSameComponents(new ItemStack(item), withoutLookAndFluid(drop))
                        && SearedLook.of(drop) == look, "breaking " + placed + " gave " + drop + " " + drop.getComponentsPatch());
            }
        }
        helper.succeed();
    }

    /** What a core painted is no property of the block: it drops and picks plain, and stacks with new ones. */
    @GameTest(template = "smeltery")
    public static void aPaintedBlockStillGivesThePlainItem(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        for (Item item : blocks()) {
            for (SmelteryCore tier : SmelteryCore.values()) {
                BlockState painted = SearedTier.withTier(((BlockItem) item).getBlock().defaultBlockState(), tier);
                helper.getLevel().setBlockAndUpdate(at, painted);
                helper.assertTrue(SearedLook.of(drop(helper, at, painted)) == null, painted + " must drop a plain block");
                helper.assertTrue(painted.getBlock().getCloneItemStack(helper.getLevel(), at, painted).getComponentsPatch().isEmpty(),
                        painted + " must pick a plain block");
            }
        }
        helper.succeed();
    }

    // -------------------------------------------------------------------------- in a smeltery

    /**
     * One block in every look there is, in the floor and a wall of a smeltery whose other blocks go to Nether
     * and then to Deep. The smeltery forms, and no kept look changes on the way.
     */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void aCoreRepaintsTheWallAndLeavesKeptLooksAlone(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 2);
        Map<BlockPos, SearedLook> kept = new HashMap<>();
        for (SearedLook look : SearedLook.KEPT) {
            int i = kept.size();
            kept.put(i < 6 ? new BlockPos(1 + i % 3, 2 + i / 3, 4) : new BlockPos(i - 5, 1, 1), look);
        }
        kept.forEach((pos, look) -> helper.setBlock(pos,
                ForgeweaveBlocks.SEARED_BRICKS.get().defaultBlockState().setValue(SearedTier.LOOK, look)));
        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.NETHER_CORE.get());
        helper.assertTrue(helper.<SmelteryControllerBlockEntity>getBlockEntity(SmelteryGameTests.CORE_POS).isFormed(),
                "blocks that keep a look must be smeltery wall and floor");

        helper.startSequence()
                .thenWaitUntil(() -> assertWall(helper, SmelteryCore.NETHER, kept))
                .thenExecute(() -> SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.DEEP_CORE.get()))
                .thenWaitUntil(() -> assertWall(helper, SmelteryCore.DEEP, kept))
                .thenSucceed();
    }

    /** A block with a look put in while the core's paint is on its way to that spot is not painted over. */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void aLookPutInAheadOfThePaintIsKept(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 2);
        BlockPos far = new BlockPos(4, 3, 3);
        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.NETHER_CORE.get());
        Map<BlockPos, SearedLook> kept = Map.of(far, SearedLook.KEPT_END);

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertValueEqual(SearedTier.tierOf(helper.getBlockState(far)), SmelteryCore.STANDARD, "tier before the paint");
                    helper.setBlock(far, helper.getBlockState(far).setValue(SearedTier.LOOK, SearedLook.KEPT_END));
                })
                .thenWaitUntil(() -> assertWall(helper, SmelteryCore.NETHER, kept))
                .thenIdle(80)
                .thenExecute(() -> assertWall(helper, SmelteryCore.NETHER, kept))
                .thenSucceed();
    }

    private static void assertWall(GameTestHelper helper, SmelteryCore tier, Map<BlockPos, SearedLook> kept) {
        int painted = 0;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(4, 4, 4))) {
            BlockState state = helper.getBlockState(pos);
            if (!state.hasProperty(SearedTier.LOOK)) {
                continue;
            }
            SearedLook expected = kept.getOrDefault(pos, SearedLook.painted(tier));
            helper.assertValueEqual(state.getValue(SearedTier.LOOK), expected, "look at " + pos);
            painted += expected.kept() ? 0 : 1;
        }
        helper.assertTrue(painted > 20, "the core must have painted the rest of the wall, it painted " + painted);
    }

    /** A faucet has no look of its own: on a drain that keeps the Nether look it is a Nether faucet. */
    @GameTest(template = "smeltery")
    public static void aFaucetTakesTheTierOfAKeptLook(GameTestHelper helper) {
        BlockPos drain = new BlockPos(1, 2, 1);
        helper.setBlock(drain, ForgeweaveBlocks.SEARED_DRAIN.get().defaultBlockState()
                .setValue(SearedTier.LOOK, SearedLook.KEPT_NETHER));
        helper.setBlock(drain.south(), ForgeweaveBlocks.FAUCET.get().defaultBlockState().setValue(FaucetBlock.FACING, Direction.NORTH));
        BlockState faucet = Block.updateFromNeighbourShapes(helper.getBlockState(drain.south()), helper.getLevel(),
                helper.absolutePos(drain.south()));
        helper.assertValueEqual(SearedTier.tierOf(faucet), SmelteryCore.NETHER, "tier of the faucet");
        helper.succeed();
    }

    /** The property kept its name and its first four values, so a wall saved before looks loads as it was. */
    @GameTest(template = "empty")
    public static void aWallFromAnOlderWorldLoadsUnchanged(GameTestHelper helper) {
        for (Item item : blocks()) {
            Block block = ((BlockItem) item).getBlock();
            CompoundTag saved = NbtUtils.writeBlockState(block.defaultBlockState());
            for (SmelteryCore tier : SmelteryCore.values()) {
                saved.getCompound("Properties").putString("tier", tier.getSerializedName());
                BlockState loaded = NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), saved);
                helper.assertValueEqual(loaded.getValue(SearedTier.LOOK), SearedLook.painted(tier), block + " saved as " + tier);
            }
            saved.getCompound("Properties").remove("tier");
            helper.assertValueEqual(NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), saved)
                    .getValue(SearedTier.LOOK), SearedLook.STANDARD, block + " from before tiers");
        }
        helper.succeed();
    }

    // -------------------------------------------------------------------------------- the option

    /** {@code searedLooks} off, as in the classic preset: no new looks, and the old ones stay. */
    @GameTest(template = "smeltery")
    public static void switchedOffNoLookIsCraftedAndTheOldOnesStay(GameTestHelper helper) {
        ItemStack bricks = new ItemStack(ForgeweaveItems.SEARED_BRICKS.get());
        ItemStack kept = SearedLook.KEPT_NETHER.on(bricks.copy());
        ForgeweaveConfig.SEARED_LOOKS.set(false);
        try {
            for (Item material : materials().values()) {
                assertNoLook(helper, material + " with the option off", bricks, new ItemStack(material));
            }
            Set<String> hidden = RecipeViewerContent.disabledCrafting(helper.getLevel().getRecipeManager()).stream()
                    .map(holder -> holder.id().getPath()).collect(Collectors.toSet());
            helper.assertValueEqual(hidden, SearedLook.KEPT.stream().map(look -> "seared_look_" + look.art()).collect(Collectors.toSet()),
                    "recipes the viewers hide");

            BlockPos pos = new BlockPos(1, 2, 1);
            place(helper, helper.absolutePos(pos), kept.copy());
            BlockState placed = helper.getBlockState(pos);
            helper.assertValueEqual(placed.getValue(SearedTier.LOOK), SearedLook.KEPT_NETHER, "look with the option off");
            helper.assertTrue(ItemStack.matches(drop(helper, helper.absolutePos(pos), placed), kept), "the drop must keep the look");
        } finally {
            ForgeweaveConfig.SEARED_LOOKS.set(true);
        }
        helper.succeed();
    }

    // ----------------------------------------------------------------------------------- helpers

    private static List<ItemStack> grid(ItemStack block, int count, Item material) {
        List<ItemStack> items = new ArrayList<>(Collections.nCopies(count, block));
        items.add(new ItemStack(material));
        return items;
    }

    /** Whatever the crafting table makes of {@code items}, laid out from the top left. */
    private static ItemStack craft(GameTestHelper helper, List<ItemStack> items) {
        List<ItemStack> grid = new ArrayList<>(items);
        while (grid.size() < 9) {
            grid.add(ItemStack.EMPTY);
        }
        CraftingInput input = CraftingInput.of(3, 3, grid);
        return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(match -> match.value().assemble(input, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
    }

    private static void assertNoLook(GameTestHelper helper, String what, ItemStack... items) {
        ItemStack made = craft(helper, List.of(items));
        helper.assertTrue(SearedLook.of(made) == null, what + " must not craft into " + made);
    }

    private static List<ItemStack> cuts(GameTestHelper helper, ItemStack from) {
        SingleRecipeInput input = new SingleRecipeInput(from);
        return helper.getLevel().getRecipeManager().getRecipesFor(RecipeType.STONECUTTING, input, helper.getLevel()).stream()
                .map(match -> match.value().assemble(input, helper.getLevel().registryAccess())).toList();
    }

    private static void place(GameTestHelper helper, BlockPos at, ItemStack stack) {
        ((BlockItem) stack.getItem()).place(new BlockPlaceContext(helper.makeMockPlayer(GameType.SURVIVAL),
                InteractionHand.MAIN_HAND, stack, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
    }

    private static ItemStack drop(GameTestHelper helper, BlockPos at, BlockState state) {
        List<ItemStack> drops = Block.getDrops(state, helper.getLevel(), at, helper.getLevel().getBlockEntity(at));
        helper.assertValueEqual(drops.size(), 1, "drops of " + state);
        return drops.get(0);
    }

    /** A broken tank says it is empty, which its plain item does not. */
    private static ItemStack withoutLookAndFluid(ItemStack stack) {
        ItemStack plain = stack.copy();
        plain.remove(DataComponents.BLOCK_STATE);
        plain.remove(ForgeweaveDataComponents.FLUID_CONTENT.get());
        return plain;
    }
}
