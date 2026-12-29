package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.PartBuilderBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.tool.ToolMaterials;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.menu.PartBuilderMenu;
import dev.gkissel.forgeweave.menu.PartBuilderRecipes;
import dev.gkissel.forgeweave.menu.StationMenu;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;
import dev.gkissel.forgeweave.worldgen.TrackBOrePlacement;

/**
 * Issue #1336's two material groups at every place that makes something of a material: with a group
 * off, the station refuses and says why, and what already exists still works. Each test moves one
 * toggle over a loadout that stays put, so nothing but the config can explain the difference, and
 * runs start to finish in one method for {@code ContentFamilyGameTests}' reason (a config value is
 * global and GameTests in a batch tick together).
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class MaterialToggleGameTests {

    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final BlockPos OTHER = new BlockPos(3, 1, 1);
    private static final String DISABLED = "gui.forgeweave.tool_station.material_disabled";

    /** Runs {@code body} with {@code option} at {@code value} and puts the old value back. */
    private static void with(ModConfigSpec.BooleanValue option, boolean value, Runnable body) {
        boolean original = option.get();
        option.set(value);
        try {
            body.run();
        } finally {
            option.set(original);
        }
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static ItemStack item(String path) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id(path)).orElseThrow());
    }

    private static Fluid fluid(String path) {
        return BuiltInRegistries.FLUID.getOptional(id(path)).orElseThrow();
    }

    private static ItemStack output(ToolStationMenu menu) {
        menu.broadcastChanges();
        return menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem();
    }

    private static void assertRefused(GameTestHelper helper, ToolStationMenu menu, String what) {
        helper.assertTrue(output(menu).isEmpty(), what + " must make nothing, got " + output(menu));
        assertSaysDisabled(helper, menu.rejection(), what);
    }

    private static void assertSaysDisabled(GameTestHelper helper, StationMenu.Rejection rejection, String what) {
        helper.assertTrue(rejection != null && !rejection.warning()
                        && rejection.message().getContents() instanceof TranslatableContents text
                        && text.getKey().equals(DISABLED),
                what + " must say the material is disabled, got " + rejection);
    }

    /** A Tool Station at {@code pos} holding {@code stacks} from the head slot on. */
    private static ToolStationMenu station(GameTestHelper helper, Player player, BlockPos pos, ItemStack... stacks) {
        helper.setBlock(pos, ForgeweaveBlocks.TOOL_STATION.get());
        ToolStationBlockEntity station = helper.getBlockEntity(pos, ToolStationBlockEntity.class);
        for (int i = 0; i < stacks.length; i++) {
            station.container().setItem(i, stacks[i]);
        }
        return ToolAssembly.menu(helper, player, pos, station);
    }

    /** The Part Builder makes no amethyst part and says why; the same bench still takes cobblestone. */
    @GameTest(template = "empty")
    public static void thePartBuilderRefusesASwitchedOffMaterial(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, ForgeweaveBlocks.PART_BUILDER.get());
        PartBuilderBlockEntity builder = helper.getBlockEntity(POS, PartBuilderBlockEntity.class);
        PartBuilderMenu menu = new PartBuilderMenu(0, player.getInventory(), builder.container(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(POS)), builder.findSideInventory());
        builder.container().setItem(PartBuilderMenu.PATTERN_SLOT,
                new ItemStack(ForgeweaveItems.PATTERN_PICKAXE_HEAD.get()));
        builder.container().setItem(PartBuilderMenu.MATERIAL_SLOT, new ItemStack(Items.AMETHYST_SHARD, 16));
        menu.broadcastChanges();
        helper.assertTrue(menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem().is(ForgeweaveItems.PART_PICKAXE_HEAD.get()),
                "with the group on, amethyst must make a pickaxe head, or this test proves nothing");

        for (ModConfigSpec.BooleanValue option : List.of(ForgeweaveConfig.MODERN_MATERIALS, ForgeweaveConfig.CLASSIC)) {
            with(option, option == ForgeweaveConfig.CLASSIC, () -> {
                menu.broadcastChanges();
                helper.assertTrue(menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem().isEmpty(),
                        "with the group off, amethyst must make nothing");
                assertSaysDisabled(helper, PartBuilderRecipes.rejection(
                        helper.getLevel().registryAccess(), menu.getSlot(PartBuilderMenu.PATTERN_SLOT).getItem(),
                        menu.getSlot(PartBuilderMenu.MATERIAL_SLOT).getItem(), ItemStack.EMPTY, ItemStack.EMPTY)
                        .orElse(null), "the Part Builder");

                builder.container().setItem(PartBuilderMenu.MATERIAL_SLOT, new ItemStack(Items.COBBLESTONE, 16));
                menu.broadcastChanges();
                helper.assertTrue(menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem()
                        .is(ForgeweaveItems.PART_PICKAXE_HEAD.get()), "stone is in no group and must still carve");
                builder.container().setItem(PartBuilderMenu.MATERIAL_SLOT, new ItemStack(Items.AMETHYST_SHARD, 16));
            });
        }

        menu.broadcastChanges();
        helper.assertFalse(menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "turning the group back on must restore amethyst with no reload");
        helper.succeed();
    }

    /** Netherite is only ever cast, and with its group off it can't be cast either: the bench says it is off. */
    @GameTest(template = "empty")
    public static void thePartBuilderSaysACastMaterialIsSwitchedOff(GameTestHelper helper) {
        ItemStack pattern = new ItemStack(ForgeweaveItems.PATTERN_PICKAXE_HEAD.get());
        ItemStack netherite = new ItemStack(Items.NETHERITE_INGOT, 2);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 2);
        assertSaysCast(helper, pattern, netherite, "netherite with its group on");
        for (ModConfigSpec.BooleanValue option : List.of(ForgeweaveConfig.MODERN_MATERIALS, ForgeweaveConfig.CLASSIC)) {
            with(option, option == ForgeweaveConfig.CLASSIC, () -> {
                for (int slot = 0; slot < 2; slot++) {
                    assertSaysDisabled(helper, PartBuilderRecipes.rejection(helper.getLevel().registryAccess(), pattern,
                            slot == 0 ? netherite : ItemStack.EMPTY, slot == 1 ? netherite : ItemStack.EMPTY, ItemStack.EMPTY)
                            .orElse(null), "the Part Builder with netherite in slot " + slot);
                }
                assertSaysCast(helper, pattern, iron, "iron, which is in no group");
            });
        }
        helper.succeed();
    }

    private static void assertSaysCast(GameTestHelper helper, ItemStack pattern, ItemStack material, String what) {
        StationMenu.Rejection said = PartBuilderRecipes.rejection(helper.getLevel().registryAccess(), pattern, material,
                ItemStack.EMPTY, ItemStack.EMPTY).orElse(null);
        helper.assertTrue(said != null && said.message().getContents() instanceof TranslatableContents t
                && t.getKey().equals("gui.forgeweave.part_builder.cast_material"), what + " must be sent to the Casting Table, got " + said);
    }

    /** Each toggle stops assembly out of its own group alone, and classic stops both. */
    @GameTest(template = "empty")
    public static void theToolStationRefusesPartsOfASwitchedOffGroupAndNoOther(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ToolStationMenu modern = station(helper, player, POS,
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "rose_gold"),
                ToolAssembly.part(ForgeweaveItems.PART_TOOL_BINDING.get(), "wood"),
                ToolAssembly.part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "wood"));
        // The gated part is not the head here: any one part of the group is enough.
        ToolStationMenu trackB = station(helper, player, OTHER,
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron"),
                ToolAssembly.part(ForgeweaveItems.PART_TOOL_BINDING.get(), "wood"),
                ToolAssembly.part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "murkiron"));
        helper.assertTrue(!output(modern).isEmpty() && !output(trackB).isEmpty(),
                "both loadouts must build with the groups on, or this test proves nothing");

        with(ForgeweaveConfig.MODERN_MATERIALS, false, () -> {
            assertRefused(helper, modern, "a rose gold head with modernMaterials off");
            helper.assertFalse(output(trackB).isEmpty(), "modernMaterials must leave Track B alone");
        });
        with(ForgeweaveConfig.TRACK_B_MATERIALS, false, () -> {
            assertRefused(helper, trackB, "a murkiron handle with trackBMaterials off");
            helper.assertFalse(output(modern).isEmpty(), "trackBMaterials must leave the modern materials alone");
        });
        with(ForgeweaveConfig.CLASSIC, true, () -> {
            assertRefused(helper, modern, "a rose gold head under classic");
            assertRefused(helper, trackB, "a murkiron handle under classic");
        });

        helper.assertTrue(!output(modern).isEmpty() && !output(trackB).isEmpty(),
                "turning everything back on must restore both with no reload");
        helper.succeed();
    }

    /** A part of a switched-off material cannot be swapped in, but one already on a tool can be swapped out. */
    @GameTest(template = "empty")
    public static void partExchangeRefusesTheSwitchedOffPartOnlyOnItsWayIn(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack iron = ToolAssembly.pickaxe(helper, player, POS, "iron", "wood", "wood");
        ItemStack hepatizon = ToolAssembly.pickaxe(helper, player, POS, "hepatizon", "wood", "wood");
        ToolStationMenu into = station(helper, player, POS, iron,
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "hepatizon"), ItemStack.EMPTY);
        ToolStationMenu out = station(helper, player, OTHER, hepatizon,
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron"), ItemStack.EMPTY);
        helper.assertFalse(output(into).isEmpty(), "the swap must work with the group on, or this test proves nothing");

        with(ForgeweaveConfig.MODERN_MATERIALS, false, () -> {
            assertRefused(helper, into, "swapping a hepatizon head in");
            ToolMaterials materials = output(out).get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
            helper.assertTrue(materials != null && materials.parts().get(0).equals(id("iron")),
                    "swapping the hepatizon head out must still work, got " + materials);
        });
        helper.assertFalse(output(into).isEmpty(), "turning the group back on must restore the swap");
        helper.succeed();
    }

    /** An existing tool of both groups keeps its stats under classic and its own metal still repairs it. */
    @GameTest(template = "empty")
    public static void anExistingToolKeepsItsStatsAndCanBeRepaired(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, POS, "murkiron", "rose_gold", "wood");
        ItemStack fresh = pickaxe.copy();
        pickaxe.setDamageValue(pickaxe.getMaxDamage() / 2);
        int worn = pickaxe.getDamageValue();

        with(ForgeweaveConfig.CLASSIC, true, () -> {
            ItemStack carried = pickaxe.copy();
            ToolAssemblyRecipes.refreshStats(helper.getLevel().registryAccess(), carried);
            helper.assertTrue(carried.getMaxDamage() == fresh.getMaxDamage()
                            && java.util.Objects.equals(carried.get(ForgeweaveDataComponents.TOOL_STATS.get()),
                                    fresh.get(ForgeweaveDataComponents.TOOL_STATS.get())),
                    "a refresh under classic must leave the tool's stats as they were");
            helper.assertTrue(carried.getHoverName().equals(fresh.getHoverName()), "and its name");
            helper.assertTrue(carried.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState()),
                    "and it must still mine");

            ToolStationMenu menu = station(helper, player, POS, carried, item("murkiron_ingot"), ItemStack.EMPTY);
            helper.assertTrue(output(menu).is(ForgeweaveItems.TOOL_PICKAXE.get())
                            && output(menu).getOrDefault(DataComponents.DAMAGE, 0) < worn,
                    "a murkiron ingot must still repair it, got " + output(menu));
        });
        helper.succeed();
    }

    /** Embossing and fortification refuse a donor part and a kit of a switched-off material. */
    @GameTest(template = "empty")
    public static void embossingAndFortificationRefuseASwitchedOffMaterial(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, POS, "stone", "wood", "wood");
        ToolStationMenu emboss = station(helper, player, POS, pickaxe.copy(),
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "amethyst_bronze"),
                new ItemStack(ForgeweaveItems.GREEN_SLIME_CRYSTAL.get()),
                new ItemStack(ForgeweaveItems.BLUE_SLIME_CRYSTAL.get()),
                new ItemStack(ForgeweaveItems.MAGMA_SLIME_CRYSTAL.get()), new ItemStack(Items.GOLD_BLOCK));
        ToolStationMenu fortify = station(helper, player, OTHER, pickaxe.copy(),
                ToolAssembly.part(ForgeweaveItems.PART_SHARPENING_KIT.get(), "duskspar"), new ItemStack(Items.FLINT));
        helper.assertTrue(!output(emboss).isEmpty() && !output(fortify).isEmpty(),
                "both must work with the groups on, or this test proves nothing");

        with(ForgeweaveConfig.MODERN_MATERIALS, false, () -> assertRefused(helper, emboss, "embossing"));
        with(ForgeweaveConfig.TRACK_B_MATERIALS, false, () -> assertRefused(helper, fortify, "fortification"));
        helper.assertTrue(!output(emboss).isEmpty() && !output(fortify).isEmpty(),
                "turning the groups back on must restore both");
        helper.succeed();
    }

    /**
     * No pour makes a switched-off metal or part. A part that already exists may still shape a cast, a
     * bucket still empties a tank, and what 1.12 poured still pours, molten seared stone and emerald
     * among it.
     */
    @GameTest(template = "empty")
    public static void castingRefusesSwitchedOffMetals(GameTestHelper helper) {
        ItemStack ingotCast = new ItemStack(ForgeweaveItems.CAST_INGOT.get());
        ItemStack headCast = new ItemStack(ForgeweaveItems.CAST_PICKAXE_HEAD.get());
        List<ItemStack> formCasts = List.of(new ItemStack(ForgeweaveItems.CAST_PLATE.get()), item("clay_cast_plate"),
                new ItemStack(ForgeweaveItems.CAST_GEAR.get()), item("clay_cast_gear"));
        ItemStack woodHandle = ToolAssembly.part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "wood");
        ItemStack roseGoldHead = ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "rose_gold");
        Runnable everything = () -> {
            for (String metal : List.of("rose_gold", "murkiron")) {
                helper.assertTrue(pours(helper, ingotCast, "molten_" + metal) && pours(helper, headCast, "molten_" + metal),
                        metal + " must pour while its group is on");
                formCasts.forEach(cast -> helper.assertTrue(pours(helper, cast, "molten_" + metal),
                        metal + " must pour through " + cast + " while its group is on"));
            }
            helper.assertTrue(pours(helper, woodHandle, "molten_obsidian"), "nahuatl must cast while its group is on");
        };
        everything.run();

        with(ForgeweaveConfig.CLASSIC, true, () -> {
            for (String metal : List.of("rose_gold", "murkiron", "netherite")) {
                helper.assertFalse(pours(helper, ingotCast, "molten_" + metal), metal + " must pour no ingot");
                helper.assertFalse(pours(helper, headCast, "molten_" + metal), metal + " must pour no pickaxe head");
                formCasts.forEach(cast -> helper.assertFalse(pours(helper, cast, "molten_" + metal),
                        metal + " must pour nothing through " + cast));
                helper.assertTrue(pours(helper, new ItemStack(Items.BUCKET), "molten_" + metal),
                        "a bucket must still take the " + metal + " out of a tank");
            }
            helper.assertFalse(pours(helper, woodHandle, "molten_obsidian"),
                    "obsidian over a wood part is how nahuatl is made and must do nothing");
            helper.assertTrue(pours(helper, roseGoldHead, "molten_gold"),
                    "a rose gold head that already exists may still shape a gold cast");
            helper.assertTrue(pours(helper, ingotCast, "molten_iron") && pours(helper, ingotCast, "molten_seared_stone"),
                    "iron ingots and seared bricks must still pour");
            formCasts.forEach(cast -> helper.assertTrue(pours(helper, cast, "molten_steel"),
                    "steel must still pour through " + cast));
            helper.assertTrue(pours(helper, new ItemStack(ForgeweaveItems.CAST_GEM.get()), "molten_emerald"),
                    "and so must an emerald, which 1.12 cast too");
        });
        everything.run();
        helper.succeed();
    }

    private static boolean pours(GameTestHelper helper, ItemStack held, String fluid) {
        return CastingRecipe.find(helper.getLevel().registryAccess().lookupOrThrow(CastingRecipe.REGISTRY),
                CastingRecipe.Station.TABLE, held, fluid(fluid)) != null;
    }

    /** Ore, ingot, form and part of a switched-off metal melt into nothing; cobblestone still melts. */
    @GameTest(template = "empty")
    public static void meltingRefusesSwitchedOffMetals(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        List<ItemStack> gated = List.of(item("murkiron_ore"), item("murkiron_ingot"), item("murkiron_gear"),
                item("rose_gold_ingot"), new ItemStack(Items.AMETHYST_SHARD), new ItemStack(Items.NETHERITE_INGOT),
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "hepatizon"));
        List<ItemStack> kept = List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.COBBLESTONE),
                new ItemStack(Items.EMERALD), item("cobalt_ingot"),
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron"));
        gated.forEach(stack -> helper.assertTrue(MeltingRecipe.find(registries, stack).isPresent(),
                stack + " must melt with the groups on, or this test proves nothing"));

        with(ForgeweaveConfig.CLASSIC, true, () -> {
            gated.forEach(stack -> helper.assertTrue(MeltingRecipe.find(registries, stack).isEmpty(),
                    stack + " must not melt under classic"));
            kept.forEach(stack -> helper.assertTrue(MeltingRecipe.find(registries, stack).isPresent(),
                    stack + " must still melt under classic"));
        });
        gated.forEach(stack -> helper.assertTrue(MeltingRecipe.find(registries, stack).isPresent(),
                stack + " must melt again once classic is off"));
        helper.succeed();
    }

    /**
     * Copper and amethyst stay apart under classic and mix at the next tank change once it is off.
     * Knightslime, a 1.12 alloy that takes the seared stone fluid, still forms: the fluid shares its
     * name with a switched-off material and must not go with it.
     */
    @GameTest(template = "smeltery")
    public static void alloyingRefusesSwitchedOffMetalsButKeepsKnightslime(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 1, 1, 2);
        SmelteryControllerBlockEntity core =
                helper.getBlockEntity(SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.STANDARD_CORE.get()), SmelteryControllerBlockEntity.class);
        helper.assertTrue(core.isFormed(), "expected the test smeltery to form: " + core.lastResult().getString());

        with(ForgeweaveConfig.CLASSIC, true, () -> {
            fill(core, "molten_copper", 90);
            fill(core, "molten_amethyst", 100);
            helper.assertValueEqual(core.tank().fluids().size(), 2, "separate fluids under classic");
        });
        fill(core, "molten_copper", 90);
        helper.assertTrue(core.tank().fluids().stream()
                        .anyMatch(held -> held.getFluid() == ForgeweaveFluids.AMETHYST_BRONZE.still().get()),
                "amethyst bronze must form once classic is off, the tank holds " + core.tank().fluids());

        core.tank().fluids().stream().map(FluidStack::copy).toList()
                .forEach(held -> core.tank().drain(held, IFluidHandler.FluidAction.EXECUTE));
        with(ForgeweaveConfig.CLASSIC, true, () -> {
            fill(core, "molten_iron", 72);
            fill(core, "purple_slime", 125);
            fill(core, "molten_seared_stone", 144);
            helper.assertTrue(core.tank().getFluid().getFluid() == ForgeweaveFluids.KNIGHTSLIME.still().get(),
                    "knightslime must still form under classic, the tank holds " + core.tank().fluids());
        });
        helper.succeed();
    }

    private static void fill(SmelteryControllerBlockEntity core, String fluid, int amount) {
        core.tank().fill(new FluidStack(fluid(fluid), amount), IFluidHandler.FluidAction.EXECUTE);
    }

    /** The crafting table makes no block, ingot or plate of a switched-off metal and still makes cobalt's. */
    @GameTest(template = "empty")
    public static void craftingRefusesSwitchedOffMetals(GameTestHelper helper) {
        helper.assertTrue(crafts(helper, 9, "murkiron_ingot").is(item("murkiron_block").getItem())
                && crafts(helper, 1, "rose_gold_block").is(item("rose_gold_ingot").getItem()),
                "both must craft with the groups on, or this test proves nothing");
        with(ForgeweaveConfig.CLASSIC, true, () -> {
            helper.assertTrue(crafts(helper, 9, "murkiron_ingot").isEmpty(), "a murkiron block must not craft");
            helper.assertTrue(crafts(helper, 1, "rose_gold_block").isEmpty(), "nor rose gold ingots");
            helper.assertTrue(crafts(helper, 9, "cobalt_ingot").is(item("cobalt_block").getItem()),
                    "a cobalt block must still craft");
        });
        helper.succeed();
    }

    private static ItemStack crafts(GameTestHelper helper, int count, String item) {
        int side = count == 1 ? 1 : 3;
        List<ItemStack> grid = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            grid.add(item(item));
        }
        CraftingInput input = CraftingInput.of(side, side, grid);
        return helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(holder -> holder.value().assemble(input))
                .orElse(ItemStack.EMPTY);
    }

    /**
     * Neither group shows up in the creative tabs, any recipe viewer list or the Tool Planner under
     * classic, and the materials 1.12 had all still do.
     */
    @GameTest(template = "empty")
    public static void classicHidesBothGroupsFromTheListings(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        ToolAssemblyRecipes.Entry pickaxe = ToolAssembly.entryFor(ForgeweaveItems.TOOL_PICKAXE.get());
        Blueprint plan = new Blueprint(id("pickaxe"), List.of(id("rose_gold"), id("wood"), id("wood")));
        helper.assertTrue(listed(registries).stream().anyMatch(MaterialToggleGameTests::isGated),
                "with the groups on the tabs must list them, or this test proves nothing");
        int before = RecipeViewerContent.build(registries).recipeCount();

        with(ForgeweaveConfig.CLASSIC, true, () -> {
            List<ItemStack> tabs = listed(registries);
            helper.assertTrue(tabs.stream().noneMatch(MaterialToggleGameTests::isGated), "classic tabs still list "
                    + tabs.stream().filter(MaterialToggleGameTests::isGated).map(ItemStack::toString).toList());
            helper.assertTrue(tabs.stream().anyMatch(stack -> stack.is(ForgeweaveItems.INGOT_COBALT.get()))
                            && tabs.stream().anyMatch(stack -> id("cobalt").equals(stack.get(ForgeweaveDataComponents.MATERIAL.get()))),
                    "classic must keep cobalt and its parts");

            RecipeViewerContent content = RecipeViewerContent.build(registries);
            helper.assertTrue(content.recipeCount() < before, "the viewers must lose recipes");
            helper.assertTrue(content.partCrafting().stream().noneMatch(recipe -> isGated(recipe.result())),
                    "no part crafting recipe may make a gated part");
            helper.assertTrue(content.melting().stream().allMatch(recipe -> MaterialFamily.fluidEnabled(recipe.fluid()))
                            && content.alloying().stream().allMatch(recipe -> MaterialFamily.fluidEnabled(recipe.result().getFluid())),
                    "no melting or alloying recipe may give a gated fluid");
            helper.assertTrue(content.castingTable().stream().allMatch(recipe -> !isGated(recipe.result())
                            && recipe.displayFluids().stream().allMatch(MaterialFamily::fluidEnabled)),
                    "no casting recipe may show a gated result or fluid");
            helper.assertFalse(RecipeViewerContent.disabledFluids().isEmpty(), "the viewers must be told which fluids to drop");
            helper.assertFalse(RecipeViewerContent.disabledCrafting(
                    helper.getLevel().recipeAccess().recipeMap().byType(RecipeType.CRAFTING)).isEmpty(),
                    "and which crafting recipes");

            helper.assertTrue(Blueprint.materialsFor(registries, pickaxe, 0).stream().allMatch(MaterialFamily::materialEnabled)
                            && Blueprint.materialsFor(registries, pickaxe, 0).contains(id("cobalt")),
                    "the planner must offer the enabled materials only");
            try {
                Blueprint.decode(plan.encode(), Blueprint.ids(registries));
                helper.fail("a plan for a rose gold pickaxe must not open under classic");
            } catch (Blueprint.InvalidCode expected) {
                // the planner shows the reason and keeps the bookmark
            }
        });

        try {
            Blueprint.decode(plan.encode(), Blueprint.ids(registries));
        } catch (Blueprint.InvalidCode invalid) {
            helper.fail("the same plan must open again once classic is off: " + invalid.reason().getString());
        }
        helper.assertTrue(RecipeViewerContent.disabledFluids().isEmpty(), "nothing may be hidden with the groups on");
        helper.succeed();
    }

    private static boolean isGated(ItemStack stack) {
        Identifier material = stack.get(ForgeweaveDataComponents.MATERIAL.get());
        return MaterialFamily.ofItem(BuiltInRegistries.ITEM.getKey(stack.getItem())) != null
                || material != null && MaterialFamily.of(material) != null;
    }

    /** What the general and parts tabs hold right now, every part material listed. */
    private static List<ItemStack> listed(RegistryAccess registries) {
        CreativeModeTab.ItemDisplayParameters parameters =
                new CreativeModeTab.ItemDisplayParameters(FeatureFlags.VANILLA_SET, true, registries);
        List<ItemStack> stacks = new ArrayList<>();
        ForgeweaveCreativeTab.addGeneralItems(parameters, (stack, visibility) -> stacks.add(stack), false);
        ForgeweaveCreativeTab.addPartItems(parameters, (stack, visibility) -> stacks.add(stack), true);
        return stacks;
    }

    /** With one material per part listed, that one is never a switched-off material (amethyst sorts first). */
    @GameTest(template = "empty")
    public static void theSingleMaterialPartTabSkipsSwitchedOffMaterials(GameTestHelper helper) {
        CreativeModeTab.ItemDisplayParameters parameters = new CreativeModeTab.ItemDisplayParameters(
                FeatureFlags.VANILLA_SET, true, helper.getLevel().registryAccess());
        with(ForgeweaveConfig.CLASSIC, true, () -> {
            List<ItemStack> stacks = new ArrayList<>();
            ForgeweaveCreativeTab.addPartItems(parameters, (stack, visibility) -> stacks.add(stack), false);
            helper.assertTrue(stacks.stream().anyMatch(stack -> stack.is(ForgeweaveItems.PART_PICKAXE_HEAD.get())),
                    "the tab must still list a pickaxe head");
        });
        helper.succeed();
    }

    /** With the Track B materials off their ores place nothing, whatever genTrackBOres says. */
    @GameTest(template = "empty")
    public static void trackBOresStopWithTheirMaterials(GameTestHelper helper) {
        TrackBOrePlacement placement = new TrackBOrePlacement(5);
        helper.assertTrue(ForgeweaveConfig.GEN_TRACK_B_ORES.get(), "genTrackBOres must be on for this test");
        with(ForgeweaveConfig.TRACK_B_MATERIALS, false, () -> helper.assertValueEqual(
                (int) placement.getPositions(null, null, BlockPos.ZERO).count(), 0, "Track B positions"));
        with(ForgeweaveConfig.MODERN_MATERIALS, false, () -> helper.assertValueEqual(
                (int) placement.getPositions(null, null, BlockPos.ZERO).count(), 5, "Track B positions"));
        helper.succeed();
    }
}
