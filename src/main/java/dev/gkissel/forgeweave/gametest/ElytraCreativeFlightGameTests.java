package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.client.StationText;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.CreativeFlightHandler;
import dev.gkissel.forgeweave.item.FlightSpeedHandler;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.Embossing;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolLevel;

/**
 * Issue #737 (epic #730 slice 2), blocked by #735: elytra flight (an elytra teaches the worn
 * chestplate to glide, via the item hooks in {@code ArmorPieceItem}) and creative flight (issue
 * #776's end-crystal-and-nether-star combo grants creative-style flight while a full set of armor is
 * worn, gated behind elytra flight already being on the same chestplate -- {@code
 * CreativeFlightHandler}'s per-tick grant/revoke). Both are {@code Modifier#armorOnly}/{@code
 * #chestplateOnly}: refused on every non-chestplate slot and on every tool. Issue #1005 dropped the
 * heavy-only half of {@code #chestplateOnly} (formerly {@code heavyChestplateOnly}), so the plate
 * chestplate (#678's plain piece) now works exactly like the heavy one, and
 * {@code CreativeFlightHandler}'s full-set check no longer cares about weight either.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ElytraCreativeFlightGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    // Issue #1006 (retiring #782's Armor Station): the heavy set needs a Tool Forge.
    private static ItemStack heavyPiece(GameTestHelper helper, Player player, ToolConstants.Entry entry) {
        return ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_FORGE.get(),
                ToolAssembly.entryOf(entry), List.of("iron", "iron", "iron"));
    }

    private static ItemStack heavyChestplate(GameTestHelper helper, Player player) {
        return heavyPiece(helper, player, ToolConstants.HEAVY_CHESTPLATE);
    }

    private static ItemStack plateChestplate(GameTestHelper helper, Player player) {
        return lightPiece(helper, player, ToolConstants.CHESTPLATE);
    }

    /** Issue #1005: the light counterpart of {@link #heavyPiece}, two parts instead of three. */
    private static ItemStack lightPiece(GameTestHelper helper, Player player, ToolConstants.Entry entry) {
        return ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_STATION.get(),
                ToolAssembly.entryOf(entry), List.of("iron", "iron"));
    }

    /** The station loaded with {@code tool} and one reagent stack, output untaken. */
    private static ToolStationMenu load(GameTestHelper helper, Player player, ItemStack tool, ItemStack reagent) {
        return load(helper, player, tool, reagent, ItemStack.EMPTY);
    }

    /**
     * The station loaded with {@code tool} and two reagent stacks in two different free slots (issue
     * #776: creative flight's end-crystal-and-nether-star combo needs a slot each), output untaken.
     */
    private static ToolStationMenu load(GameTestHelper helper, Player player, ItemStack tool,
            ItemStack firstReagent, ItemStack secondReagent) {
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(STATION, ToolStationBlockEntity.class);
        for (int i = 0; i < ToolStationMenu.INPUT_SLOTS; i++) {
            blockEntity.container().setItem(i, ItemStack.EMPTY);
        }
        blockEntity.container().setItem(0, tool);
        blockEntity.container().setItem(1, firstReagent);
        blockEntity.container().setItem(2, secondReagent);
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, blockEntity);
        menu.broadcastChanges();
        return menu;
    }

    private static ItemStack apply(GameTestHelper helper, Player player, ItemStack tool, ItemStack reagent) {
        return apply(helper, player, tool, reagent, ItemStack.EMPTY);
    }

    private static ItemStack apply(GameTestHelper helper, Player player, ItemStack tool,
            ItemStack firstReagent, ItemStack secondReagent) {
        ToolStationMenu menu = load(helper, player, tool, firstReagent, secondReagent);
        ItemStack output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
        helper.assertFalse(output.isEmpty(), "the station must apply " + firstReagent + " + " + secondReagent
                + (menu.rejection() != null ? " (" + menu.rejection().message().getString() + ")" : ""));
        menu.getSlot(ToolStationMenu.OUTPUT_SLOT).onTake(player, output);
        return output;
    }

    /**
     * Whether a worn {@code piece} lets {@code player} glide. 1.21.1 asked the stack's
     * {@code canElytraFly}; 26.1 glides on the {@code minecraft:glider} component, which the piece
     * syncs in its own inventory tick, so this ticks it once in the chest slot and asks vanilla's
     * {@code LivingEntity#canGlideUsing}, the check {@code updateFallFlying} runs.
     */
    private static boolean glides(GameTestHelper helper, Player player, ItemStack piece) {
        piece.inventoryTick(helper.getLevel(), player, EquipmentSlot.CHEST);
        return LivingEntity.canGlideUsing(piece, EquipmentSlot.CHEST);
    }

    private static void assertRefused(GameTestHelper helper, ToolStationMenu menu, String why) {
        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(), why);
        helper.assertTrue(menu.rejection() != null, "and the station must say why");
    }

    // ---------------------------------------------------------------- elytra flight

    /** An elytra grants gliding through {@code canElytraFly}; a plain (unmodified) piece never does. */
    @GameTest(template = "empty")
    public static void anElytraGrantsGlidingToTheHeavyChestplate(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack plain = heavyChestplate(helper, player);
        helper.assertTrue(!glides(helper, player, plain), "an unmodified heavy chestplate cannot glide");

        ItemStack flying = apply(helper, player, plain, new ItemStack(Items.ELYTRA));
        ModifierEntry entry = ForgeweaveModifiers.entry(flying, id("elytra_flight"));
        helper.assertTrue(entry != null && entry.level() == 1, "an elytra records level 1, got " + entry);
        helper.assertTrue(glides(helper, player, flying), "elytra flight grants gliding");
        helper.assertTrue(((ArmorPieceItem) flying.getItem()).elytraFlightTick(flying, player, 19), "flight continues past a non-multiple-of-10 tick");
        helper.succeed();
    }

    /** A Broken piece never glides, even carrying the modifier -- revoked the moment it clamps. */
    @GameTest(template = "empty")
    public static void elytraFlightIsRevokedOnceThePieceIsBroken(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack flying = apply(helper, player, heavyChestplate(helper, player), new ItemStack(Items.ELYTRA));
        helper.assertTrue(glides(helper, player, flying), "sanity: flies before breaking");
        flying.set(ForgeweaveDataComponents.BROKEN.get(), true);
        helper.assertTrue(!glides(helper, player, flying), "a Broken piece cannot glide even carrying the modifier");
        helper.succeed();
    }

    /** Issue #1005: {@code chestplateOnly()} now takes the plate chestplate (#678) too, but still refuses every tool. */
    @GameTest(template = "empty")
    public static void elytraFlightAppliesToThePlateChestplateTooButNotToTools(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack flying = apply(helper, player, plateChestplate(helper, player), new ItemStack(Items.ELYTRA));
        ModifierEntry entry = ForgeweaveModifiers.entry(flying, id("elytra_flight"));
        helper.assertTrue(entry != null && entry.level() == 1, "the plain plate chestplate takes elytra flight too, got " + entry);
        helper.assertTrue(glides(helper, player, flying), "and it glides exactly like the heavy chestplate does");

        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, STATION, "stone", "wood", "wood");
        assertRefused(helper, load(helper, player, pickaxe, new ItemStack(Items.ELYTRA)),
                "elytra flight is still armor-only");
        helper.succeed();
    }

    // ---------------------------------------------------------------- creative flight: the station recipe (#776)

    /**
     * Issue #776 (maintainer decision, supersedes #751's recipeless state): an end crystal and a
     * nether star together apply creative flight on a heavy chestplate that already has elytra
     * flight (the proposed balance from #737/#749).
     */
    @GameTest(template = "empty")
    public static void endCrystalAndNetherStarGrantCreativeFlight(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack flying = apply(helper, player, heavyChestplate(helper, player), new ItemStack(Items.ELYTRA));

        ItemStack output = apply(helper, player, flying, new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.NETHER_STAR));

        ModifierEntry entry = ForgeweaveModifiers.entry(output, id("creative_flight"));
        helper.assertTrue(entry != null && entry.level() == 1, "the combo grants creative flight level 1, got " + entry);
        helper.succeed();
    }

    /**
     * Issue #776's specificity test: a nether star ships as soulbound's reagent too, so on its own it
     * must still resolve to soulbound -- only the full end-crystal-and-nether-star combo is specific
     * enough to win creative flight.
     */
    @GameTest(template = "empty")
    public static void aLoneNetherStarStillGrantsSoulboundNotCreativeFlight(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack flying = apply(helper, player, heavyChestplate(helper, player), new ItemStack(Items.ELYTRA));

        ItemStack output = apply(helper, player, flying, new ItemStack(Items.NETHER_STAR));

        helper.assertTrue(ForgeweaveModifiers.entry(output, id("creative_flight")) == null,
                "a lone nether star must not apply creative flight -- it is not the specific combo");
        helper.assertTrue(ForgeweaveModifiers.entry(output, id("soulbound")) != null,
                "it applies soulbound instead, same as before the combo recipe existed");
        helper.succeed();
    }

    /** Creative flight glides too (#1498), but the full set flies instead: a mid-air jump must not open the wings. */
    @GameTest(template = "empty")
    public static void creativeFlightGlidesOnlyWhileTheSetCannotFly(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack chestplate = creativeChestplate(helper, player);
        player.setItemSlot(EquipmentSlot.CHEST, chestplate);
        helper.assertTrue(glides(helper, player, chestplate), "alone, the chestplate glides as it did with elytra flight");

        player.setItemSlot(EquipmentSlot.HEAD, heavyPiece(helper, player, ToolConstants.HEAVY_HELMET));
        player.setItemSlot(EquipmentSlot.LEGS, heavyPiece(helper, player, ToolConstants.HEAVY_LEGGINGS));
        ItemStack boots = heavyPiece(helper, player, ToolConstants.HEAVY_BOOTS);
        player.setItemSlot(EquipmentSlot.FEET, boots);
        helper.assertFalse(glides(helper, player, chestplate), "the full set flies, so the wings stay shut");

        boots.set(ForgeweaveDataComponents.BROKEN.get(), true);
        helper.assertTrue(glides(helper, player, chestplate), "a broken boot ends the flight, and the glide is back");
        chestplate.set(ForgeweaveDataComponents.BROKEN.get(), true);
        helper.assertFalse(glides(helper, player, chestplate), "a Broken chestplate never glides");
        helper.succeed();
    }

    // ---------------------------------------------------------------- creative flight takes elytra flight's place (#1498)

    private static ItemStack creativeChestplate(GameTestHelper helper, Player player) {
        return apply(helper, player, apply(helper, player, heavyChestplate(helper, player), new ItemStack(Items.ELYTRA)),
                new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.NETHER_STAR));
    }

    private static String rejectionKey(ToolStationMenu menu) {
        return menu.rejection().message().getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
    }

    private static ItemStack withModifiers(ItemStack piece, ModifierEntry... added) {
        ItemStack result = piece.copy();
        List<ModifierEntry> modifiers = new ArrayList<>(ForgeweaveModifiers.of(piece));
        modifiers.addAll(List.of(added));
        result.set(ForgeweaveDataComponents.MODIFIERS.get(), List.copyOf(modifiers));
        return result;
    }

    @GameTest(template = "empty")
    public static void creativeFlightTakesElytraFlightOffAndGivesItsSlotBack(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack plain = heavyChestplate(helper, player);
        int fresh = ForgeweaveModifiers.freeSlots(plain);
        ItemStack gliding = apply(helper, player, plain, new ItemStack(Items.ELYTRA));
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(gliding), fresh - 1, "free slots with elytra flight");

        ToolStationMenu menu = load(helper, player, gliding, new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.NETHER_STAR));
        ItemStack flying = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem();
        helper.assertTrue(ForgeweaveModifiers.entry(flying, id("creative_flight")) != null, "creative flight is on");
        helper.assertTrue(ForgeweaveModifiers.entry(flying, id("elytra_flight")) == null, "elytra flight is off");
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(flying), fresh - 1, "free slots with creative flight");
        // The server has no language file, so this reads the message's argument and not its text.
        List<Component> warning = StationText.replacedModifiers(gliding, flying);
        helper.assertTrue(warning.size() == 2 && warning.get(0).getContents() instanceof TranslatableContents taken
                        && taken.getKey().equals("gui.forgeweave.tool_station.takes_off")
                        && ((Component) taken.getArgs()[0]).getString()
                                .equals(ModifierApplication.name(id("elytra_flight")).getString()),
                "the station names what taking the result removes, got " + warning);
        helper.assertTrue(StationText.replacedModifiers(plain, gliding).isEmpty(), "and says nothing when nothing goes");
        helper.succeed();
    }

    /** The slot elytra flight held is the one creative flight takes, so a full piece can still upgrade. */
    @GameTest(template = "empty")
    public static void aFullPieceCanStillUpgradeToCreativeFlight(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack full = withModifiers(apply(helper, player, heavyChestplate(helper, player), new ItemStack(Items.ELYTRA)),
                new ModifierEntry(id("knockback_resistance"), 1));
        for (int i = 0; ForgeweaveModifiers.freeSlots(full) > 0; i++) {
            full = withModifiers(full, new ModifierEntry(Identifier.fromNamespaceAndPath("someaddon", "filler_" + i), 1));
        }
        int modifiers = ForgeweaveModifiers.of(full).size();
        ItemStack flying = apply(helper, player, full, new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.NETHER_STAR));
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(flying), 0, "free slots after the upgrade");
        helper.assertValueEqual(ForgeweaveModifiers.of(flying).size(), modifiers,
                "modifiers on the piece: one off, one on, everything else kept");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aPieceWithCreativeFlightRefusesElytraFlight(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack flying = creativeChestplate(helper, player);
        ToolStationMenu menu = load(helper, player, flying, new ItemStack(Items.ELYTRA));
        assertRefused(helper, menu, "elytra flight must not go under creative flight");
        helper.assertValueEqual(rejectionKey(menu), "gui.forgeweave.modifier.replaced", "the message");

        menu = load(helper, player, flying, new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.NETHER_STAR));
        assertRefused(helper, menu, "creative flight has 1 level");
        helper.assertValueEqual(rejectionKey(menu), "gui.forgeweave.modifier.max_level",
                "the second application's message, which must not ask for elytra flight again");
        helper.succeed();
    }

    /** All three reagents at once: elytra flight first, then the one that replaces it, in one craft. */
    @GameTest(template = "empty")
    public static void bothFlightsInOneCraftLeaveOnlyCreativeFlight(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack plain = heavyChestplate(helper, player);
        ItemStack flying = ModifierApplication.resolve(helper.getLevel().registryAccess(), plain, List.of(
                new ItemStack(Items.ELYTRA), new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.NETHER_STAR)))
                .orElseThrow().output();
        helper.assertValueEqual(ForgeweaveModifiers.of(flying).stream().map(ModifierEntry::id).toList(),
                List.of(id("creative_flight")), "modifiers");
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(flying), ForgeweaveModifiers.freeSlots(plain) - 1, "free slots");
        helper.succeed();
    }

    /** A chestplate from before the rule has both. Carrying it is enough to put it right, once. */
    @GameTest(template = "empty")
    public static void anOldChestplateWithBothFlightsGetsItsSlotBack(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Identifier addon = Identifier.fromNamespaceAndPath("someaddon", "anything");
        ItemStack old = withModifiers(flightChestplate(helper, player), new ModifierEntry(id("knockback_resistance"), 1),
                new ModifierEntry(addon, 2));
        old.setDamageValue(7);
        old.set(DataComponents.CUSTOM_NAME, Component.literal("Old Wings"));
        int before = ForgeweaveModifiers.freeSlots(old);

        old.inventoryTick(helper.getLevel(), player, null);

        helper.assertValueEqual(ForgeweaveModifiers.of(old), List.of(new ModifierEntry(id("creative_flight"), 1),
                new ModifierEntry(id("knockback_resistance"), 1), new ModifierEntry(addon, 2)), "modifiers left");
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(old), before + 1, "free slots");
        helper.assertValueEqual(old.getHoverName().getString(), "Old Wings", "name");
        ItemStack settled = old.copy();
        old.inventoryTick(helper.getLevel(), player, null);
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(old), ForgeweaveModifiers.freeSlots(settled),
                "free slots after a second tick");
        helper.succeed();
    }

    /** A fused level comes with a granted slot. Replacing it must take that slot along, or every round would add one. */
    @GameTest(template = "empty")
    public static void replacingAModifierNeverLeavesMoreSlotsThanAFreshPieceHas(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var registries = helper.getLevel().registryAccess();
        ItemStack plain = heavyChestplate(helper, player);
        int fresh = ForgeweaveModifiers.freeSlots(plain);

        ItemStack fused = ModifierApplication.applyLevel(registries, plain, id("elytra_flight"), 1).output();
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(fused), fresh, "free slots with a fused elytra flight");
        ItemStack flying = apply(helper, player, fused, new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.NETHER_STAR));
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(flying), fresh - 1, "free slots after replacing the fused one");
        helper.assertFalse(flying.has(ForgeweaveDataComponents.GRANTED_SLOTS.get()), "the granted slot went with it");
        helper.assertFalse(flying.has(ForgeweaveDataComponents.FUSION_LEVELS.get()), "and so did the record of the level");

        ItemStack both = withModifiers(fused, new ModifierEntry(id("creative_flight"), 1));
        int before = ForgeweaveModifiers.freeSlots(both);
        both.inventoryTick(helper.getLevel(), player, null);
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(both), before, "an old piece whose elytra flight never cost a slot");

        ItemStack fusedOver = ModifierApplication.applyLevel(registries, fused, id("creative_flight"), 1).output();
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(fusedOver), fresh, "free slots with both levels fused");
        helper.assertTrue(ModifierApplication.applyLevel(registries, fusedOver, id("elytra_flight"), 1).output().isEmpty(),
                "fusion cannot put the weaker one back either");
        helper.succeed();
    }

    /** Leveling, an embossment, a new part and a repair all leave the slots where the replacement put them. */
    @GameTest(template = "empty")
    public static void theFreedSlotSurvivesLevelsEmbossingPartsAndRepair(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack gliding = withModifiers(apply(helper, player, plateChestplate(helper, player), new ItemStack(Items.ELYTRA)),
                new ModifierEntry(Embossing.idFor(Identifier.fromNamespaceAndPath(Forgeweave.MODID, "iron")), 1));
        gliding.set(ForgeweaveDataComponents.TOOL_LEVEL.get(), new ToolLevel(1, 0, 1));
        int free = ForgeweaveModifiers.freeSlots(gliding);
        ItemStack flying = apply(helper, player, gliding, new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.NETHER_STAR));
        List<ModifierEntry> modifiers = ForgeweaveModifiers.of(flying);
        helper.assertValueEqual(modifiers.size(), 2, "creative flight and the embossment");
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(flying), free, "free slots: one back, one spent");

        ItemStack swapped = apply(helper, player, flying, ToolAssembly.part(ForgeweaveItems.PART_MAILLE.get(), "vine"));
        helper.assertValueEqual(ForgeweaveModifiers.of(swapped), modifiers, "modifiers after a new maille");
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(swapped), free, "free slots after a new maille");

        swapped.setDamageValue(50);
        ItemStack repaired = apply(helper, player, swapped, new ItemStack(Items.IRON_INGOT));
        helper.assertTrue(repaired.getDamageValue() < 50, "the station must repair it");
        helper.assertValueEqual(ForgeweaveModifiers.of(repaired), modifiers, "modifiers after a repair");
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(repaired), free, "free slots after a repair");
        helper.succeed();
    }

    /** {@code requiresElytraFlightFirst()}: the combo is still refused without elytra flight already on the piece. */
    @GameTest(template = "empty")
    public static void creativeFlightComboStillRequiresElytraFlightFirst(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack plain = heavyChestplate(helper, player);

        assertRefused(helper,
                load(helper, player, plain, new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.NETHER_STAR)),
                "the combo must not apply before elytra flight is on the same chestplate");
        helper.succeed();
    }

    /** Issue #1005: {@code chestplateOnly()} now takes the plate chestplate (#678) too, but still refuses every tool. */
    @GameTest(template = "empty")
    public static void creativeFlightComboAppliesToThePlateChestplateTooButNotToTools(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack flying = apply(helper, player, plateChestplate(helper, player), new ItemStack(Items.ELYTRA));
        ItemStack output = apply(helper, player, flying, new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.NETHER_STAR));
        ModifierEntry entry = ForgeweaveModifiers.entry(output, id("creative_flight"));
        helper.assertTrue(entry != null && entry.level() == 1,
                "the plain plate chestplate takes the creative flight combo too, got " + entry);

        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, STATION, "stone", "wood", "wood");
        assertRefused(helper,
                load(helper, player, pickaxe, new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.NETHER_STAR)),
                "creative flight is still armor-only");
        helper.succeed();
    }

    // ---------------------------------------------------------------- creative flight: the worn grant/revoke

    /**
     * A chestplate carrying both modifiers, ready to wear. Applied directly to the data component
     * (rather than through the two-station-trip combo recipe the tests above exercise) to keep these
     * {@code CreativeFlightHandler} tests -- about the worn-set grant/revoke, not the recipe -- short,
     * the same pattern every other GameTest needing a modifier with no recipe convenient to hand uses
     * (e.g. {@code BeheadingGameTests}, {@code ArmorRealPathGameTests}).
     */
    private static ItemStack flightChestplate(GameTestHelper helper, Player player) {
        return flightChestplate(helper, player, heavyChestplate(helper, player));
    }

    /** Issue #1005: same recipe as {@link #flightChestplate(GameTestHelper, Player)}, any starting piece. */
    private static ItemStack flightChestplate(GameTestHelper helper, Player player, ItemStack plainChestplate) {
        ItemStack flying = apply(helper, player, plainChestplate, new ItemStack(Items.ELYTRA));
        ItemStack both = flying.copy();
        List<ModifierEntry> modifiers = new ArrayList<>(
                both.getOrDefault(ForgeweaveDataComponents.MODIFIERS.get(), List.of()));
        modifiers.add(new ModifierEntry(id("creative_flight"), 1));
        both.set(ForgeweaveDataComponents.MODIFIERS.get(), List.copyOf(modifiers));
        return both;
    }

    private static void tick(Player player) {
        CreativeFlightHandler.onPlayerTickPost(new PlayerTickEvent.Post(player));
    }

    /** The full set requirement: three of four heavy pieces (missing boots) never grants flight. */
    @GameTest(template = "empty")
    public static void creativeFlightNeedsTheFullHeavySetWorn(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.HEAD, heavyPiece(helper, player, ToolConstants.HEAVY_HELMET));
        player.setItemSlot(EquipmentSlot.CHEST, flightChestplate(helper, player));
        player.setItemSlot(EquipmentSlot.LEGS, heavyPiece(helper, player, ToolConstants.HEAVY_LEGGINGS));
        tick(player);
        helper.assertTrue(!CreativeFlightHandler.isGranted(player), "missing the boots must refuse flight");
        helper.assertTrue(!player.getAbilities().mayfly, "and never touch mayfly");

        player.setItemSlot(EquipmentSlot.FEET, heavyPiece(helper, player, ToolConstants.HEAVY_BOOTS));
        tick(player);
        helper.assertTrue(CreativeFlightHandler.isGranted(player), "the full set must grant flight");
        helper.assertTrue(player.getAbilities().mayfly, "and mayfly must follow");
        helper.succeed();
    }

    /**
     * Issue #1005: {@code wearsFullCreativeFlightSet} dropped its {@code isHeavy()} check, so a set
     * mixing light and heavy pieces -- not just an all-heavy or all-light one -- grants flight too.
     */
    @GameTest(template = "empty")
    public static void creativeFlightNeedsTheFullSetWornRegardlessOfWeight(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.HEAD, lightPiece(helper, player, ToolConstants.HELMET));
        player.setItemSlot(EquipmentSlot.CHEST, flightChestplate(helper, player, plateChestplate(helper, player)));
        player.setItemSlot(EquipmentSlot.LEGS, heavyPiece(helper, player, ToolConstants.HEAVY_LEGGINGS));
        player.setItemSlot(EquipmentSlot.FEET, lightPiece(helper, player, ToolConstants.BOOTS));
        tick(player);
        helper.assertTrue(CreativeFlightHandler.isGranted(player), "a mixed light/heavy full set must grant flight too");
        helper.assertTrue(player.getAbilities().mayfly, "and mayfly must follow");
        helper.succeed();
    }

    private static ItemStack levityPiece(GameTestHelper helper, Player player, ToolConstants.Entry entry) {
        ItemStack piece = lightPiece(helper, player, entry);
        piece.set(ForgeweaveDataComponents.TRAITS.get(), List.of(id("gravitite_levity")));
        return piece;
    }

    private static void assertFlyingSpeed(GameTestHelper helper, Player player, float expected, String when) {
        FlightSpeedHandler.onPlayerTickPost(new PlayerTickEvent.Post(player));
        float speed = player.getAbilities().getFlyingSpeed();
        helper.assertTrue(Math.abs(speed - expected) < 1.0E-5F, when + ": expected flying speed " + expected + ", got " + speed);
    }

    /** Gravitite levity: 15% per worn piece on the speed a player's flight reads, and all of it given back. */
    @GameTest(template = "empty")
    public static void levityMakesPlayerFlightFaster(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(player.getAttribute(Attributes.FLYING_SPEED) == null,
                "players have the flying_speed attribute now, so check that flight does not count levity twice");
        assertFlyingSpeed(helper, player, 0.05F, "nothing worn");
        player.setItemSlot(EquipmentSlot.HEAD, levityPiece(helper, player, ToolConstants.HELMET));
        assertFlyingSpeed(helper, player, 0.0575F, "1 piece");
        player.setItemSlot(EquipmentSlot.CHEST, levityPiece(helper, player, ToolConstants.CHESTPLATE));
        player.setItemSlot(EquipmentSlot.LEGS, levityPiece(helper, player, ToolConstants.LEGGINGS));
        player.setItemSlot(EquipmentSlot.FEET, levityPiece(helper, player, ToolConstants.BOOTS));
        assertFlyingSpeed(helper, player, 0.08F, "full set");
        assertFlyingSpeed(helper, player, 0.08F, "a second tick must not stack");

        // Saved and loaded, as on a logout in the armor: abilities and what was applied travel together.
        CompoundTag saved = GameTestCompat.save(player);
        Player back = helper.makeMockPlayer(GameType.SURVIVAL);
        GameTestCompat.load(back, saved);
        assertFlyingSpeed(helper, back, 0.08F, "back after a relog");
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            back.setItemSlot(slot, ItemStack.EMPTY);
        }
        assertFlyingSpeed(helper, back, 0.05F, "all taken off");
        helper.succeed();
    }

    /** A speed something else set while the armor was on is the new base, not something to undo. */
    @GameTest(template = "empty")
    public static void levityKeepsAFlyingSpeedAnotherModSet(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.HEAD, levityPiece(helper, player, ToolConstants.HELMET));
        assertFlyingSpeed(helper, player, 0.0575F, "1 piece");
        player.getAbilities().setFlyingSpeed(0.1F);
        assertFlyingSpeed(helper, player, 0.1F, "set by another mod");
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        assertFlyingSpeed(helper, player, 0.1F, "armor off");
        helper.succeed();
    }

    /** A chestplate without the modifier never grants flight, even under a full heavy set. */
    @GameTest(template = "empty")
    public static void aPlainHeavySetNeverGrantsCreativeFlight(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (ToolConstants.Entry entry : ToolConstants.HEAVY_ARMOR) {
            ItemStack stack = heavyPiece(helper, player, entry);
            player.setItemSlot(((ArmorPieceItem) stack.getItem()).getEquipmentSlot(), stack);
        }
        tick(player);
        helper.assertTrue(!CreativeFlightHandler.isGranted(player), "no piece carries creative flight");
        helper.succeed();
    }

    /** Revoked the tick after a piece is removed, and again the tick after a worn piece breaks. */
    @GameTest(template = "empty")
    public static void creativeFlightIsRevokedWhenAPieceIsRemovedOrBreaks(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.HEAD, heavyPiece(helper, player, ToolConstants.HEAVY_HELMET));
        player.setItemSlot(EquipmentSlot.CHEST, flightChestplate(helper, player));
        player.setItemSlot(EquipmentSlot.LEGS, heavyPiece(helper, player, ToolConstants.HEAVY_LEGGINGS));
        player.setItemSlot(EquipmentSlot.FEET, heavyPiece(helper, player, ToolConstants.HEAVY_BOOTS));
        tick(player);
        helper.assertTrue(CreativeFlightHandler.isGranted(player), "sanity: the full set grants flight");

        player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        tick(player);
        helper.assertTrue(!CreativeFlightHandler.isGranted(player), "removing one piece must revoke flight");
        helper.assertTrue(!player.getAbilities().mayfly && !player.getAbilities().flying,
                "and turn mayfly/flying back off");

        ItemStack boots = heavyPiece(helper, player, ToolConstants.HEAVY_BOOTS);
        player.setItemSlot(EquipmentSlot.FEET, boots);
        tick(player);
        helper.assertTrue(CreativeFlightHandler.isGranted(player), "re-equipping must grant flight again");

        boots.set(ForgeweaveDataComponents.BROKEN.get(), true);
        tick(player);
        helper.assertTrue(!CreativeFlightHandler.isGranted(player), "a broken worn piece must revoke flight too");
        helper.succeed();
    }

    /** Never touches a creative or spectator player's own flight. */
    @GameTest(template = "empty")
    public static void creativeModePlayersAreNeverManagedByTheHandler(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        player.getAbilities().mayfly = true;
        tick(player);
        helper.assertTrue(!CreativeFlightHandler.isGranted(player), "a creative player is never tracked");
        helper.assertTrue(player.getAbilities().mayfly, "and their own mayfly is left alone");
        helper.succeed();
    }
}
