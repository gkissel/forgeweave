package dev.gkissel.forgeweave.gametest;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ModifierWorktableBlockEntity;
import dev.gkissel.forgeweave.block.PartBuilderBlockEntity;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.block.SlimeColour;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.menu.ModifierWorktableMenu;
import dev.gkissel.forgeweave.menu.PartBuilderMenu;
import dev.gkissel.forgeweave.menu.SmelteryMenu;
import dev.gkissel.forgeweave.menu.StationMenu;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.Worktable;
import dev.gkissel.forgeweave.recipe.GatedShapedRecipe;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.worldgen.SlimeIslandStructure;

/**
 * The content-family toggles ticket: each {@code content} config family switched off and back on,
 * proving the ticket's "unobtainable, never unregistered" contract at the surfaces a player touches
 * -- the Tool Station and Tool Forge, the Part Builder, the casting table, the smeltery and modifier
 * application -- plus the half that must <em>not</em> change: a tool of a switched-off family that
 * already exists still hits, and its repair tab is still there.
 *
 * <p>Every test here is synchronous for the reason {@code ClayCastGameTests} and
 * {@code StencilTableGameTests} already are: these mutate a global config value, and GameTests in
 * one batch tick concurrently, so each set/assert/restore has to complete inside a single method for
 * no other test to ever observe the flipped value.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ContentFamilyGameTests {

    private static final BlockPos POS = new BlockPos(1, 1, 1);

    /**
     * Melee weapons off: the Tool Station builds no broadsword and says why, and turning the family
     * back on restores it. The parts are loaded once and the toggle is the only thing that moves,
     * so nothing but the config can explain the difference.
     */
    @GameTest(template = "empty")
    public static void meleeWeaponsOffRefusesAssemblyAtTheStation(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ToolStationMenu menu = loadBroadswordParts(helper, player);

        menu.broadcastChanges();
        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().is(ForgeweaveItems.TOOL_BROADSWORD.get()),
                "with meleeWeapons on, the station must assemble a broadsword");

        ForgeweaveConfig.MELEE_WEAPONS.set(false);
        try {
            menu.broadcastChanges();
            helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                    "with meleeWeapons off, the station must assemble nothing, got "
                            + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());

            StationMenu.Rejection rejection = menu.rejection();
            helper.assertTrue(rejection != null && !rejection.warning(),
                    "a refused family must be explained as an error, got " + rejection);
        } finally {
            ForgeweaveConfig.MELEE_WEAPONS.set(true);
        }

        menu.broadcastChanges();
        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().is(ForgeweaveItems.TOOL_BROADSWORD.get()),
                "turning meleeWeapons back on must restore the assembly with no reload");
        helper.succeed();
    }

    /**
     * Harvest tools off, at the other block: the Tool Forge -- which assembles everything the Tool
     * Station does and the large tier besides (issue #152) -- still refuses a hammer. The forge is
     * the harder case of the two, since its own roster gate is the one that would otherwise let this
     * through.
     */
    @GameTest(template = "empty")
    public static void harvestToolsOffRefusesAssemblyAtTheForge(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, ForgeweaveBlocks.TOOL_FORGE.get());
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(POS, ToolStationBlockEntity.class);
        ToolAssemblyRecipes.Entry hammer = ToolAssembly.entryFor(ForgeweaveItems.TOOL_HAMMER.get());
        for (int i = 0; i < hammer.slotCount(); i++) {
            blockEntity.container().setItem(i, ToolAssembly.part(hammer.part(i), "iron"));
        }
        ToolStationMenu menu = ToolAssembly.menu(helper, player, POS, blockEntity);

        menu.broadcastChanges();
        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().is(ForgeweaveItems.TOOL_HAMMER.get()),
                "with harvestTools on, the Tool Forge must assemble a hammer");

        ForgeweaveConfig.HARVEST_TOOLS.set(false);
        try {
            menu.broadcastChanges();
            helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                    "with harvestTools off, even the Tool Forge must assemble nothing");
            helper.assertTrue(menu.rejection() != null, "and it must say why");
        } finally {
            ForgeweaveConfig.HARVEST_TOOLS.set(true);
        }
        helper.succeed();
    }

    /**
     * The sidebar follows the same gate, and composes with issue #348's forge gate rather than
     * replacing it: with melee weapons off, every remaining tab at both blocks builds a harvest
     * tool, the repair tab survives at both, and the Tool Station is still missing the forge tier
     * the Tool Forge keeps.
     */
    @GameTest(template = "empty")
    public static void disabledFamilyTabsDisappearFromBothBlocks(GameTestHelper helper) {
        int stationOn = ToolStationTabs.visible(false).size();
        int forgeOn = ToolStationTabs.visible(true).size();

        ForgeweaveConfig.MELEE_WEAPONS.set(false);
        try {
            List<Integer> station = ToolStationTabs.visible(false);
            List<Integer> forge = ToolStationTabs.visible(true);

            helper.assertTrue(station.contains(ToolStationTabs.REPAIR) && forge.contains(ToolStationTabs.REPAIR),
                    "the repair tab is never a family's, so it must survive any toggle");
            helper.assertTrue(station.size() < stationOn && forge.size() < forgeOn,
                    "switching a family off must remove tabs: " + stationOn + " -> " + station.size()
                            + " (station), " + forgeOn + " -> " + forge.size() + " (forge)");
            helper.assertTrue(station.size() < forge.size(),
                    "the forge gate must still apply on top of the family one, got " + station.size()
                            + " vs " + forge.size());
            for (int index : forge) {
                ToolStationTabs.Tab tab = ToolStationTabs.get(index);
                helper.assertFalse(!tab.isRepair()
                                && tab.entry().constants().category() == ToolConstants.Category.MELEE,
                        "no melee tab may survive meleeWeapons=false, got " + tab.title().getString());
            }
        } finally {
            ForgeweaveConfig.MELEE_WEAPONS.set(true);
        }

        helper.assertTrue(ToolStationTabs.visible(false).size() == stationOn
                        && ToolStationTabs.visible(true).size() == forgeOn,
                "and turning it back on must restore every tab");
        helper.succeed();
    }

    /**
     * The ticket's exclusivity rule, as arithmetic on the derivation itself: a sword blade serves
     * only melee weapons and goes with them, a tool handle is shared by both families and survives,
     * and a sharpening kit belongs to no tool at all so no toggle can touch it. Derived by walking
     * {@link ToolAssemblyRecipes#ENTRIES}, which is why no test here lists a part by hand.
     */
    @GameTest(template = "empty")
    public static void onlyFamilyExclusivePartsGoWithTheirFamily(GameTestHelper helper) {
        ForgeweaveConfig.MELEE_WEAPONS.set(false);
        try {
            helper.assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.PART_SWORD_BLADE.get()),
                    "a sword blade serves only melee weapons");
            helper.assertTrue(ContentFamilies.itemEnabled(ForgeweaveItems.PART_TOOL_HANDLE.get()),
                    "a tool handle is shared with harvest tools and must survive");
            helper.assertTrue(ContentFamilies.itemEnabled(ForgeweaveItems.PART_SHARPENING_KIT.get()),
                    "the sharpening kit is in no tool's part list, so it is in no family");
            helper.assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.PATTERN_SWORD_BLADE.get()),
                    "a pattern follows its part");
            helper.assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.CAST_SWORD_BLADE.get()),
                    "and so does its gold cast");
            helper.assertFalse(ContentFamilies.itemEnabled(
                            ForgeweaveItems.CLAY_CASTS.get("cast_sword_blade").get()),
                    "and its clay cast");
            helper.assertTrue(ContentFamilies.itemEnabled(ForgeweaveItems.CAST_INGOT.get()),
                    "an ingot cast shapes no part, so no family owns it");
        } finally {
            ForgeweaveConfig.MELEE_WEAPONS.set(true);
        }
        helper.assertTrue(ContentFamilies.itemEnabled(ForgeweaveItems.PART_SWORD_BLADE.get()),
                "turning the family back on must restore its parts");
        helper.succeed();
    }

    /**
     * Same rule at the Part Builder: the melee-exclusive pattern stamps nothing and the station says
     * so, while the shared handle pattern keeps working through the same flip.
     */
    @GameTest(template = "empty")
    public static void familyExclusivePartsCannotBeStamped(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, ForgeweaveBlocks.PART_BUILDER.get());
        PartBuilderBlockEntity blockEntity = helper.getBlockEntity(POS, PartBuilderBlockEntity.class);
        PartBuilderMenu menu = new PartBuilderMenu(0, player.getInventory(), blockEntity.container(),
                net.minecraft.world.inventory.ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(POS)),
                blockEntity.findSideInventory());

        blockEntity.container().setItem(PartBuilderMenu.PATTERN_SLOT,
                new ItemStack(ForgeweaveItems.PATTERN_SWORD_BLADE.get()));
        // Stone, not iron: iron is cast-only since #435, and this test is about the family gate.
        blockEntity.container().setItem(PartBuilderMenu.MATERIAL_SLOT, new ItemStack(Items.COBBLESTONE, 8));
        menu.broadcastChanges();
        helper.assertTrue(menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem().is(ForgeweaveItems.PART_SWORD_BLADE.get()),
                "with meleeWeapons on, the Part Builder must stamp a sword blade");

        ForgeweaveConfig.MELEE_WEAPONS.set(false);
        try {
            menu.broadcastChanges();
            helper.assertTrue(menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem().isEmpty(),
                    "with meleeWeapons off, a sword blade cannot be stamped, got "
                            + menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem());

            blockEntity.container().setItem(PartBuilderMenu.PATTERN_SLOT,
                    new ItemStack(ForgeweaveItems.PATTERN_TOOL_HANDLE.get()));
            menu.broadcastChanges();
            helper.assertTrue(menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem()
                            .is(ForgeweaveItems.PART_TOOL_HANDLE.get()),
                    "a shared part must still be stampable while one of its families is off");
        } finally {
            ForgeweaveConfig.MELEE_WEAPONS.set(true);
        }
        helper.succeed();
    }

    /**
     * And at the casting table: neither moulding a melee-exclusive cast nor casting through one
     * resolves while the family is off, exactly the way {@code enableClayCasts} filters its two
     * halves ({@code CastingRecipe#matches}, issue #292). A harvest cast in the same registry is
     * untouched, which is what proves this is a family filter rather than casting being switched off
     * wholesale.
     */
    @GameTest(template = "empty")
    public static void familyExclusiveCastsCannotBeMouldedOrPouredThrough(GameTestHelper helper) {
        ItemStack swordCast = new ItemStack(ForgeweaveItems.CAST_SWORD_BLADE.get());
        ItemStack axeCast = new ItemStack(ForgeweaveItems.CAST_AXE_HEAD.get());

        helper.assertTrue(castingResolves(helper, swordCast), "a sword blade cast pours while melee weapons are on");

        ForgeweaveConfig.MELEE_WEAPONS.set(false);
        try {
            helper.assertFalse(castingResolves(helper, swordCast),
                    "no melee-exclusive cast may pour while meleeWeapons is off");
            helper.assertTrue(castingResolves(helper, axeCast),
                    "a harvest tool's cast is unaffected by the melee toggle");
        } finally {
            ForgeweaveConfig.MELEE_WEAPONS.set(true);
        }
        helper.succeed();
    }

    /**
     * The smeltery family: nothing melts and nothing casts while it is off, and the menu carries the
     * line the GUI draws over the melt grid. Asked of the menu rather than of the screen so it needs
     * no client -- {@link ForgeweaveConfig} is a {@code SERVER} spec, so both sides read this same
     * value.
     */
    @GameTest(template = "empty")
    public static void smelteryOffStopsMeltingAndCasting(GameTestHelper helper) {
        ItemStack ironIngot = new ItemStack(Items.IRON_INGOT);
        ItemStack axeCast = new ItemStack(ForgeweaveItems.CAST_AXE_HEAD.get());

        helper.assertTrue(MeltingRecipe.find(helper.getLevel().registryAccess(), ironIngot).isPresent(),
                "an iron ingot melts while the smeltery is on, or this test proves nothing");

        ForgeweaveConfig.SMELTERY.set(false);
        try {
            helper.assertTrue(MeltingRecipe.find(helper.getLevel().registryAccess(), ironIngot).isEmpty(),
                    "nothing may melt while the smeltery family is off");
            helper.assertFalse(castingResolves(helper, axeCast),
                    "and nothing may cast either -- casting is part of the smeltery family");
        } finally {
            ForgeweaveConfig.SMELTERY.set(true);
        }

        helper.assertTrue(MeltingRecipe.find(helper.getLevel().registryAccess(), ironIngot).isPresent(),
                "turning it back on must restore melting with no reload");
        helper.succeed();
    }

    /** The smeltery GUI's "why is this idle" line, present exactly while the family is off. */
    @GameTest(template = "empty")
    public static void smelteryMenuSaysWhenItIsDisabled(GameTestHelper helper) {
        SmelteryMenu menu = new SmelteryMenu(0, helper.makeMockPlayer(GameType.SURVIVAL).getInventory(), POS, 1);

        helper.assertTrue(menu.disabledNotice() == null, "a working smeltery says nothing");
        ForgeweaveConfig.SMELTERY.set(false);
        try {
            helper.assertTrue(menu.disabledNotice() != null, "a disabled smeltery must explain itself");
        } finally {
            ForgeweaveConfig.SMELTERY.set(true);
        }
        helper.succeed();
    }

    /**
     * Modifiers off: applying one is refused with a message, and the tool comes back out of the
     * station unchanged. Only the <em>application</em> -- see
     * {@link #anExistingToolOfADisabledFamilyStillHits} for the other half of the ticket's rule,
     * and {@link #modifiersOffRefusesEmbossing}/{@link #modifiersOffRefusesFortification} for the
     * other two mechanics this key covers (maintainer decision: everything that alters a tool at
     * the station beyond repair and part exchange).
     */
    @GameTest(template = "empty")
    public static void modifiersOffRefusesApplication(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, POS, "stone", "wood", "wood");
        ItemStack redstone = new ItemStack(Items.REDSTONE, 1);

        helper.assertTrue(ModifierApplication.resolve(helper.getLevel().registryAccess(), pickaxe, redstone,
                        ItemStack.EMPTY)
                .filter(outcome -> !outcome.output().isEmpty()).isPresent(),
                "one redstone applies haste while modifiers are on, or this test proves nothing");

        ForgeweaveConfig.MODIFIERS.set(false);
        try {
            ModifierApplication.Outcome outcome = ModifierApplication
                    .resolve(helper.getLevel().registryAccess(), pickaxe, redstone, ItemStack.EMPTY)
                    .orElseThrow(() -> new AssertionError("a loaded reagent must still be recognized and refused"));
            helper.assertTrue(outcome.output().isEmpty(), "a refused application must produce no tool");
            helper.assertTrue(outcome.rejection() != null, "and must say why");
        } finally {
            ForgeweaveConfig.MODIFIERS.set(true);
        }
        helper.succeed();
    }

    /**
     * Embossing rides the same key (maintainer decision). The full parity loadout -- a donor iron
     * pickaxe head plus all four reagents (issue #248) -- embosses with the key on and is refused
     * with a message when it is off.
     */
    @GameTest(template = "empty")
    public static void modifiersOffRefusesEmbossing(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, POS, "stone", "wood", "wood");

        ToolStationBlockEntity blockEntity = helper.getBlockEntity(POS, ToolStationBlockEntity.class);
        blockEntity.container().clearContent();
        blockEntity.container().setItem(ToolStationMenu.HEAD_SLOT, pickaxe);
        blockEntity.container().setItem(ToolStationMenu.BINDING_SLOT,
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron"));
        blockEntity.container().setItem(ToolStationMenu.HANDLE_SLOT,
                new ItemStack(ForgeweaveItems.GREEN_SLIME_CRYSTAL.get()));
        blockEntity.container().setItem(ToolStationMenu.EXTRA_SLOT_1,
                new ItemStack(ForgeweaveItems.BLUE_SLIME_CRYSTAL.get()));
        blockEntity.container().setItem(ToolStationMenu.EXTRA_SLOT_2,
                new ItemStack(ForgeweaveItems.MAGMA_SLIME_CRYSTAL.get()));
        blockEntity.container().setItem(ToolStationMenu.EXTRA_SLOT_3, new ItemStack(Items.GOLD_BLOCK));
        ToolStationMenu menu = ToolAssembly.menu(helper, player, POS, blockEntity);

        menu.broadcastChanges();
        helper.assertFalse(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "the full embossing loadout must emboss while modifiers are on, or this proves nothing");

        ForgeweaveConfig.MODIFIERS.set(false);
        try {
            menu.broadcastChanges();
            helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                    "with modifiers off, embossing must produce nothing, got "
                            + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());

            StationMenu.Rejection rejection = menu.rejection();
            helper.assertTrue(rejection != null && !rejection.warning(),
                    "and must explain itself as an error, got " + rejection);
        } finally {
            ForgeweaveConfig.MODIFIERS.set(true);
        }

        menu.broadcastChanges();
        helper.assertFalse(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "turning modifiers back on must restore embossing with no reload");
        helper.succeed();
    }

    /**
     * And fortification, the third mechanic the key covers: a sharpening kit plus its flint
     * (issue #271) sets the tool's tier with modifiers on and is refused with a message when off.
     */
    @GameTest(template = "empty")
    public static void modifiersOffRefusesFortification(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, POS, "wood", "wood", "wood");

        ToolStationBlockEntity blockEntity = helper.getBlockEntity(POS, ToolStationBlockEntity.class);
        blockEntity.container().clearContent();
        blockEntity.container().setItem(ToolStationMenu.HEAD_SLOT, pickaxe);
        blockEntity.container().setItem(ToolStationMenu.BINDING_SLOT,
                ToolAssembly.part(ForgeweaveItems.PART_SHARPENING_KIT.get(), "iron"));
        blockEntity.container().setItem(ToolStationMenu.HANDLE_SLOT, new ItemStack(Items.FLINT));
        ToolStationMenu menu = ToolAssembly.menu(helper, player, POS, blockEntity);

        menu.broadcastChanges();
        helper.assertFalse(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "a kit and a flint must fortify while modifiers are on, or this proves nothing");

        ForgeweaveConfig.MODIFIERS.set(false);
        try {
            menu.broadcastChanges();
            helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                    "with modifiers off, fortification must produce nothing, got "
                            + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());
            helper.assertTrue(menu.rejection() != null, "and must explain itself");
        } finally {
            ForgeweaveConfig.MODIFIERS.set(true);
        }

        menu.broadcastChanges();
        helper.assertFalse(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "turning modifiers back on must restore fortification with no reload");
        helper.succeed();
    }

    /**
     * The other half of "unobtainable, never unregistered": a broadsword assembled while melee
     * weapons were on keeps hitting after they are switched off, and its repair tab is still there.
     * Nothing about an existing stack is allowed to change -- that is the whole reason these
     * toggles filter at lookup instead of touching the registry.
     */
    @GameTest(template = "empty")
    public static void anExistingToolOfADisabledFamilyStillHits(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack broadsword = ToolAssembly.assemble(helper, player, POS,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_BROADSWORD.get()), List.of("wood", "iron", "iron"));
        helper.assertTrue(broadsword.is(ForgeweaveItems.TOOL_BROADSWORD.get()),
                "the fixture must actually be a broadsword, got " + broadsword);

        ForgeweaveConfig.MELEE_WEAPONS.set(false);
        try {
            Pig target = helper.spawn(EntityTypes.PIG, new BlockPos(2, 2, 2));
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, broadsword);
            DamageSource source = helper.getLevel().damageSources().playerAttack(player);
            float before = target.getHealth();
            target.hurt(source, 3.0F);
            helper.assertTrue(target.getHealth() < before,
                    "a tool of a switched-off family must still damage what it hits");
            target.discard();

            helper.assertTrue(ToolStationTabs.visible(false).contains(ToolStationTabs.REPAIR),
                    "and must still have a repair tab to be maintained at");
        } finally {
            ForgeweaveConfig.MELEE_WEAPONS.set(true);
        }
        helper.succeed();
    }

    /**
     * Gadgets off: no Slimesling crafts, neither a colour's own recipe nor the mixed-colour pink
     * one, and the item fails the family gate. Turning it back on restores both with no reload.
     */
    @GameTest(template = "empty")
    public static void gadgetsOffStopsTheSlimeslingFromCrafting(GameTestHelper helper) {
        ItemStack green = new ItemStack(ForgeweaveItems.slimeBall(SlimeColour.GREEN));
        ItemStack blue = new ItemStack(ForgeweaveItems.slimeBall(SlimeColour.BLUE));
        CraftingInput pure = slingGrid(green, green, green);
        CraftingInput mixed = slingGrid(blue, green, green);

        helper.assertTrue(crafts(helper, pure).is(ForgeweaveItems.SLIME_SLING.get()),
                "with gadgets on, the green grid must craft the green sling");
        helper.assertTrue(crafts(helper, mixed).is(ForgeweaveItems.slimeSling(SlimeColour.PINK).get()),
                "with gadgets on, a mixed grid must craft the pink sling");

        ForgeweaveConfig.GADGETS.set(false);
        try {
            helper.assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.SLIME_SLING.get()),
                    "with gadgets off, the sling must fail the family gate");
            helper.assertTrue(crafts(helper, pure).isEmpty(),
                    "with gadgets off, the green grid must craft nothing, got " + crafts(helper, pure));
            helper.assertTrue(crafts(helper, mixed).isEmpty(),
                    "with gadgets off, a mixed grid must craft nothing, got " + crafts(helper, mixed));
        } finally {
            ForgeweaveConfig.GADGETS.set(true);
        }

        helper.assertTrue(ContentFamilies.itemEnabled(ForgeweaveItems.SLIME_SLING.get())
                        && crafts(helper, pure).is(ForgeweaveItems.SLIME_SLING.get()),
                "turning gadgets back on must restore the sling with no reload");
        helper.succeed();
    }

    /**
     * Issue #1153, the viewer side of the test above: with gadgets off, the list JEI and EMI hide
     * from their crafting category holds every gated crafting recipe of that family, all five
     * Slimesling colours among them, and with gadgets on it is empty.
     */
    @GameTest(template = "empty")
    public static void gadgetsOffHidesTheSlimeslingFromRecipeViewers(GameTestHelper helper) {
        Collection<RecipeHolder<CraftingRecipe>> crafting =
                helper.getLevel().recipeAccess().recipeMap().byType(RecipeType.CRAFTING);
        Set<ResourceKey<Recipe<?>>> gated = crafting.stream()
                // The switched-off metals' blocks and forms are gated too, by issue #1336's toggles.
                .filter(holder -> holder.value() instanceof GatedShapedRecipe recipe && MaterialFamily.ofItem(
                        BuiltInRegistries.ITEM.getKey(((ShapedRecipe) recipe).result.item().value())) == null
                        // Seared stairs and slabs are of that type for the look they carry over, not for a toggle.
                        && !SearedLook.isTrim(new ItemStack(((ShapedRecipe) recipe).result.item())))
                .map(RecipeHolder::id)
                .collect(Collectors.toCollection(java.util.HashSet::new));
        // Gated too, but by its own toggle: see modifierWorktableOffLeavesAPlacedTableIdleButIntact.
        gated.remove(ResourceKey.create(Registries.RECIPE,
                Identifier.fromNamespaceAndPath(Forgeweave.MODID, "modifier_worktable")));
        gated.remove(ResourceKey.create(Registries.RECIPE,
                Identifier.fromNamespaceAndPath(Forgeweave.MODID, "seared_caster"))); // #986, likewise
        gated.remove(ResourceKey.create(Registries.RECIPE,
                Identifier.fromNamespaceAndPath(Forgeweave.MODID, "alloy_caster")));
        gated.remove(ResourceKey.create(Registries.RECIPE,
                Identifier.fromNamespaceAndPath(Forgeweave.MODID, "caster_hub")));
        gated.removeIf(id -> id.identifier().getPath().contains("clear_glass_pane")); // #1494, behind clearGlassPanes
        ForgeweaveBlocks.DECORATIVE_SEARED.forEach(block -> gated.remove(ResourceKey.create(Registries.RECIPE, block.getId()))); // #1476, likewise
        // The Drying Rack's retextured recipe sits behind the same toggle.
        gated.add(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(Forgeweave.MODID, "drying_rack")));
        Set<ResourceKey<Recipe<?>>> slings = Stream.of("slime_sling", "blue_slime_sling", "purple_slime_sling",
                        "magma_slime_sling", "blood_slime_sling")
                .map(path -> ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(Forgeweave.MODID, path)))
                .collect(Collectors.toSet());
        helper.assertTrue(gated.containsAll(slings), "every Slimesling colour must be a gated recipe, got " + gated);

        helper.assertTrue(RecipeViewerContent.disabledCrafting(crafting).isEmpty(),
                "with gadgets on, the viewers must hide nothing");
        ForgeweaveConfig.GADGETS.set(false);
        try {
            Set<ResourceKey<Recipe<?>>> hidden = RecipeViewerContent.disabledCrafting(crafting).stream()
                    .map(RecipeHolder::id)
                    .collect(Collectors.toSet());
            helper.assertTrue(hidden.equals(gated),
                    "with gadgets off, the viewers must hide every gated recipe and nothing else, got " + hidden);
        } finally {
            ForgeweaveConfig.GADGETS.set(true);
        }
        helper.succeed();
    }

    /**
     * Modifier Worktable off (issue #1336): it cannot be crafted, both viewers lose its recipe and its
     * category, and one already placed stays put, keeps the tool and sponge it holds, offers no
     * modifier, makes nothing and says why. Back on, the same loaded table works with no reload.
     */
    @GameTest(template = "empty")
    public static void modifierWorktableOffLeavesAPlacedTableIdleButIntact(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, POS.east(), "stone", "wood", "wood");
        pickaxe.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(
                new ModifierEntry(Identifier.fromNamespaceAndPath(Forgeweave.MODID, "silky"), 1)));
        ModifierApplication.rebake(pickaxe);

        helper.setBlock(POS, ForgeweaveBlocks.MODIFIER_WORKTABLE.get());
        ModifierWorktableBlockEntity table = helper.getBlockEntity(POS, ModifierWorktableBlockEntity.class);
        table.container().setItem(Worktable.TOOL_SLOT, pickaxe.copy());
        table.container().setItem(Worktable.INPUT_START, new ItemStack(Items.WET_SPONGE));
        ModifierWorktableMenu menu = new ModifierWorktableMenu(0, player.getInventory(), table.container(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(POS)), null);
        menu.clickMenuButton(player, 0);
        helper.assertFalse(menu.getSlot(ModifierWorktableMenu.RESULT_SLOT).getItem().isEmpty(),
                "with the toggle on, the table must strip silky, or this test proves nothing");

        ItemStack bricks = new ItemStack(ForgeweaveBlocks.SEARED_BRICKS.get());
        ItemStack stone = new ItemStack(Items.STONE);
        CraftingInput grid = CraftingInput.of(3, 3, List.of(bricks, bricks.copy(), bricks.copy(),
                stone, ItemStack.EMPTY, stone.copy(), stone.copy(), ItemStack.EMPTY, stone.copy()));
        helper.assertTrue(crafts(helper, grid).is(ForgeweaveItems.MODIFIER_WORKTABLE.get()),
                "with the toggle on, the grid must craft the table");
        helper.assertFalse(RecipeViewerContent.build(helper.getLevel().registryAccess()).worktable().isEmpty(),
                "with the toggle on, the viewers must list its functions");

        ForgeweaveConfig.MODIFIER_WORKTABLE.set(false);
        try {
            helper.assertTrue(crafts(helper, grid).isEmpty(), "with it off, the grid must craft nothing");
            helper.assertTrue(RecipeViewerContent.build(helper.getLevel().registryAccess()).worktable().isEmpty(),
                    "with it off, the viewers must list none of its functions");
            helper.assertTrue(RecipeViewerContent.disabledCrafting(
                                    helper.getLevel().recipeAccess().recipeMap().byType(RecipeType.CRAFTING)).stream()
                            .map(holder -> holder.id().identifier().getPath()).toList().equals(List.of("modifier_worktable")),
                    "with it off, the viewers must hide its crafting recipe and no other");

            menu.broadcastChanges();
            helper.assertBlockPresent(ForgeweaveBlocks.MODIFIER_WORKTABLE.get(), POS);
            helper.assertTrue(menu.getSlot(ModifierWorktableMenu.RESULT_SLOT).getItem().isEmpty()
                    && menu.options().isEmpty(), "a placed table must offer and make nothing");
            helper.assertTrue(menu.outcome().rejection() != null, "and must say why");
            helper.assertTrue(ItemStack.isSameItemSameComponents(menu.tool(), pickaxe)
                    && menu.inputs().get(0).is(Items.WET_SPONGE), "and must keep what it holds, got "
                            + menu.tool() + " and " + menu.inputs());
        } finally {
            ForgeweaveConfig.MODIFIER_WORKTABLE.set(true);
        }

        menu.clickMenuButton(player, 0);
        helper.assertFalse(menu.getSlot(ModifierWorktableMenu.RESULT_SLOT).getItem().isEmpty(),
                "turning it back on must restore the placed table with no reload");
        helper.succeed();
    }

    /** The Slimesling shape: string, green congealed slime, string over three slime balls. */
    private static CraftingInput slingGrid(ItemStack left, ItemStack right, ItemStack bottom) {
        ItemStack string = new ItemStack(Items.STRING);
        ItemStack congealed = new ItemStack(ForgeweaveBlocks.slimeFamily(SlimeColour.GREEN).congealed().get());
        return CraftingInput.of(3, 3, List.of(
                string, congealed, string.copy(),
                left.copy(), ItemStack.EMPTY, right.copy(),
                ItemStack.EMPTY, bottom.copy(), ItemStack.EMPTY));
    }

    /** What a crafting table makes of {@code input}, or empty when no recipe matches. */
    private static ItemStack crafts(GameTestHelper helper, CraftingInput input) {
        return helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(holder -> holder.value().assemble(input))
                .orElse(ItemStack.EMPTY);
    }

    /**
     * Playtest checklist 1.0.0, line 63, the {@code armor} key: off, the Tool Station builds no
     * helmet from a loaded iron plating and maille and says why; back on, the same loaded parts build
     * the helmet again in the same world with no reload. The parts never move, so only the key can
     * explain the difference. The config file's comment for this key still calls it reserved with no
     * effect, which the shipped behaviour here contradicts.
     */
    @GameTest(template = "empty")
    public static void armorOffRefusesAssemblyAndOnRestoresIt(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, ForgeweaveBlocks.TOOL_STATION.get());
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(POS, ToolStationBlockEntity.class);
        ToolAssemblyRecipes.Entry helmet = ToolAssembly.entryOf(ToolConstants.HELMET);
        for (int i = 0; i < helmet.slotCount(); i++) {
            blockEntity.container().setItem(i, ToolAssembly.part(helmet.part(i), "iron"));
        }
        ToolStationMenu menu = ToolAssembly.menu(helper, player, POS, blockEntity);

        boolean original = ForgeweaveConfig.read(ForgeweaveConfig.ARMOR);
        ForgeweaveConfig.ARMOR.set(false);
        try {
            menu.broadcastChanges();
            helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                    "with armor off, the station must build no helmet, got "
                            + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());
            helper.assertTrue(menu.rejection() != null, "and it must say why");

            ForgeweaveConfig.ARMOR.set(true);
            menu.broadcastChanges();
            helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().is(ForgeweaveItems.ARMOR_HELMET.get()),
                    "turning armor back on must build the helmet again, got "
                            + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());
        } finally {
            ForgeweaveConfig.ARMOR.set(original);
        }
        helper.succeed();
    }

    /**
     * Playtest checklist 1.0.0, line 63, the {@code slimeIslandsOnlyGenerateInSurfaceWorlds} key.
     * The Nether's dimension type is not natural, so with the key on (its default) it gets no
     * islands; off, it does; back on, it is refused again. The blacklist, which lists the Nether by
     * default, is emptied for the length of the test so that this key is the only gate in play. The
     * overworld is natural and must allow islands at every step. Both values are restored in a
     * finally block.
     */
    @GameTest(template = "empty")
    public static void slimeIslandsOnlyInSurfaceWorldsRoundTrips(GameTestHelper helper) {
        ServerLevel overworld = helper.getLevel();
        ServerLevel nether = overworld.getServer().getLevel(Level.NETHER);
        helper.assertTrue(nether != null, "the GameTest server must load the Nether for this test");
        helper.assertFalse(nether.dimensionType().skybox() == DimensionType.Skybox.OVERWORLD, "the Nether must be a non-surface dimension");

        boolean original = ForgeweaveConfig.read(ForgeweaveConfig.SLIME_ISLANDS_ONLY_IN_SURFACE_WORLDS);
        List<? extends String> blacklist = ForgeweaveConfig.read(ForgeweaveConfig.SLIME_ISLAND_BLACKLIST);
        ForgeweaveConfig.SLIME_ISLAND_BLACKLIST.set(List.of());
        try {
            ForgeweaveConfig.SLIME_ISLANDS_ONLY_IN_SURFACE_WORLDS.set(true);
            helper.assertFalse(SlimeIslandStructure.enabledIn(nether, false),
                    "with the key on, the Nether must get no islands");
            helper.assertTrue(SlimeIslandStructure.enabledIn(overworld, false), "the overworld must always get them");

            ForgeweaveConfig.SLIME_ISLANDS_ONLY_IN_SURFACE_WORLDS.set(false);
            helper.assertTrue(SlimeIslandStructure.enabledIn(nether, false),
                    "with the key off, the Nether must allow islands");
            helper.assertTrue(SlimeIslandStructure.enabledIn(overworld, false), "the overworld must always get them");

            ForgeweaveConfig.SLIME_ISLANDS_ONLY_IN_SURFACE_WORLDS.set(true);
            helper.assertFalse(SlimeIslandStructure.enabledIn(nether, false),
                    "turning the key back on must keep the Nether out again");
        } finally {
            ForgeweaveConfig.SLIME_ISLANDS_ONLY_IN_SURFACE_WORLDS.set(original);
            ForgeweaveConfig.SLIME_ISLAND_BLACKLIST.set(blacklist);
        }
        helper.succeed();
    }

    /** A Tool Station at {@link #POS} with an iron broadsword's three parts in its input slots. */
    private static ToolStationMenu loadBroadswordParts(GameTestHelper helper, Player player) {
        helper.setBlock(POS, ForgeweaveBlocks.TOOL_STATION.get());
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(POS, ToolStationBlockEntity.class);
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryFor(ForgeweaveItems.TOOL_BROADSWORD.get());
        for (int i = 0; i < entry.slotCount(); i++) {
            blockEntity.container().setItem(i, ToolAssembly.part(entry.part(i), "iron"));
        }
        return ToolAssembly.menu(helper, player, POS, blockEntity);
    }

    /** Whether molten iron poured over {@code held} at a casting table shapes anything. */
    private static boolean castingResolves(GameTestHelper helper, ItemStack held) {
        return CastingRecipe.find(helper.getLevel().registryAccess().lookupOrThrow(CastingRecipe.REGISTRY),
                CastingRecipe.Station.TABLE, held, ForgeweaveFluids.IRON.still().get()) != null;
    }
}
