package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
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
import dev.gkissel.forgeweave.recipe.SearedLookRecipe;

/**
 * The looks a player crafts onto seared blocks: made in a crafting grid, kept through placing, breaking,
 * picking and cutting, and left alone by the core that repaints every other block of its wall.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SearedLookGameTests {

    private static Map<SearedLook, Item> materials() {
        return Map.of(SearedLook.KEPT_STANDARD, ForgeweaveItems.GROUT.get(), SearedLook.KEPT_NETHER, Items.NETHER_BRICK,
                SearedLook.KEPT_END, Items.END_STONE, SearedLook.KEPT_DEEP, Items.SCULK);
    }

    private static List<Item> blocks() {
        return ForgeweaveItems.ITEMS.getEntries().stream().<Item>map(DeferredHolder::get)
                .filter(SearedLookItem.class::isInstance).toList();
    }

    private static boolean isTrim(Item block) {
        return SearedLook.isTrim(new ItemStack(block));
    }

    private static List<Item> trim(Class<? extends Block> shape) {
        return blocks().stream().filter(SearedLookGameTests::isTrim)
                .filter(item -> shape.isInstance(((BlockItem) item).getBlock())).toList();
    }

    /** The look of a placed block, whichever of the two properties it is in. */
    private static SearedLook lookOf(BlockState state) {
        return state.getValue(SearedTier.lookProperty(state));
    }

    /** What {@code look} is on {@code block}: the Standard look of stairs and slabs is the plain block. */
    private static SearedLook expected(Item block, SearedLook look) {
        return isTrim(block) && look == SearedLook.KEPT_STANDARD ? null : look;
    }

    // ------------------------------------------------------------------------------ crafting

    @GameTest(template = "empty")
    public static void onePieceOfMaterialGivesOneToEightBlocksTheLook(GameTestHelper helper) {
        helper.assertValueEqual(blocks().size(), 32 + 12 + 12, "blocks that can keep a look, the stairs and slabs last");
        helper.assertValueEqual(materials().keySet(), Set.copyOf(SearedLook.KEPT), "looks with a material");
        for (Item block : blocks()) {
            helper.assertTrue(new ItemStack(block).is(ForgeweaveItemTagsProvider.TAKES_SEARED_LOOK), block + " must be in the tag");
            for (SearedLook look : SearedLook.KEPT) {
                if (expected(block, look) == null) {
                    assertNoLook(helper, "Grout on a plain " + block, new ItemStack(block), new ItemStack(materials().get(look)));
                    continue;
                }
                for (int count : new int[] {1, 3, 8}) {
                    ItemStack made = craft(helper, grid(new ItemStack(block), count, materials().get(look)));
                    helper.assertTrue(ItemStack.matches(made, look.on(new ItemStack(block, count))),
                            count + " " + block + " with " + materials().get(look) + " gave " + made + " " + made.getComponentsPatch());
                    helper.assertValueEqual(SearedLook.of(made), look, "look of " + made);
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

        made = craft(helper, grid(tank, 1, ForgeweaveItems.GROUT.get()));
        helper.assertTrue(SearedLook.of(made) == null, "Grout must take the look off the tank");
        helper.assertValueEqual(made.get(ForgeweaveDataComponents.FLUID_CONTENT.get()), lava, "fluid in the plain tank");
        helper.succeed();
    }

    /** Grout takes any look off every block, the Standard one too, and what is left stacks with new ones. */
    @GameTest(template = "empty")
    public static void groutTakesAnyLookOff(GameTestHelper helper) {
        for (Item block : blocks()) {
            for (SearedLook look : SearedLook.KEPT) {
                if (expected(block, look) == null) {
                    continue;
                }
                for (int count : new int[] {1, 8}) {
                    ItemStack made = craft(helper, grid(look.on(new ItemStack(block)), count, ForgeweaveItems.GROUT.get()));
                    helper.assertTrue(ItemStack.matches(made, new ItemStack(block, count)),
                            "Grout on " + count + " " + block + " in " + look + " gave " + made + " " + made.getComponentsPatch());
                }
            }
        }
        helper.succeed();
    }

    /** Every swap of one seared pattern for another at the crafting table hands the look on, and a mix gives a plain block. */
    @GameTest(template = "empty")
    public static void swappingPatternsKeepsTheLook(GameTestHelper helper) {
        int swaps = 0;
        for (RecipeHolder<CraftingRecipe> holder : helper.getLevel().recipeAccess().recipeMap().byType(RecipeType.CRAFTING)) {
            List<Ingredient> used = holder.value().placementInfo().ingredients();
            ItemStack plain = result(helper, holder.value());
            if (holder.value() instanceof SearedLookRecipe || !(plain.getItem() instanceof SearedLookItem) || used.isEmpty()
                    || !used.stream().allMatch(input -> input.items().allMatch(item -> item.value() instanceof SearedLookItem))) {
                continue;
            }
            swaps++;
            List<ItemStack> blocks = used.stream().map(input -> new ItemStack(input.items().findFirst().orElseThrow())).toList();
            // Only what is in the grid matters to assemble, not where.
            assertMade(helper, assemble(helper, holder, blocks), plain, null);
            for (SearedLook look : SearedLook.KEPT) {
                List<ItemStack> kept = new ArrayList<>(blocks.stream().map(block -> look.on(block.copy())).toList());
                assertMade(helper, assemble(helper, holder, kept), plain, look);
                if (kept.size() > 1) {
                    kept.set(0, blocks.getFirst());
                    assertMade(helper, assemble(helper, holder, kept), plain, null);
                    kept.set(0, (look == SearedLook.KEPT_END ? SearedLook.KEPT_DEEP : SearedLook.KEPT_END).on(blocks.getFirst().copy()));
                    assertMade(helper, assemble(helper, holder, kept), plain, null);
                }
            }
        }
        // The ten swaps of the 1.12 cycle, thirteen decorative blocks and three ways back, twelve stairs and twelve slabs.
        helper.assertValueEqual(swaps, 10 + 13 + 3 + 12 + 12, "recipes from seared blocks to seared blocks");
        helper.succeed();
    }

    /** What {@code recipe} lists as its result, nothing for a special one. */
    private static ItemStack result(GameTestHelper helper, Recipe<?> recipe) {
        return recipe.display().stream()
                .map(display -> display.result().resolveForFirstStack(SlotDisplayContext.fromLevel(helper.getLevel())))
                .findFirst().orElse(ItemStack.EMPTY);
    }

    private static ItemStack assemble(GameTestHelper helper, RecipeHolder<CraftingRecipe> holder, List<ItemStack> items) {
        return holder.value().assemble(CraftingInput.of(items.size(), 1, items));
    }

    /** Six blocks to four stairs and three to six slabs, in the look of the blocks. */
    @GameTest(template = "empty")
    public static void stairsAndSlabsAreCraftedInTheLookOfTheirBlocks(GameTestHelper helper) {
        ItemStack bricks = new ItemStack(ForgeweaveItems.SEARED_BRICKS.get());
        ItemStack stairs = new ItemStack(ForgeweaveItems.SEARED_STAIRS_BRICKS.get(), 4);
        ItemStack slabs = new ItemStack(ForgeweaveItems.SEARED_SLAB_BRICKS.get(), 6);
        ItemStack none = ItemStack.EMPTY;
        List<ItemStack> from = new ArrayList<>(List.of(bricks));
        SearedLook.KEPT.forEach(look -> from.add(look.on(bricks.copy())));
        for (ItemStack b : from) {
            assertMade(helper, craft(helper, List.of(b, none, none, b, b, none, b, b, b)), stairs, SearedLook.of(b));
            assertMade(helper, craft(helper, List.of(b, b, b)), slabs, SearedLook.of(b));
        }
        ItemStack nether = SearedLook.KEPT_NETHER.on(bricks.copy());
        assertMade(helper, craft(helper, List.of(nether, nether, SearedLook.KEPT_END.on(bricks.copy()))), slabs, null);
        assertMade(helper, craft(helper, List.of(nether, bricks, bricks)), slabs, null);
        ItemStack loose = new ItemStack(ForgeweaveItems.SEARED_BRICK.get());
        assertMade(helper, craft(helper, List.of(loose, loose)), slabs.copyWithCount(1), null);
        assertMade(helper, craft(helper, List.of(nether)), new ItemStack(ForgeweaveItems.SEARED_FANCY_BRICKS.get()), SearedLook.KEPT_NETHER);
        helper.succeed();
    }

    private static void assertMade(GameTestHelper helper, ItemStack made, ItemStack plain, @Nullable SearedLook look) {
        ItemStack expected = look == null ? plain : look.on(plain.copy());
        helper.assertTrue(ItemStack.matches(made, expected), "expected " + expected + " " + expected.getComponentsPatch()
                + ", crafted " + made + " " + made.getComponentsPatch());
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
        assertNoLook(helper, "stairs and the slab of the same block", new ItemStack(ForgeweaveItems.SEARED_STAIRS_BRICKS.get()),
                new ItemStack(ForgeweaveItems.SEARED_SLAB_BRICKS.get()), brick);
        assertNoLook(helper, "brownstone stairs", new ItemStack(ForgeweaveBlocks.BROWNSTONE_BRICKS.stairs().get()), brick);
        assertNoLook(helper, "a Caster", new ItemStack(ForgeweaveItems.SEARED_CASTER.get()), brick);
        helper.succeed();
    }

    /**
     * A furnace cracks Seared Bricks in every look, in its usual 200 ticks, and the cracked ones keep it. Any
     * other cooking recipe from one seared block to another has to do the same.
     */
    @GameTest(template = "smeltery", timeoutTicks = 300)
    public static void aFurnaceKeepsTheLook(GameTestHelper helper) {
        ItemStack bricks = new ItemStack(ForgeweaveItems.SEARED_BRICKS.get());
        ItemStack cracked = new ItemStack(ForgeweaveItems.SEARED_CRACKED_BRICKS.get());
        int recipes = 0;
        for (RecipeHolder<?> holder : helper.getLevel().recipeAccess().recipeMap().values()) {
            if (!(holder.value() instanceof AbstractCookingRecipe cooking)
                    || !(result(helper, cooking).getItem() instanceof SearedLookItem)) {
                continue;
            }
            for (ItemStack block : cooking.input().items().map(ItemStack::new).toList()) {
                if (block.getItem() instanceof SearedLookItem) {
                    recipes++;
                    ItemStack made = cooking.assemble(new SingleRecipeInput(SearedLook.KEPT_END.on(block.copy())));
                    helper.assertTrue(SearedLook.of(made) == SearedLook.KEPT_END, holder.id() + " must keep the look");
                    helper.assertValueEqual(cooking.cookingTime(), 200, "ticks of " + holder.id());
                    helper.assertValueEqual(cooking.experience(), 0.1F, "experience of " + holder.id());
                }
            }
        }
        helper.assertValueEqual(recipes, 1, "cooking recipes from a seared block to a seared block");

        List<SearedLook> looks = new ArrayList<>(SearedLook.KEPT);
        looks.add(null);
        for (int i = 0; i < looks.size(); i++) {
            helper.setBlock(new BlockPos(i, 2, 1), Blocks.FURNACE);
            FurnaceBlockEntity furnace = helper.getBlockEntity(new BlockPos(i, 2, 1), FurnaceBlockEntity.class);
            furnace.setItem(0, looks.get(i) == null ? bricks.copy() : looks.get(i).on(bricks.copy()));
            furnace.setItem(1, new ItemStack(Items.COAL));
        }
        helper.succeedWhen(() -> {
            for (int i = 0; i < looks.size(); i++) {
                assertMade(helper, helper.getBlockEntity(new BlockPos(i, 2, 1), FurnaceBlockEntity.class).getItem(2), cracked, looks.get(i));
            }
        });
    }

    /** The stonecutter hands the look on, and a plain block still comes out plain. */
    @GameTest(template = "empty")
    public static void theStonecutterKeepsTheLook(GameTestHelper helper) {
        ItemStack bricks = new ItemStack(ForgeweaveItems.SEARED_BRICKS.get());
        for (SearedLook look : SearedLook.KEPT) {
            List<ItemStack> cuts = cuts(helper, look.on(bricks.copy()));
            helper.assertValueEqual(cuts.size(), 23 + 2, "patterns, stairs and slabs cut from " + look);
            cuts.forEach(cut -> helper.assertTrue(SearedLook.of(cut) == expected(cut.getItem(), look), cut + " is " + SearedLook.of(cut)));
            helper.assertValueEqual(cuts.stream().filter(cut -> cut.is(ForgeweaveItems.SEARED_SLAB_BRICKS.get()))
                    .mapToInt(ItemStack::getCount).sum(), 2, "slabs from one block");
        }
        cuts(helper, bricks).forEach(cut -> helper.assertTrue(cut.getComponentsPatch().isEmpty(), cut + " must be plain"));
        helper.succeed();
    }

    /**
     * The menu a player uses, clicked the way a player does: swapping the block in it for the same one in
     * another look throws the old result away. Otherwise plain bricks would cut into Nether slabs, and with
     * the option off too.
     */
    @GameTest(template = "empty")
    public static void theStonecutterStartsOverWhenTheLookChanges(GameTestHelper helper) {
        ItemStack bricks = new ItemStack(ForgeweaveItems.SEARED_BRICKS.get());
        List<ItemStack> inputs = new ArrayList<>(List.of(bricks));
        SearedLook.KEPT.forEach(look -> inputs.add(look.on(bricks.copy())));
        for (boolean enabled : new boolean[] {true, false}) {
            ForgeweaveConfig.SEARED_LOOKS.set(enabled);
            try {
                for (ItemStack first : inputs) {
                    for (ItemStack second : inputs) {
                        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
                        StonecutterMenu menu = new StonecutterMenu(1, player.getInventory(),
                                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(BlockPos.ZERO)));
                        menu.setCarried(first.copy());
                        menu.clicked(StonecutterMenu.INPUT_SLOT, 0, ContainerInput.PICKUP, player);
                        cutSlabs(helper, menu, player, SearedLook.of(first));

                        menu.setCarried(second.copy());
                        menu.clicked(StonecutterMenu.INPUT_SLOT, 0, ContainerInput.PICKUP, player);
                        if (first == second) {
                            helper.assertValueEqual(menu.getSlot(StonecutterMenu.INPUT_SLOT).getItem().getCount(), 2, "bricks in the slot");
                            helper.assertTrue(menu.getSelectedRecipeIndex() >= 0, "more of the same block must leave the choice alone");
                            continue;
                        }
                        helper.assertTrue(ItemStack.matches(menu.getCarried(), first), "the first block must come back, got " + menu.getCarried());
                        ItemStack stale = menu.getSlot(StonecutterMenu.RESULT_SLOT).getItem();
                        helper.assertTrue(stale.isEmpty() && menu.getSelectedRecipeIndex() == -1,
                                "after " + first.getComponentsPatch() + " the result must be cleared, it is " + stale + " " + stale.getComponentsPatch());

                        cutSlabs(helper, menu, player, SearedLook.of(second));
                        menu.setCarried(ItemStack.EMPTY);
                        menu.clicked(StonecutterMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
                        assertMade(helper, menu.getCarried(), new ItemStack(ForgeweaveItems.SEARED_SLAB_BRICKS.get(), 2), trimLook(SearedLook.of(second)));
                        helper.assertFalse(menu.hasInputItem(), "the block must be used up");
                        helper.assertTrue(menu.getSlot(StonecutterMenu.RESULT_SLOT).getItem().isEmpty(), "one block, one cut");
                    }
                }
            } finally {
                ForgeweaveConfig.SEARED_LOOKS.set(true);
            }
        }
        helper.succeed();
    }

    /** Clicks the slab recipe in {@code menu} and checks what lies in the result slot. */
    private static void cutSlabs(GameTestHelper helper, StonecutterMenu menu, Player player, @Nullable SearedLook look) {
        Item slab = ForgeweaveItems.SEARED_SLAB_BRICKS.get();
        for (int i = 0; i < menu.getVisibleRecipes().size(); i++) {
            if (menu.getVisibleRecipes().entries().get(i).recipe().optionDisplay()
                    .resolveForFirstStack(SlotDisplayContext.fromLevel(helper.getLevel())).is(slab)) {
                menu.clickMenuButton(player, i);
                assertMade(helper, menu.getSlot(StonecutterMenu.RESULT_SLOT).getItem(), new ItemStack(slab, 2), trimLook(look));
                return;
            }
        }
        helper.fail("no slab among " + menu.getVisibleRecipes().size() + " recipes");
    }

    /** {@code look} on stairs or a slab, where the Standard one is the plain block. */
    @Nullable
    private static SearedLook trimLook(@Nullable SearedLook look) {
        return look == SearedLook.KEPT_STANDARD ? null : look;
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
                helper.assertValueEqual(lookOf(placed), expected(item, look) == null ? SearedLook.STANDARD : look, "look of the placed " + item);

                ItemStack picked = picked(helper, at, placed);
                helper.assertTrue(ItemStack.matches(picked, stack), "picking " + placed + " gave " + picked);
                ItemStack drop = drop(helper, at, placed);
                helper.assertTrue(ItemStack.isSameItemSameComponents(new ItemStack(item), withoutLookAndFluid(drop))
                        && SearedLook.of(drop) == expected(item, look), "breaking " + placed + " gave " + drop + " " + drop.getComponentsPatch());
            }
        }
        helper.succeed();
    }

    /** Two halves join only in the same look, and the double slab drops both of them in it. */
    @GameTest(template = "smeltery")
    public static void twoSlabsJoinOnlyInTheSameLook(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 2, 1);
        BlockPos at = helper.absolutePos(pos);
        for (Item item : trim(SlabBlock.class)) {
            List<ItemStack> halves = new ArrayList<>(List.of(new ItemStack(item)));
            SearedLook.KEPT.stream().filter(look -> look != SearedLook.KEPT_STANDARD)
                    .forEach(look -> halves.add(look.on(new ItemStack(item))));
            for (ItemStack first : halves) {
                for (ItemStack second : halves) {
                    helper.setBlock(pos, Blocks.AIR);
                    helper.setBlock(pos.above(), Blocks.AIR);
                    place(helper, at, first.copy());
                    BlockState half = helper.getBlockState(pos);
                    helper.assertValueEqual(half.getValue(SlabBlock.TYPE), SlabType.BOTTOM, "first " + first);
                    // On top of the half that is there, the way a player finishes a double slab.
                    ((BlockItem) item).place(new BlockPlaceContext(helper.makeMockPlayer(GameType.SURVIVAL), InteractionHand.MAIN_HAND,
                            second.copy(), new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
                    BlockState now = helper.getBlockState(pos);
                    if (first != second) {
                        helper.assertValueEqual(now, half, "a half in another look");
                        BlockState above = helper.getBlockState(pos.above());
                        helper.assertTrue(above.is(half.getBlock()) && ItemStack.matches(picked(helper, at.above(), above), second),
                                "the other half must go on top as a slab of its own, found " + above);
                        continue;
                    }
                    helper.assertValueEqual(now, half.setValue(SlabBlock.TYPE, SlabType.DOUBLE), "two halves of " + first);
                    ItemStack drop = drop(helper, at, now);
                    helper.assertTrue(ItemStack.matches(drop, first.copyWithCount(2)), now + " dropped " + drop + " " + drop.getComponentsPatch());
                }
            }
        }
        helper.succeed();
    }

    /** Water gets in and out and corners form around it, and the look stays through all of it. */
    @GameTest(template = "smeltery")
    public static void stairsAndSlabsInWaterKeepTheirLook(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 2);
        BlockPos at = helper.absolutePos(pos);
        List<Item> trim = new ArrayList<>(trim(StairBlock.class));
        trim.addAll(trim(SlabBlock.class));
        helper.assertValueEqual(trim.size(), 24, "stairs and slabs");
        for (Item item : trim) {
            helper.setBlock(pos, Blocks.WATER);
            place(helper, at, SearedLook.KEPT_DEEP.on(new ItemStack(item)));
            BlockState placed = helper.getBlockState(pos);
            helper.assertTrue(placed.getValue(BlockStateProperties.WATERLOGGED), item + " must hold the water it was put in");
            helper.assertValueEqual(lookOf(placed), SearedLook.KEPT_DEEP, "look under water");
            if (placed.getBlock() instanceof StairBlock) {
                BlockState facing = placed.setValue(StairBlock.FACING, Direction.NORTH);
                helper.setBlock(pos, facing);
                // Plain stairs at a right angle: a corner is about shape, not about looks.
                helper.setBlock(pos.north(), placed.getBlock().defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
                BlockState corner = helper.getBlockState(pos);
                helper.assertValueEqual(corner, facing.setValue(StairBlock.SHAPE, StairsShape.OUTER_RIGHT), "the corner");
                helper.setBlock(pos.north(), Blocks.AIR);
            }
            ItemStack bucket = ((BucketPickup) placed.getBlock()).pickupBlock(null, helper.getLevel(), at, helper.getBlockState(pos));
            helper.assertTrue(bucket.is(Items.WATER_BUCKET), "the water must come out of " + item);
            helper.assertValueEqual(lookOf(helper.getBlockState(pos)), SearedLook.KEPT_DEEP, "look without the water");
        }
        helper.succeed();
    }

    /** What a core painted is no property of the block: it drops and picks plain, and stacks with new ones. */
    @GameTest(template = "smeltery")
    public static void aPaintedBlockStillGivesThePlainItem(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        for (Item item : blocks()) {
            if (isTrim(item)) {
                continue; // No core paints these, see stairsAndSlabsAreNoWallInAnyLook.
            }
            for (SmelteryCore tier : SmelteryCore.values()) {
                BlockState painted = SearedTier.withTier(((BlockItem) item).getBlock().defaultBlockState(), tier);
                helper.getLevel().setBlockAndUpdate(at, painted);
                helper.assertTrue(SearedLook.of(drop(helper, at, painted)) == null, painted + " must drop a plain block");
                helper.assertTrue(picked(helper, at, painted).getComponentsPatch().isEmpty(),
                        painted + " must pick a plain block");
            }
        }
        helper.succeed();
    }

    // -------------------------------------------------------------------------- in a smeltery

    /**
     * Four stretches of wall, each keeping its own look, in a smeltery whose other blocks go to Nether and
     * then to Deep. The smeltery forms, and no kept look changes on the way.
     */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void aCoreRepaintsTheWallAndLeavesKeptLooksAlone(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 2);
        Map<BlockPos, SearedLook> kept = Map.of(
                new BlockPos(1, 1, 1), SearedLook.KEPT_END, new BlockPos(1, 2, 4), SearedLook.KEPT_NETHER,
                new BlockPos(2, 2, 4), SearedLook.KEPT_STANDARD, new BlockPos(3, 2, 4), SearedLook.KEPT_DEEP);
        kept.forEach((pos, look) -> helper.setBlock(pos,
                ForgeweaveBlocks.SEARED_BRICKS.get().defaultBlockState().setValue(SearedTier.LOOK, look)));
        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.NETHER_CORE.get());
        helper.assertTrue(helper.getBlockEntity(SmelteryGameTests.CORE_POS, SmelteryControllerBlockEntity.class).isFormed(),
                "blocks that keep a look must be smeltery wall and floor");

        helper.startSequence()
                .thenWaitUntil(() -> assertWall(helper, SmelteryCore.NETHER, kept))
                .thenExecute(() -> SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.DEEP_CORE.get()))
                .thenWaitUntil(() -> assertWall(helper, SmelteryCore.DEEP, kept))
                .thenSucceed();
    }

    /** Plain or not, stairs and slabs are refused in a smeltery wall and floor, and a core next to them paints none. */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void stairsAndSlabsAreNoWallInAnyLook(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 2);
        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.NETHER_CORE.get());
        SmelteryControllerBlockEntity core = helper.getBlockEntity(SmelteryGameTests.CORE_POS, SmelteryControllerBlockEntity.class);
        helper.assertTrue(core.isFormed(), "the smeltery must form: " + core.lastResult().getString());
        BlockState stairs = ForgeweaveBlocks.SEARED_STAIRS_BRICKS.get().defaultBlockState();
        BlockState slab = ForgeweaveBlocks.SEARED_SLAB_BRICKS.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE);
        for (BlockState trim : List.of(stairs, slab)) {
            for (SearedLook look : SearedTier.TRIM_LOOK.getPossibleValues()) {
                for (BlockPos pos : List.of(new BlockPos(2, 2, 4), new BlockPos(2, 1, 2))) {
                    helper.setBlock(pos, trim.setValue(SearedTier.TRIM_LOOK, look));
                    core.updateStructure();
                    helper.assertFalse(core.isFormed(), trim.getBlock() + " in the look " + look + " must be no wall or floor");
                    helper.setBlock(pos, ForgeweaveBlocks.SEARED_BRICKS.get());
                }
            }
        }
        // On the rim of the wall, right above blocks the core does paint.
        BlockPos rim = new BlockPos(2, 4, 4);
        helper.setBlock(rim, stairs);
        core.updateStructure();
        helper.assertTrue(core.isFormed(), "the smeltery must form again: " + core.lastResult().getString());
        helper.startSequence()
                .thenWaitUntil(() -> assertWall(helper, SmelteryCore.NETHER, Map.of()))
                .thenExecute(() -> helper.assertValueEqual(helper.getBlockState(rim), stairs, "stairs on the rim"))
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

    /**
     * The property kept its name and its first four values, so a wall saved before looks loads as it was, and
     * so do stairs and slabs, which had no such property: every state of theirs is checked.
     */
    @GameTest(template = "empty")
    public static void blocksFromAnOlderWorldLoadUnchanged(GameTestHelper helper) {
        HolderGetter<Block> lookup = helper.getLevel().holderLookup(Registries.BLOCK);
        for (Item item : blocks()) {
            for (BlockState state : ((BlockItem) item).getBlock().getStateDefinition().getPossibleStates()) {
                if (lookOf(state).kept()) {
                    continue;
                }
                CompoundTag saved = NbtUtils.writeBlockState(state);
                if (isTrim(item)) {
                    saved.getCompound(StateHolder.PROPERTIES_TAG).orElseThrow().remove("tier");
                }
                helper.assertValueEqual(NbtUtils.readBlockState(lookup, saved), state, "loaded from " + saved);
                saved.getCompound(StateHolder.PROPERTIES_TAG).orElseThrow().remove("tier");
                helper.assertValueEqual(lookOf(NbtUtils.readBlockState(lookup, saved)), SearedLook.STANDARD, item + " from before tiers");
            }
        }
        helper.succeed();
    }

    // -------------------------------------------------------------------------------- the option

    /** {@code searedLooks} off, as in the classic preset: no new looks, and the old ones stay until grout takes them off. */
    @GameTest(template = "smeltery")
    public static void switchedOffNoLookIsCraftedAndTheOldOnesStay(GameTestHelper helper) {
        ItemStack bricks = new ItemStack(ForgeweaveItems.SEARED_BRICKS.get());
        ItemStack kept = SearedLook.KEPT_NETHER.on(bricks.copy());
        ForgeweaveConfig.SEARED_LOOKS.set(false);
        try {
            for (Item material : materials().values()) {
                assertNoLook(helper, material + " with the option off", bricks, new ItemStack(material));
            }
            Set<String> hidden = RecipeViewerContent.disabledCrafting(
                    helper.getLevel().recipeAccess().recipeMap().byType(RecipeType.CRAFTING)).stream()
                    .map(holder -> holder.id().identifier().getPath()).collect(Collectors.toSet());
            helper.assertTrue(ItemStack.matches(craft(helper, List.of(kept, new ItemStack(ForgeweaveItems.GROUT.get()))), bricks),
                    "Grout must still take a look off");
            helper.assertValueEqual(hidden, Stream.concat(SearedLook.KEPT.stream().map(SearedLook::art), Stream.of("off"))
                            .map(name -> "seared_look_" + name).collect(Collectors.toSet()),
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
        return helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(match -> match.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    private static void assertNoLook(GameTestHelper helper, String what, ItemStack... items) {
        ItemStack made = craft(helper, List.of(items));
        helper.assertTrue(SearedLook.of(made) == null, what + " must not craft into " + made);
    }

    private static List<ItemStack> cuts(GameTestHelper helper, ItemStack from) {
        SingleRecipeInput input = new SingleRecipeInput(from);
        return helper.getLevel().recipeAccess().recipeMap().getRecipesFor(RecipeType.STONECUTTING, input, helper.getLevel())
                .map(match -> match.value().assemble(input)).toList();
    }

    private static void place(GameTestHelper helper, BlockPos at, ItemStack stack) {
        ((BlockItem) stack.getItem()).place(new BlockPlaceContext(helper.makeMockPlayer(GameType.SURVIVAL),
                InteractionHand.MAIN_HAND, stack, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
    }

    private static ItemStack drop(GameTestHelper helper, BlockPos at, BlockState state) {
        List<ItemStack> drops = Block.getDrops(state, helper.getLevel(), at, helper.getLevel().getBlockEntity(at), null,
                ItemStack.EMPTY);
        helper.assertValueEqual(drops.size(), 1, "drops of " + state);
        return drops.get(0);
    }

    private static ItemStack picked(GameTestHelper helper, BlockPos at, BlockState state) {
        return state.getCloneItemStack(helper.getLevel(), at, false);
    }

    /** A broken tank says it is empty, which its plain item does not. */
    private static ItemStack withoutLookAndFluid(ItemStack stack) {
        ItemStack plain = stack.copy();
        plain.remove(DataComponents.BLOCK_STATE);
        plain.remove(ForgeweaveDataComponents.FLUID_CONTENT.get());
        return plain;
    }
}
