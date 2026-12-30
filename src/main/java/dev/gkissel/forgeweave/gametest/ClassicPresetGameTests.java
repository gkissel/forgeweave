package dev.gkissel.forgeweave.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.config.ForgeweaveConfigCondition;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolLevel;
import dev.gkissel.forgeweave.tool.ToolLeveling;
import dev.gkissel.forgeweave.worldgen.TrackBOrePlacement;

/**
 * Issue #1336: {@code general.classic} in a running world. {@code ClassicPresetTest} pins which
 * toggles the preset forces off; these pin what that does in game. Each test flips the preset on,
 * checks a family Tinkers' Construct 2 never had is off and one it had still works, then flips it
 * back and checks the first family returns with no reload. Synchronous throughout, for {@code
 * ContentFamilyGameTests}' reason: a config value is global and GameTests in one batch tick
 * concurrently.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ClassicPresetGameTests {

    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final ResourceLocation HASTE = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "haste");

    /** Armor stops assembling under classic while a pickaxe still does, and armor comes back when it is off. */
    @GameTest(template = "empty")
    public static void classicRefusesArmorButStillBuildsAPickaxe(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, ForgeweaveBlocks.TOOL_STATION.get());
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(POS);
        ToolAssemblyRecipes.Entry helmet = ToolAssembly.entryOf(ToolConstants.HELMET);
        for (int i = 0; i < helmet.slotCount(); i++) {
            blockEntity.container().setItem(i, ToolAssembly.part(helmet.part(i), "iron"));
        }
        ToolStationMenu menu = ToolAssembly.menu(helper, player, POS, blockEntity);

        boolean original = ForgeweaveConfig.CLASSIC.get();
        ForgeweaveConfig.CLASSIC.set(true);
        try {
            menu.broadcastChanges();
            helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                    "classic must build no helmet, got " + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());
            helper.assertTrue(menu.rejection() != null, "and the station must say why");
            helper.assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.ARMOR_HELMET.get()),
                    "classic must take the helmet out of the creative tab and the recipe viewer");

            // A fresh station, since the helmet parts occupy this one.
            BlockPos pickaxePos = POS.east(2);
            helper.setBlock(pickaxePos, ForgeweaveBlocks.TOOL_STATION.get());
            ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pickaxePos, "iron", "wood", "wood");
            helper.assertTrue(ContentFamilies.itemEnabled(pickaxe.getItem()),
                    "classic must leave the pickaxe obtainable");

            ForgeweaveConfig.CLASSIC.set(false);
            menu.broadcastChanges();
            helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().is(ForgeweaveItems.ARMOR_HELMET.get()),
                    "turning classic off must build the helmet again, got "
                            + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());
        } finally {
            ForgeweaveConfig.CLASSIC.set(original);
        }
        helper.succeed();
    }

    /**
     * Under classic a tool gains no XP but modifiers still apply, and a tool's earned level survives
     * the preset: nothing in an inventory is rewritten while it is on.
     */
    @GameTest(template = "empty")
    public static void classicStopsLevelingButKeepsModifiersAndEarnedLevels(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, ForgeweaveBlocks.TOOL_STATION.get());
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, POS, "iron", "wood", "wood");
        pickaxe.set(ForgeweaveDataComponents.TOOL_LEVEL.get(), new ToolLevel(1, 0, 1));
        ToolLevel earned = ToolLevel.of(pickaxe);
        // Inventory#add moves a tool by emptying the stack it is given, so keep a copy in the pack.
        ItemStack carried = pickaxe.copy();
        player.getInventory().add(carried);
        int slot = player.getInventory().findSlotMatchingItem(pickaxe);

        boolean original = ForgeweaveConfig.CLASSIC.get();
        ForgeweaveConfig.CLASSIC.set(true);
        try {
            helper.assertFalse(ToolLeveling.addXp(pickaxe, 1_000_000, null), "classic must cross no level");
            helper.assertTrue(ToolLevel.of(pickaxe).equals(earned), "and must leave the level untouched");

            player.getInventory().tick();
            ItemStack inSlot = player.getInventory().getItem(slot);
            helper.assertTrue(inSlot.is(pickaxe.getItem()) && ToolLevel.of(inSlot).equals(earned),
                    "an inventory tick under classic must keep the tool and its earned level");

            ItemStack hasted = ModifierGameTests.applyReagent(helper, player, POS, pickaxe.copy(),
                    new ItemStack(Items.REDSTONE, 1));
            helper.assertTrue(ForgeweaveModifiers.entry(hasted, HASTE) != null,
                    "classic must still apply a plain modifier");

            ForgeweaveConfig.CLASSIC.set(false);
            helper.assertTrue(ToolLeveling.addXp(pickaxe, 1_000_000, null),
                    "turning classic off must let the tool level again");
        } finally {
            ForgeweaveConfig.CLASSIC.set(original);
        }
        helper.succeed();
    }

    /**
     * Armor a player already wears is left alone when classic goes on mid-game: it stays equipped and
     * its traits keep working, since classic only stops new pieces being built.
     */
    @GameTest(template = "empty")
    public static void classicLeavesWornArmorEquippedAndWorking(GameTestHelper helper) {
        DamageSource wither = helper.getLevel().damageSources().wither();
        float plain = TraitPairingGameTests.lost(TraitPairingGameTests.wearing(helper), wither, 10.0F);
        Player warded = TraitPairingGameTests.wearing(helper, "magic_protection");
        ItemStack chestplate = warded.getItemBySlot(EquipmentSlot.CHEST).copy();

        boolean original = ForgeweaveConfig.CLASSIC.get();
        ForgeweaveConfig.CLASSIC.set(true);
        try {
            warded.tick();
            helper.assertTrue(ItemStack.isSameItemSameComponents(warded.getItemBySlot(EquipmentSlot.CHEST), chestplate),
                    "classic must leave a worn chestplate in place, got " + warded.getItemBySlot(EquipmentSlot.CHEST));
            float lost = TraitPairingGameTests.lost(warded, wither, 10.0F);
            helper.assertTrue(lost < plain,
                    "a worn magic_protection piece must still soften a magic blow under classic, " + lost + " against " + plain);
        } finally {
            ForgeweaveConfig.CLASSIC.set(original);
        }
        helper.succeed();
    }

    /**
     * The Modifier Worktable, borderless glass and the clear glass panes go under classic; ordinary clear glass, the Drying
     * Rack and Embossing, which 1.12 had, stay. Both return once it is off.
     */
    @GameTest(template = "empty")
    public static void classicHidesTheWorktableAndBorderlessGlassButKeepsEmbossing(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        boolean original = ForgeweaveConfig.CLASSIC.get();
        ForgeweaveConfig.CLASSIC.set(true);
        try {
            helper.assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.MODIFIER_WORKTABLE.get())
                            || ContentFamilies.itemEnabled(ForgeweaveItems.BORDERLESS_CLEAR_GLASS.get())
                            || ContentFamilies.itemEnabled(ForgeweaveItems.GLINTING_BORDERLESS_CLEAR_GLASS.get())
                            || ContentFamilies.itemEnabled(ForgeweaveItems.CLEAR_GLASS_PANE.get()),
                    "classic must hide the Modifier Worktable, borderless glass and glass panes");
            helper.assertTrue(ContentFamilies.itemEnabled(ForgeweaveItems.CLEAR_GLASS.get())
                            && ContentFamilies.itemEnabled(ForgeweaveItems.DRYING_RACK.get()),
                    "classic must keep clear glass and the Drying Rack");
            helper.assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.TOOL_KUNAI.get())
                    || ContentFamilies.itemEnabled(ForgeweaveItems.TOOL_FRANCISCA.get()), "classic must hide the kunai and the throwing axe");
            helper.assertTrue(ContentFamilies.itemEnabled(ForgeweaveItems.TOOL_SHURIKEN.get()), "classic must keep the shuriken");
            RecipeViewerContent content = RecipeViewerContent.build(registries);
            helper.assertTrue(content.worktable().isEmpty(), "classic must list no worktable recipe");
            helper.assertFalse(content.embossing().isEmpty(), "classic must keep embossing");

            ForgeweaveConfig.CLASSIC.set(false);
            helper.assertTrue(ContentFamilies.itemEnabled(ForgeweaveItems.MODIFIER_WORKTABLE.get())
                            && ContentFamilies.itemEnabled(ForgeweaveItems.BORDERLESS_CLEAR_GLASS.get())
                            && !RecipeViewerContent.build(registries).worktable().isEmpty(),
                    "turning classic off must bring both back");
        } finally {
            ForgeweaveConfig.CLASSIC.set(original);
        }
        helper.succeed();
    }

    /** Track B ore features place nothing under classic and place again once it is off. */
    @GameTest(template = "empty")
    public static void classicStopsTrackBOres(GameTestHelper helper) {
        TrackBOrePlacement placement = new TrackBOrePlacement(5);
        boolean original = ForgeweaveConfig.CLASSIC.get();
        ForgeweaveConfig.CLASSIC.set(true);
        try {
            helper.assertValueEqual((int) placement.getPositions(null, null, BlockPos.ZERO).count(), 0,
                    "Track B positions under classic");
            ForgeweaveConfig.CLASSIC.set(false);
            helper.assertValueEqual((int) placement.getPositions(null, null, BlockPos.ZERO).count(), 5,
                    "Track B positions once classic is off");
        } finally {
            ForgeweaveConfig.CLASSIC.set(original);
        }
        helper.succeed();
    }

    /** A placed energized tank goes dormant under classic, keeps its buffer, and heats again once it is off. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void classicLeavesAnEnergizedTankDormant(GameTestHelper helper) {
        SmelteryControllerBlockEntity core = EnergizedTankGameTests.energizedSmeltery(helper, Fluids.LAVA,
                EnergizedTankGameTests.FULL);
        EnergizedTankGameTests.tank(helper, EnergizedTankGameTests.TANK_A).toggleOverdrive();
        helper.assertValueEqual(core.currentTemperature(), EnergizedTankGameTests.LAVA_TEMPERATURE,
                "the tank heats the smeltery before classic, or this test proves nothing");

        boolean original = ForgeweaveConfig.CLASSIC.get();
        ForgeweaveConfig.CLASSIC.set(true);
        try {
            helper.assertValueEqual(core.currentTemperature(), 0, "a tank under classic must give no heat");
            helper.assertValueEqual(EnergizedTankGameTests.tank(helper, EnergizedTankGameTests.TANK_A)
                    .buffer().getEnergyStored(), EnergizedTankGameTests.FULL, "and must keep its buffer");
            ForgeweaveConfig.CLASSIC.set(false);
            helper.assertValueEqual(core.currentTemperature(), EnergizedTankGameTests.LAVA_TEMPERATURE,
                    "turning classic off must restore the heat with no reload");
        } finally {
            ForgeweaveConfig.CLASSIC.set(original);
        }
        helper.succeed();
    }

    /**
     * Every compat recipe condition answers false under classic once the spec is loaded, which is
     * the path a {@code /reload} takes, and true again once it is off.
     */
    @GameTest(template = "empty")
    public static void classicTurnsOffEveryCompatRecipeConditionOnReload(GameTestHelper helper) {
        String[] toggles = {"createRecipes", "immersiveEngineeringRecipes", "enderIoRecipes", "powahHeatSources",
                "elementariumMaterials", "mekanismModules"};
        boolean original = ForgeweaveConfig.CLASSIC.get();
        ForgeweaveConfig.CLASSIC.set(true);
        try {
            for (String toggle : toggles) {
                helper.assertFalse(new ForgeweaveConfigCondition(toggle).test(ICondition.IContext.EMPTY),
                        toggle + " must not resolve under classic");
            }
            ForgeweaveConfig.CLASSIC.set(false);
            for (String toggle : toggles) {
                helper.assertTrue(new ForgeweaveConfigCondition(toggle).test(ICondition.IContext.EMPTY),
                        toggle + " must resolve again once classic is off");
            }
        } finally {
            ForgeweaveConfig.CLASSIC.set(original);
        }
        helper.succeed();
    }
}
