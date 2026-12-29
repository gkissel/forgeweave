package dev.gkissel.forgeweave.gametest;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.Embossing;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolLevel;
import dev.gkissel.forgeweave.tool.ToolStats;

/**
 * Issue #264's verification: part exchange driven through the real Tool Station menu, pinning the
 * semantics derived from upstream 1.12's {@code ToolBuilder#tryReplaceToolParts} +
 * {@code rebuildTool} (see {@link ToolAssemblyRecipes#resolveExchange}'s javadoc for the
 * derivation): stats and traits rebuild from the new material set, the damage <em>value</em> rides
 * along against the new maximum (and refuses the swap when it doesn't fit), modifiers and an
 * embossment survive as {@code id + level}, a part the tool has no slot for is refused, a
 * same-material part is refused (upstream's "must not be duplicates" rule), and large tools
 * exchange only at the Tool Forge (the assembly gate, issue #152).
 *
 * <p>Issue #1087 adds the armor half at the bottom of the file. It is the same resolver and so the
 * same semantics, which is what those tests check: a piece's plating, maille and heavy large plate
 * swap, a plating of the wrong shape is refused, the heavy set is gated to the Tool Forge, and what
 * the piece carried (damage, modifiers, leveling, name) comes through untouched.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class PartExchangeGameTests {

    private static final Identifier IRON = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "iron");
    private static final Identifier MAGNETIC2 =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "magnetic2");

    /**
     * The mechanic itself: swapping the stone head for an iron one rebuilds the stat block and trait
     * list to exactly what assembling with iron in that slot writes, while the damage value -- not
     * the damage percentage -- carries over to the new durability pool, upstream's
     * {@code toolStack.copy()} + {@code rebuildTool} (which never touches damage).
     */
    @GameTest(template = "empty")
    public static void swappingTheHeadRebuildsStatsAndKeepsTheDamageValue(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "wood");
        pickaxe.set(DataComponents.DAMAGE, 10);

        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryFor(ForgeweaveItems.TOOL_PICKAXE.get());
        ItemStack expected = ToolAssemblyRecipes.assemble(registries, entry,
                List.of(IRON, material("wood"), material("wood"))).orElseThrow();

        ToolStationMenu menu = load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron"));
        ItemStack swapped = take(helper, player, menu);

        helper.assertTrue(swapped.is(ForgeweaveItems.TOOL_PICKAXE.get()), "the swap must keep the tool a pickaxe");
        helper.assertTrue(IRON.equals(materialsOf(swapped).get(0)),
                "the head slot's material must now be iron, got " + materialsOf(swapped));
        helper.assertTrue(expected.get(ForgeweaveDataComponents.TOOL_STATS.get())
                        .equals(swapped.get(ForgeweaveDataComponents.TOOL_STATS.get())),
                "the stat block must be exactly what assembling iron/wood/wood writes, got "
                        + swapped.get(ForgeweaveDataComponents.TOOL_STATS.get()));
        helper.assertTrue(traits(expected).equals(traits(swapped)),
                "the trait list must rebuild from the new material set: expected " + traits(expected)
                        + ", got " + traits(swapped));
        helper.assertTrue(traits(swapped).contains(MAGNETIC2),
                "iron's head-scoped trait must arrive with the new head");
        helper.assertTrue(swapped.getDamageValue() == 10,
                "the damage VALUE must carry over unchanged (upstream keeps it), got " + swapped.getDamageValue());
        helper.assertTrue(swapped.getMaxDamage() == expected.getMaxDamage(),
                "the durability pool must be the new material set's, got " + swapped.getMaxDamage());
        helper.assertTrue(menu.getSlot(ToolStationMenu.HEAD_SLOT).getItem().isEmpty()
                        && menu.getSlot(ToolStationMenu.BINDING_SLOT).getItem().isEmpty(),
                "taking the swapped tool must spend the old tool and the new part");
        helper.succeed();
    }

    /**
     * Upstream {@code rebuildTool} re-applies the saved modifier list and the embossment's traits
     * onto the rebuilt base; the display name and repair count live outside the rebuilt tag and ride
     * the copy. Forgeweave equivalents: the {@code id + level} entries are untouched, the
     * embossment's donor traits are re-appended, and the custom name survives.
     */
    @GameTest(template = "empty")
    public static void modifiersEmbossmentAndRenameSurviveAnExchange(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "wood");

        // A modifier (haste from one redstone), then an embossment (iron head donor + reagents).
        ItemStack hasted = take(helper, player,
                load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                        new ItemStack(Items.REDSTONE)));
        ItemStack embossed = take(helper, player, loadEmbossing(helper, player, pos, hasted));
        embossed.set(DataComponents.CUSTOM_NAME, Component.literal("Fred"));
        List<ModifierEntry> before = ForgeweaveModifiers.of(embossed);
        helper.assertTrue(traits(embossed).contains(MAGNETIC2), "the embossment must be on before the swap");

        // Swap the wooden handle for a stone one.
        ItemStack swapped = take(helper, player,
                load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), embossed,
                        ToolAssembly.part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "stone")));

        helper.assertTrue(before.equals(ForgeweaveModifiers.of(swapped)),
                "the id+level modifier list must survive untouched: " + before + " -> "
                        + ForgeweaveModifiers.of(swapped));
        helper.assertTrue(ForgeweaveModifiers.entry(swapped, Embossing.idFor(IRON)) != null,
                "the embossment entry must survive the swap");
        helper.assertTrue(traits(swapped).contains(MAGNETIC2),
                "the embossment's donor traits must be re-appended after the rebuild, got " + traits(swapped));
        helper.assertTrue(material("stone").equals(materialsOf(swapped).get(2)),
                "the handle slot's material must now be stone, got " + materialsOf(swapped));
        helper.assertTrue(Component.literal("Fred").equals(swapped.get(DataComponents.CUSTOM_NAME)),
                "the rename must ride the copy, got " + swapped.get(DataComponents.CUSTOM_NAME));
        ToolStats.Stats effective = ForgeweaveModifiers.effectiveStats(swapped);
        ToolStats.Stats base = swapped.get(ForgeweaveDataComponents.TOOL_STATS.get());
        helper.assertTrue(effective.miningSpeed() > base.miningSpeed(),
                "haste must still be baked on top of the rebuilt base: " + base + " -> " + effective);
        helper.succeed();
    }

    /** Upstream: a part the tool's slot roster has no place for refuses the whole exchange. */
    @GameTest(template = "empty")
    public static void aPartTheToolHasNoSlotForIsRejected(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "wood");

        ToolStationMenu menu = load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                ToolAssembly.part(ForgeweaveItems.PART_SHOVEL_HEAD.get(), "iron"));

        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "a shovel head must not swap into a pickaxe; got "
                        + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());
        helper.assertTrue(menu.rejection() != null, "a refused exchange must tell the player why");
        helper.succeed();
    }

    /** Upstream's "must not be duplicates of currently used parts": same material, same slot, no swap. */
    @GameTest(template = "empty")
    public static void aSameMaterialPartIsRejected(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "wood");

        ToolStationMenu menu = load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "stone"));

        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "a stone head on a stone-headed pickaxe must not produce a swap");
        helper.assertTrue(menu.rejection() != null, "a refused duplicate must tell the player why");
        helper.succeed();
    }

    /**
     * Upstream's durability gate ({@code gui.error.not_enough_durability}): the damage value
     * survives the swap, so a tool more worn than the new part set's pool can hold is refused.
     */
    @GameTest(template = "empty")
    public static void anExchangeTheDamageDoesNotFitIsRejected(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "iron", "wood", "wood");

        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryFor(ForgeweaveItems.TOOL_PICKAXE.get());
        int stoneMax = ToolAssemblyRecipes.assemble(registries, entry,
                List.of(material("stone"), material("wood"), material("wood"))).orElseThrow().getMaxDamage();
        helper.assertTrue(stoneMax + 1 < pickaxe.getMaxDamage(),
                "precondition: the iron-headed pool must exceed the stone-headed one by 2+, got "
                        + pickaxe.getMaxDamage() + " vs " + stoneMax);
        pickaxe.set(DataComponents.DAMAGE, stoneMax + 1);

        ToolStationMenu menu = load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "stone"));

        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "damage past the new maximum must refuse the swap");
        helper.assertTrue(menu.rejection() != null, "the durability refusal must tell the player why");
        helper.succeed();
    }

    /**
     * Issue #293, upstream {@code ToolBuilder#rebuildTool}'s own last gate (lines 547-561 of the
     * pinned commit): the rebuild re-derives the tool's free modifier count from the new material set
     * and throws {@code gui.error.not_enough_modifiers} ("Not enough Modifiers. (%d needed)") when the
     * modifiers already on the tool no longer fit. Paper's {@code writable} pair is the slot-granting
     * part material here, so swapping a paper handle off a tool whose modifiers exactly fill the
     * widened budget must be refused rather than handed back over budget.
     */
    @GameTest(template = "empty")
    public static void anExchangeThatShrinksTheModifierBudgetIsRejected(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "paper");
        // Diamond, not soulbound: issue #344's parity accounting gives soulbound upstream's zero
        // slot charge (no FreeModifierAspect), so it can't fill the fourth slot here.
        pickaxe.set(ForgeweaveDataComponents.MODIFIERS.get(), modifiers("haste", "searing", "magnetic_pull",
                "diamond"));
        helper.assertTrue(ForgeweaveModifiers.freeSlots(pickaxe) == 0,
                "precondition: paper's extra slot must be exactly filled, got "
                        + ForgeweaveModifiers.freeSlots(pickaxe) + " free");

        ToolStationMenu menu = load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                ToolAssembly.part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "wood"));

        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "swapping the slot-granting part out from under four modifiers must produce no tool, got "
                        + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());
        helper.assertTrue(menu.rejection() != null, "the over-budget refusal must tell the player why");
        helper.succeed();
    }

    /** The boundary the gate sits on: a budget that shrinks to exactly the occupied count still swaps. */
    @GameTest(template = "empty")
    public static void anExchangeLeavingExactlyEnoughSlotsIsAllowed(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "paper");
        pickaxe.set(ForgeweaveDataComponents.MODIFIERS.get(), modifiers("haste", "searing", "magnetic_pull"));

        ItemStack swapped = take(helper, player,
                load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                        ToolAssembly.part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "wood")));

        helper.assertTrue(material("wood").equals(materialsOf(swapped).get(2)),
                "the handle slot's material must now be wood, got " + materialsOf(swapped));
        helper.assertTrue(ForgeweaveModifiers.freeSlots(swapped) == 0,
                "the swapped tool must land at exactly zero free slots, got "
                        + ForgeweaveModifiers.freeSlots(swapped));
        helper.succeed();
    }

    /** And a swap that changes no slot totals is untouched by the gate, modifiers or not. */
    @GameTest(template = "empty")
    public static void aBudgetNeutralExchangeStillWorks(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "wood");
        pickaxe.set(ForgeweaveDataComponents.MODIFIERS.get(), modifiers("haste", "searing", "magnetic_pull"));

        ItemStack swapped = take(helper, player,
                load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                        ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron")));

        helper.assertTrue(IRON.equals(materialsOf(swapped).get(0)),
                "the head slot's material must now be iron, got " + materialsOf(swapped));
        helper.assertTrue(ForgeweaveModifiers.occupiedSlots(swapped) == 3,
                "the three modifiers must survive the swap, got " + ForgeweaveModifiers.of(swapped));
        helper.succeed();
    }

    /** Issue #152's gate, applied to exchanges: a large tool swaps parts at the Tool Forge only. */
    @GameTest(template = "empty")
    public static void aLargeToolExchangesAtTheForgeOnly(GameTestHelper helper) {
        BlockPos forgePos = new BlockPos(1, 1, 1);
        BlockPos stationPos = new BlockPos(3, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ToolAssemblyRecipes.Entry hammer = ToolAssembly.entryFor(ForgeweaveItems.TOOL_HAMMER.get());
        ItemStack tool = ToolAssembly.assembleAtForge(helper, player, forgePos, hammer,
                Collections.nCopies(hammer.slotCount(), "stone"));
        ItemStack ironHead = ToolAssembly.part(ForgeweaveItems.PART_HAMMER_HEAD.get(), "iron");

        ToolStationMenu station = load(helper, player, stationPos, ForgeweaveBlocks.TOOL_STATION.get(),
                tool.copy(), ironHead.copy());
        helper.assertTrue(station.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "the Tool Station must refuse a large-tool part exchange");
        helper.assertTrue(station.rejection() != null, "and say so");

        ToolStationMenu forge = load(helper, player, forgePos, ForgeweaveBlocks.TOOL_FORGE.get(),
                tool.copy(), ironHead.copy());
        ItemStack swapped = take(helper, player, forge);
        helper.assertTrue(IRON.equals(materialsOf(swapped).get(1)),
                "the Tool Forge must swap the hammer head to iron, got " + materialsOf(swapped));
        helper.succeed();
    }

    /**
     * Issue #813: the part an exchange bumps out of the tool comes back to the player -- a deliberate
     * deviation from both pinned upstream clones (see {@link ToolAssemblyRecipes#resolveExchange}'s
     * javadoc), filed from a maintainer playtest and pinned here as the acceptance test the issue
     * asked for. The tool's other parts and its modifiers are untouched by the swap.
     */
    @GameTest(template = "empty")
    public static void swappingAPartReturnsTheDisplacedPartToThePlayer(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "wood");
        pickaxe.set(ForgeweaveDataComponents.MODIFIERS.get(), modifiers("haste"));

        ItemStack swapped = take(helper, player,
                load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                        ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron")));

        List<ItemStack> stoneHeads = player.getInventory().getNonEquipmentItems().stream()
                .filter(stack -> stack.is(ForgeweaveItems.PART_PICKAXE_HEAD.get()))
                .toList();
        helper.assertTrue(stoneHeads.size() == 1,
                "the displaced head must land in the player's inventory exactly once, got " + stoneHeads);
        ItemStack displaced = stoneHeads.get(0);
        helper.assertTrue(displaced.getCount() == 1, "exactly the one displaced part, got " + displaced.getCount());
        helper.assertTrue(material("stone").equals(displaced.get(ForgeweaveDataComponents.MATERIAL.get())),
                "the displaced part must carry its own (old) material, got "
                        + displaced.get(ForgeweaveDataComponents.MATERIAL.get()));

        helper.assertTrue(material("wood").equals(materialsOf(swapped).get(1))
                        && material("wood").equals(materialsOf(swapped).get(2)),
                "the tool must keep its other parts, got " + materialsOf(swapped));
        helper.assertTrue(modifiers("haste").equals(ForgeweaveModifiers.of(swapped)),
                "the tool must keep its modifiers, got " + ForgeweaveModifiers.of(swapped));
        helper.succeed();
    }

    /**
     * Issue #1070: with {@code returnExchangedParts} off, a swap keeps upstream 1.12's own behaviour
     * -- the displaced part is simply lost -- while everything else about the exchange (the tool's
     * other parts, its modifiers, the swap itself) is exactly as it is with the option on. {@code
     * CompatToggleGameTests}' own reasoning for why the set/assert/restore happens inside one
     * synchronous method applies here too: this flips a global config value and GameTests in a batch
     * tick concurrently.
     */
    @GameTest(template = "empty")
    public static void withReturnExchangedPartsOffTheDisplacedPartIsNotReturned(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "wood");
        pickaxe.set(ForgeweaveDataComponents.MODIFIERS.get(), modifiers("haste"));

        ForgeweaveConfig.RETURN_EXCHANGED_PARTS.set(false);
        try {
            ItemStack swapped = take(helper, player,
                    load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                            ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron")));

            helper.assertTrue(player.getInventory().getNonEquipmentItems().stream()
                            .noneMatch(stack -> stack.is(ForgeweaveItems.PART_PICKAXE_HEAD.get())),
                    "no displaced head may come back while returnExchangedParts is off, got "
                            + player.getInventory().getNonEquipmentItems());
            helper.assertTrue(IRON.equals(materialsOf(swapped).get(0)),
                    "the swap itself must still happen, got " + materialsOf(swapped));
            helper.assertTrue(material("wood").equals(materialsOf(swapped).get(1))
                            && material("wood").equals(materialsOf(swapped).get(2)),
                    "the tool must still keep its other parts, got " + materialsOf(swapped));
            helper.assertTrue(modifiers("haste").equals(ForgeweaveModifiers.of(swapped)),
                    "the tool must still keep its modifiers, got " + ForgeweaveModifiers.of(swapped));
        } finally {
            ForgeweaveConfig.RETURN_EXCHANGED_PARTS.set(true);
        }
        helper.succeed();
    }

    /**
     * A damaged tool uses up its old head, worn or broken, as upstream 1.12 does on every swap. The
     * swap itself still works and the damage stays. The handle pays for no repair, so it comes back.
     */
    @GameTest(template = "empty")
    public static void aDamagedToolUsesUpItsOldHead(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (boolean broken : new boolean[] {false, true}) {
            ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "wood", "wood", "wood");
            int damage = broken ? pickaxe.getMaxDamage() - 1 : 1;
            pickaxe.set(DataComponents.DAMAGE, damage);
            if (broken) {
                pickaxe.set(ForgeweaveDataComponents.BROKEN.get(), true);
            }
            player.getInventory().clearContent();

            ItemStack iron = take(helper, player, load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                    ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron")));
            helper.assertTrue(IRON.equals(materialsOf(iron).get(0)) && iron.getDamageValue() == damage,
                    "the swap must work and keep the damage, got " + materialsOf(iron) + " at " + iron.getDamageValue());
            helper.assertTrue(player.getInventory().isEmpty(),
                    "a damaged tool must use up its old head, got " + player.getInventory().getNonEquipmentItems());

            take(helper, player, load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), iron,
                    ToolAssembly.part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "iron")));
            helper.assertTrue(player.getInventory().getNonEquipmentItems().stream()
                            .filter(stack -> stack.is(ForgeweaveItems.PART_TOOL_HANDLE.get())).count() == 1,
                    "the old handle must come back, got " + player.getInventory().getNonEquipmentItems());
        }
        helper.succeed();
    }

    /** What the station's warning promises: repair the tool, and the swap gives the old head back. */
    @GameTest(template = "empty")
    public static void aRepairedToolGivesItsOldHeadBack(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "wood");
        pickaxe.set(DataComponents.DAMAGE, 5);
        ItemStack repaired = take(helper, player, load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                new ItemStack(Items.COBBLESTONE)));
        helper.assertTrue(repaired.getDamageValue() == 0, "one cobblestone repairs it, got " + repaired.getDamageValue());

        take(helper, player, load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), repaired,
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron")));
        helper.assertTrue(player.getInventory().getNonEquipmentItems().stream()
                        .filter(stack -> stack.is(ForgeweaveItems.PART_PICKAXE_HEAD.get())).count() == 1,
                "the old head must come back, got " + player.getInventory().getNonEquipmentItems());
        helper.succeed();
    }

    /** The same on heavy armor: the plating is used up, the maille and the large plate come back. */
    @GameTest(template = "empty")
    public static void aDamagedHeavyPieceUsesUpOnlyItsPlating(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryOf(ToolConstants.HEAVY_CHESTPLATE);
        for (int slot = 0; slot < entry.slotCount(); slot++) {
            ItemStack piece = ToolAssembly.assembleAt(helper, player, pos, ForgeweaveBlocks.TOOL_FORGE.get(), entry,
                    List.of("iron", "iron", "iron"));
            piece.set(DataComponents.DAMAGE, 1);
            player.getInventory().clearContent();
            Item part = entry.part(slot);
            take(helper, player, load(helper, player, pos, ForgeweaveBlocks.TOOL_FORGE.get(), piece,
                    ToolAssembly.part(part, "cobalt")));
            long returned = player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.is(part)).count();
            helper.assertTrue(returned == (slot == 0 ? 0 : 1), "slot " + slot + " gave back " + returned);
        }
        helper.succeed();
    }

    /**
     * Issue #813's other half: upstream never faces this case (it never gives anything back to not
     * fit), so there is no clone behavior to mirror. This follows {@code ToolStationMenu
     * #returnUnusableInputs}'s own precedent elsewhere in this station -- give it to the player if it
     * fits, drop it at their feet otherwise -- rather than silently destroying the displaced part.
     */
    @GameTest(template = "empty")
    public static void aFullInventoryDropsTheDisplacedPartAtThePlayersFeet(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        // SpawnCapture reads world-space position, and a mock player is not placed inside the test
        // structure by default (see BeheadingGameTests#playerHeadCarriesVictimProfile's own moveTo) --
        // without this the drop lands wherever the mock spawned and the capture below sees nothing.
        Vec3 stand = helper.absoluteVec(Vec3.atCenterOf(pos));
        player.snapTo(stand.x, stand.y, stand.z);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "wood");
        player.getInventory().getNonEquipmentItems().replaceAll(stack -> new ItemStack(Items.COBBLESTONE, 64));

        ToolStationMenu menu = load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), pickaxe,
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron"));
        ItemStack output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
        helper.assertFalse(output.isEmpty(), "expected the station to produce a swap"
                + (menu.rejection() == null ? "" : "; it says: " + menu.rejection().message().getString()));

        List<ItemEntity> drops = SpawnCapture.spawnedDuring(helper, ItemEntity.class,
                () -> menu.getSlot(ToolStationMenu.OUTPUT_SLOT).onTake(player, output));

        helper.assertTrue(drops.size() == 1,
                "a full inventory must drop the displaced part instead of losing it, got " + drops.size());
        ItemStack dropped = drops.get(0).getItem();
        helper.assertTrue(dropped.is(ForgeweaveItems.PART_PICKAXE_HEAD.get()),
                "the dropped stack must be the displaced pickaxe head, got " + dropped);
        helper.assertTrue(material("stone").equals(dropped.get(ForgeweaveDataComponents.MATERIAL.get())),
                "the dropped part must carry its own (old) material, got "
                        + dropped.get(ForgeweaveDataComponents.MATERIAL.get()));
        helper.succeed();
    }

    // ------------------------------------------------------- armor (issue #1087)

    /**
     * Issue #1087, the mechanic on armor: the same resolver, so swapping a helmet's plating rebuilds
     * the piece's {@link dev.gkissel.forgeweave.tool.ArmorStats} block and trait list to exactly what
     * assembling with the new material writes, while everything the piece carried rides the copy --
     * the damage value, the modifiers, the leveling level and XP, and the custom name.
     */
    @GameTest(template = "empty")
    public static void swappingAHelmetsPlatingRebuildsItsArmorStats(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryOf(ToolConstants.HELMET);
        ItemStack helmet = ToolAssembly.assembleAt(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(),
                entry, List.of("iron", "iron"));
        helmet.set(DataComponents.DAMAGE, 7);
        helmet.set(ForgeweaveDataComponents.MODIFIERS.get(), modifiers("haste"));
        helmet.set(ForgeweaveDataComponents.TOOL_LEVEL.get(), new ToolLevel(2, 15, 1));
        helmet.set(DataComponents.CUSTOM_NAME, Component.literal("Fred"));

        ItemStack expected = ToolAssemblyRecipes.assemble(registries, entry,
                List.of(material("cobalt"), material("iron"))).orElseThrow();
        ItemStack swapped = take(helper, player,
                load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), helmet,
                        ToolAssembly.part(entry.part(0), "cobalt")));

        helper.assertTrue(swapped.is(ForgeweaveItems.ARMOR_HELMET.get()),
                "the swap must keep the piece a helmet, got " + swapped);
        helper.assertTrue(material("cobalt").equals(materialsOf(swapped).get(0)),
                "the plating slot's material must now be cobalt, got " + materialsOf(swapped));
        helper.assertTrue(expected.get(ForgeweaveDataComponents.ARMOR_STATS.get())
                        .equals(swapped.get(ForgeweaveDataComponents.ARMOR_STATS.get())),
                "the armor stat block must be exactly what assembling cobalt/iron writes, got "
                        + swapped.get(ForgeweaveDataComponents.ARMOR_STATS.get()));
        helper.assertTrue(traits(expected).equals(traits(swapped)),
                "the trait list must rebuild from the new material set: expected " + traits(expected)
                        + ", got " + traits(swapped));
        helper.assertTrue(swapped.getDamageValue() == 7,
                "the damage value must carry over, got " + swapped.getDamageValue());
        helper.assertTrue(swapped.getMaxDamage() == expected.getMaxDamage(),
                "the durability pool must be the new plating's, got " + swapped.getMaxDamage());
        helper.assertTrue(modifiers("haste").equals(ForgeweaveModifiers.of(swapped)),
                "the modifiers must survive, got " + ForgeweaveModifiers.of(swapped));
        helper.assertTrue(new ToolLevel(2, 15, 1).equals(swapped.get(ForgeweaveDataComponents.TOOL_LEVEL.get())),
                "the leveling level and XP must survive, got " + swapped.get(ForgeweaveDataComponents.TOOL_LEVEL.get()));
        helper.assertTrue(Component.literal("Fred").equals(swapped.get(DataComponents.CUSTOM_NAME)),
                "the custom name must ride the copy, got " + swapped.get(DataComponents.CUSTOM_NAME));
        helper.succeed();
    }

    /** The other light slot: the maille is one item across all four pieces, so it swaps by material alone. */
    @GameTest(template = "empty")
    public static void swappingAChestplatesMailleKeepsThePiece(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryOf(ToolConstants.CHESTPLATE);
        ItemStack chestplate = ToolAssembly.assembleAt(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(),
                entry, List.of("iron", "iron"));

        ItemStack swapped = take(helper, player,
                load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), chestplate,
                        ToolAssembly.part(entry.part(1), "cobalt")));

        helper.assertTrue(swapped.is(ForgeweaveItems.ARMOR_CHESTPLATE.get()),
                "the swap must keep the piece a chestplate, got " + swapped);
        helper.assertTrue(material("iron").equals(materialsOf(swapped).get(0))
                        && material("cobalt").equals(materialsOf(swapped).get(1)),
                "only the maille slot may change, got " + materialsOf(swapped));
        helper.succeed();
    }

    /**
     * Playtest checklist 1.0.0, line 33: at the Tool Station, each of the 4 light pieces swaps its
     * plating and then its maille for a part of another material. Each swap must keep the piece
     * what it was, put cobalt in exactly the slot that was swapped, and hand the displaced iron
     * part back to the player, which is what {@code returnExchangedParts} does by default. The tests
     * above cover the helmet's plating and the chestplate's maille only.
     */
    @GameTest(template = "empty")
    public static void everyLightPieceSwapsItsPlatingAndItsMaille(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (ToolConstants.Entry constants : ToolConstants.ARMOR) {
            ToolAssemblyRecipes.Entry entry = ToolAssembly.entryOf(constants);
            ItemStack piece = ToolAssembly.assembleAt(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(),
                    entry, List.of("iron", "iron"));
            Item kind = piece.getItem();
            player.getInventory().clearContent();

            ItemStack replated = take(helper, player, load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(),
                    piece, ToolAssembly.part(entry.part(0), "cobalt")));
            helper.assertTrue(replated.is(kind)
                            && List.of(material("cobalt"), material("iron")).equals(materialsOf(replated)),
                    constants.id() + ": the plating swap must leave cobalt plating on the same piece, got "
                            + replated + " " + materialsOf(replated));
            assertReturnedOnce(helper, player, entry.part(0), constants.id() + "'s plating");

            ItemStack remailled = take(helper, player, load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(),
                    replated, ToolAssembly.part(entry.part(1), "cobalt")));
            helper.assertTrue(remailled.is(kind)
                            && List.of(material("cobalt"), material("cobalt")).equals(materialsOf(remailled)),
                    constants.id() + ": the maille swap must leave cobalt maille on the same piece, got "
                            + remailled + " " + materialsOf(remailled));
            assertReturnedOnce(helper, player, entry.part(1), constants.id() + "'s maille");
        }
        helper.succeed();
    }

    /** Exactly one {@code part} of iron came back to the player's inventory; clears it for the next swap. */
    private static void assertReturnedOnce(GameTestHelper helper, Player player, Item part,
            String what) {
        List<ItemStack> returned = player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.is(part)).toList();
        helper.assertTrue(returned.size() == 1 && returned.get(0).getCount() == 1
                        && material("iron").equals(returned.get(0).get(ForgeweaveDataComponents.MATERIAL.get())),
                "the displaced iron part from " + what + " must come back exactly once, got " + returned);
        player.getInventory().clearContent();
    }

    /**
     * Issue #1006 puts the heavy set in {@code large_tools}, which is the one roster split, so a heavy
     * piece inherits the large tools' Tool Forge gate for exchanges too -- and its third slot, the
     * large plate, swaps there like any other.
     */
    @GameTest(template = "empty")
    public static void aHeavyPieceExchangesAtTheForgeOnly(GameTestHelper helper) {
        BlockPos forgePos = new BlockPos(1, 1, 1);
        BlockPos stationPos = new BlockPos(3, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryOf(ToolConstants.HEAVY_CHESTPLATE);
        ItemStack piece = ToolAssembly.assembleAt(helper, player, forgePos, ForgeweaveBlocks.TOOL_FORGE.get(),
                entry, List.of("iron", "iron", "iron"));
        ItemStack cobaltPlating = ToolAssembly.part(entry.part(0), "cobalt");

        ToolStationMenu station = load(helper, player, stationPos, ForgeweaveBlocks.TOOL_STATION.get(),
                piece.copy(), cobaltPlating.copy());
        helper.assertTrue(station.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "the Tool Station must refuse a heavy piece's part exchange");
        helper.assertTrue(station.rejection() != null, "and say so");

        ItemStack swapped = take(helper, player,
                load(helper, player, forgePos, ForgeweaveBlocks.TOOL_FORGE.get(), piece.copy(), cobaltPlating));
        helper.assertTrue(material("cobalt").equals(materialsOf(swapped).get(0)),
                "the Tool Forge must swap the heavy plating to cobalt, got " + materialsOf(swapped));

        ItemStack replated = take(helper, player,
                load(helper, player, forgePos, ForgeweaveBlocks.TOOL_FORGE.get(), swapped,
                        ToolAssembly.part(entry.part(2), "cobalt")));
        helper.assertTrue(material("cobalt").equals(materialsOf(replated).get(2)),
                "and the large plate slot must swap too, got " + materialsOf(replated));
        helper.succeed();
    }

    /**
     * The plating shape is what decides the piece, so a chestplate's plating fits no slot a helmet
     * has: refused outright rather than turning the helmet into something else.
     */
    @GameTest(template = "empty")
    public static void aPlatingForAnotherPieceIsRejected(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack helmet = ToolAssembly.assembleAt(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(),
                ToolAssembly.entryOf(ToolConstants.HELMET), List.of("iron", "iron"));

        ToolStationMenu menu = load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), helmet,
                ToolAssembly.part(ToolAssembly.entryOf(ToolConstants.CHESTPLATE).part(0), "cobalt"));

        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "a chestplate plating must not swap into a helmet, got "
                        + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());
        helper.assertTrue(menu.rejection() != null, "a refused exchange must tell the player why");
        helper.succeed();
    }

    /** Issue #813 and #1070 on armor: the displaced plating comes back, or does not, on the same option. */
    @GameTest(template = "empty")
    public static void theDisplacedPlatingFollowsTheReturnExchangedPartsOption(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryOf(ToolConstants.HELMET);

        ItemStack helmet = ToolAssembly.assembleAt(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(),
                entry, List.of("iron", "iron"));
        take(helper, player, load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), helmet,
                ToolAssembly.part(entry.part(0), "cobalt")));
        List<ItemStack> returned = player.getInventory().getNonEquipmentItems().stream()
                .filter(stack -> stack.is(entry.part(0)))
                .toList();
        helper.assertTrue(returned.size() == 1 && returned.get(0).getCount() == 1,
                "the displaced plating must come back exactly once, got " + returned);
        helper.assertTrue(material("iron").equals(returned.get(0).get(ForgeweaveDataComponents.MATERIAL.get())),
                "and carry its own old material, got " + returned.get(0));

        // Same set/assert/restore-in-one-method discipline the tool half of this file uses: the value
        // is global and GameTests in a batch tick concurrently.
        player.getInventory().clearContent();
        ItemStack second = ToolAssembly.assembleAt(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(),
                entry, List.of("iron", "iron"));
        ForgeweaveConfig.RETURN_EXCHANGED_PARTS.set(false);
        try {
            ItemStack swapped = take(helper, player,
                    load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), second,
                            ToolAssembly.part(entry.part(0), "cobalt")));
            helper.assertTrue(player.getInventory().getNonEquipmentItems().stream().noneMatch(stack -> stack.is(entry.part(0))),
                    "no displaced plating may come back while returnExchangedParts is off, got "
                            + player.getInventory().getNonEquipmentItems());
            helper.assertTrue(material("cobalt").equals(materialsOf(swapped).get(0)),
                    "the swap itself must still happen, got " + materialsOf(swapped));
        } finally {
            ForgeweaveConfig.RETURN_EXCHANGED_PARTS.set(true);
        }
        helper.succeed();
    }

    /**
     * Save compat: an exchanged piece is the same stack a freshly assembled one is, component for
     * component, so nothing about the swap changes what a world writes to disk.
     */
    @GameTest(template = "empty")
    public static void anExchangedPieceSerializesLikeAFreshlyBuiltOne(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryOf(ToolConstants.HELMET);
        ItemStack helmet = ToolAssembly.assembleAt(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(),
                entry, List.of("iron", "iron"));

        ItemStack swapped = take(helper, player,
                load(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(), helmet,
                        ToolAssembly.part(entry.part(0), "cobalt")));
        ItemStack fresh = ToolAssembly.assembleAt(helper, player, pos, ForgeweaveBlocks.TOOL_STATION.get(),
                entry, List.of("cobalt", "iron"));

        helper.assertTrue(ItemStack.matches(swapped, fresh),
                "an exchanged piece must carry exactly a freshly built one's components: "
                        + swapped.getComponents() + " vs " + fresh.getComponents());
        helper.succeed();
    }

    // ------------------------------------------------------------------ helpers

    private static ToolStationMenu load(GameTestHelper helper, Player player, BlockPos pos, Block station,
            ItemStack tool, ItemStack input) {
        helper.setBlock(pos, station);
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(pos, ToolStationBlockEntity.class);
        blockEntity.container().clearContent();
        blockEntity.container().setItem(ToolStationMenu.HEAD_SLOT, tool);
        blockEntity.container().setItem(ToolStationMenu.BINDING_SLOT, input);
        ToolStationMenu menu = ToolAssembly.menu(helper, player, pos, blockEntity);
        menu.broadcastChanges();
        return menu;
    }

    /** {@link EmbossingGameTests}'s loadout: iron head donor plus the #248 parity reagent set. */
    private static ToolStationMenu loadEmbossing(GameTestHelper helper, Player player, BlockPos pos, ItemStack tool) {
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(pos, ToolStationBlockEntity.class);
        blockEntity.container().clearContent();
        blockEntity.container().setItem(ToolStationMenu.HEAD_SLOT, tool);
        blockEntity.container().setItem(ToolStationMenu.BINDING_SLOT,
                ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron"));
        blockEntity.container().setItem(ToolStationMenu.HANDLE_SLOT,
                new ItemStack(ForgeweaveItems.GREEN_SLIME_CRYSTAL.get()));
        blockEntity.container().setItem(ToolStationMenu.EXTRA_SLOT_1,
                new ItemStack(ForgeweaveItems.BLUE_SLIME_CRYSTAL.get()));
        blockEntity.container().setItem(ToolStationMenu.EXTRA_SLOT_2,
                new ItemStack(ForgeweaveItems.MAGMA_SLIME_CRYSTAL.get()));
        blockEntity.container().setItem(ToolStationMenu.EXTRA_SLOT_3, new ItemStack(Items.GOLD_BLOCK));
        ToolStationMenu menu = ToolAssembly.menu(helper, player, pos, blockEntity);
        menu.broadcastChanges();
        return menu;
    }

    private static ItemStack take(GameTestHelper helper, Player player, ToolStationMenu menu) {
        ItemStack output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
        helper.assertFalse(output.isEmpty(), "expected the station to produce an output"
                + (menu.rejection() == null ? "" : "; it says: " + menu.rejection().message().getString()));
        menu.getSlot(ToolStationMenu.OUTPUT_SLOT).onTake(player, output);
        return output;
    }

    /** One level-1 entry per named modifier -- the fixture shape {@code ToolStationGameTests} uses. */
    private static List<ModifierEntry> modifiers(String... names) {
        return Arrays.stream(names)
                .map(name -> new ModifierEntry(Identifier.fromNamespaceAndPath(Forgeweave.MODID, name), 1))
                .toList();
    }

    private static Identifier material(String name) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, name);
    }

    private static List<Identifier> materialsOf(ItemStack stack) {
        return stack.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()).parts();
    }

    private static List<Identifier> traits(ItemStack stack) {
        return stack.getOrDefault(ForgeweaveDataComponents.TRAITS.get(), List.of());
    }
}
