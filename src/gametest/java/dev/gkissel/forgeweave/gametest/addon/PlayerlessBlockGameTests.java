package dev.gkissel.forgeweave.gametest.addon;

import static dev.gkissel.forgeweave.gametest.addon.PlayerlessSmithingGameTests.assertRefusal;
import static dev.gkissel.forgeweave.gametest.addon.PlayerlessSmithingGameTests.assertSame;
import static dev.gkissel.forgeweave.gametest.addon.PlayerlessSmithingGameTests.assertSameItems;
import static dev.gkissel.forgeweave.gametest.addon.PlayerlessSmithingGameTests.id;
import static dev.gkissel.forgeweave.gametest.addon.PlayerlessSmithingGameTests.item;
import static dev.gkissel.forgeweave.gametest.addon.PlayerlessSmithingGameTests.with;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.smithing.Flow;
import dev.gkissel.forgeweave.api.smithing.ForgeweaveSmithing;
import dev.gkissel.forgeweave.api.smithing.ItemMoving;
import dev.gkissel.forgeweave.api.smithing.SmelteryState;
import dev.gkissel.forgeweave.api.smithing.StationResult;
import dev.gkissel.forgeweave.api.smithing.Stations;
import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.menu.ModifierWorktableMenu;
import dev.gkissel.forgeweave.menu.StationMenu;
import dev.gkissel.forgeweave.menu.StencilTableMenu;
import dev.gkissel.forgeweave.modifier.ModifierEntry;

/** Issue #1510: the other blocks a player clicks around a smeltery, worked with no player. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class PlayerlessBlockGameTests {
    private static final BlockPos POS = new BlockPos(1, 2, 1);
    private static final BlockPos OTHER = new BlockPos(3, 1, 3);
    // The rig of PlayerlessSmithingGameTests#buildSmeltery.
    private static final BlockPos CORE = new BlockPos(0, 2, 1);
    private static final BlockPos DRAIN = new BlockPos(4, 2, 2);
    private static final BlockPos CASTER = new BlockPos(2, 2, 4);
    private static final BlockPos HUB = new BlockPos(3, 2, 4);

    private static final String NOTHING = "gui.forgeweave.playerless.nothing_to_make";

    // ------------------------------------------------------------------ the stations with buttons

    /** Every pattern it offers, out of a blank one and out of a cut one. */
    @GameTest(template = "empty")
    public static void theStencilTableCutsWhatThePlayerCuts(GameTestHelper helper) {
        ItemStack blanks = new ItemStack(item("pattern_blank"), 3);
        ResourceLocation pickaxe = id("pattern_pickaxe_head");
        ResourceLocation shovel = id("pattern_shovel_head");
        List<ResourceLocation> choices = choices(helper, blanks);
        helper.assertTrue(choices.contains(pickaxe) && choices.size() == StencilTableMenu.PATTERNS.size(), "the patterns: " + choices);
        for (ResourceLocation choice : choices) {
            StationResult cut = stencil(helper, choice, blanks);
            helper.assertTrue(cut.action() == StationResult.Action.MAKE_PATTERN && BuiltInRegistries.ITEM.getKey(cut.output().getItem()).equals(choice)
                    && cut.used().equals(List.of(1)), "one blank for " + choice + ", got " + cut);
        }
        helper.assertTrue(stencil(helper, shovel, new ItemStack(item("pattern_pickaxe_head"))).succeeded(), "a cut one can be cut again");
        with(ForgeweaveConfig.REUSE_STENCILS, false,
                () -> assertRefusal(helper, stencil(helper, shovel, new ItemStack(item("pattern_pickaxe_head"))), NOTHING));
        assertRefusal(helper, stencil(helper, null, blanks), NOTHING);
        assertRefusal(helper, stencil(helper, id("steel_ingot"), blanks), NOTHING);
        assertRefusal(helper, stencil(helper, shovel, new ItemStack(Items.PAPER)), NOTHING);
        assertRefusal(helper, stencil(helper, shovel, ItemStack.EMPTY), NOTHING);
        with(ForgeweaveConfig.HARVEST_TOOLS, false, () -> {
            assertRefusal(helper, stencil(helper, pickaxe, blanks), "gui.forgeweave.tool_station.family_disabled");
            helper.assertFalse(choices(helper, blanks).contains(pickaxe), "not on offer");
        });
        helper.succeed();
    }

    /** Levels come off with the slot and the dry sponge back, modifiers move both ways, and their looks can be hidden. */
    @GameTest(template = "empty")
    public static void theModifierWorktableDoesWhatItDoesForThePlayer(GameTestHelper helper) {
        ItemStack plain = PlayerlessSmithingGameTests.built(helper, id("broadsword"), "steel", "steel", "steel");
        ItemStack hasty = modified(helper, plain, new ItemStack(Items.REDSTONE, 50));
        ItemStack sword = modified(helper, hasty, new ItemStack(Items.QUARTZ, 10));
        ItemStack none = ItemStack.EMPTY;
        ItemStack sponge = new ItemStack(Items.WET_SPONGE, 2);
        ItemStack compass = new ItemStack(Items.COMPASS);
        List<ResourceLocation> modifiers = List.of(id("haste"), id("sharpness"));
        for (ItemStack reagent : List.of(sponge, compass)) {
            helper.assertTrue(worktableChoices(helper, sword, reagent).equals(modifiers), "both, got " + worktableChoices(helper, sword, reagent));
        }
        for (ResourceLocation modifier : modifiers) {
            StationResult removed = worktable(helper, modifier, sword, sponge);
            helper.assertTrue(removed.action() == StationResult.Action.REWORK_MODIFIERS && removed.used().equals(List.of(1, 1))
                    && removed.returned().size() == 1 && removed.returned().getFirst().is(Items.SPONGE), "the sponge comes back dry: " + removed);
            helper.assertTrue(worktable(helper, modifier, sword, none, sponge).used().equals(List.of(1, 0, 1)), "from the other slot");
            StationResult onward = worktable(helper, modifier, sword, compass);
            helper.assertTrue(onward.used().equals(List.of(1, 0)) && onward.returned().isEmpty(), "a compass isn't used up: " + onward);
            helper.assertTrue(worktable(helper, modifier, sword, none, compass).succeeded(), "and back");
        }
        StationResult hidden = worktable(helper, null, sword, new ItemStack(Items.PAPER, 3));
        helper.assertTrue(hidden.succeeded() && worktable(helper, null, hidden.output(), new ItemStack(Items.GLASS)).succeeded(), "hidden and shown");

        assertRefusal(helper, worktable(helper, null, sword, new ItemStack(Items.GLASS)), NOTHING);
        assertRefusal(helper, worktable(helper, null, sword, sponge), NOTHING);
        assertRefusal(helper, worktable(helper, id("silky"), sword, sponge), NOTHING);
        assertRefusal(helper, worktable(helper, null, sword), NOTHING);
        assertRefusal(helper, worktable(helper, id("haste"), sword, sponge, new ItemStack(Items.STICK)), NOTHING);
        assertRefusal(helper, worktable(helper, id("haste"), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.PAPER)), NOTHING);
        assertRefusal(helper, worktable(helper, id("haste"), plain, sponge), "gui.forgeweave.worktable.no_modifiers");
        assertRefusal(helper, worktable(helper, id("haste"), hasty, compass), "gui.forgeweave.worktable.not_enough_modifiers");
        with(ForgeweaveConfig.MODIFIER_WORKTABLE, false,
                () -> assertRefusal(helper, worktable(helper, id("haste"), sword, sponge), "gui.forgeweave.worktable.disabled"));
        helper.succeed();
    }

    // ------------------------------------------------------------------ blocks to click

    /** Closed again in the middle, it lets the 144 mB on their way land and no more. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aFaucetOpensAndCloses(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Stations stations = ForgeweaveSmithing.stations();
        BlockPos faucet = helper.absolutePos(POS);
        helper.setBlock(POS.west(), ForgeweaveBlocks.SEARED_TANK.get());
        helper.setBlock(POS.below(), ForgeweaveBlocks.SEARED_TANK.get());
        helper.setBlock(POS, ForgeweaveBlocks.FAUCET.get().defaultBlockState().setValue(FaucetBlock.FACING, Direction.WEST));
        helper.assertFalse(stations.setPouring(level, faucet, true), "nothing to pour");
        Pipes.fill(helper, POS.west(), new FluidStack(Fluids.LAVA, 1000));
        helper.assertTrue(stations.setPouring(level, faucet, true) && stations.setPouring(level, faucet, true)
                && stations.isPouring(level, faucet), "open, and still open when told twice");
        helper.assertTrue(stations.setPouring(level, faucet, false) && stations.isPouring(level, faucet), "the last of it is on its way");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(stations.isPouring(level, faucet), "it still pours"))
                .thenExecute(() -> {
                    helper.assertValueEqual(Pipes.firstFluid(helper, POS.below()).getAmount(), 144, "lava below");
                    helper.assertValueEqual(Pipes.firstFluid(helper, POS.west()).getAmount(), 1000 - 144, "lava behind");
                    helper.assertTrue(stations.setPouring(level, faucet, false) && !stations.isPouring(level, faucet), "closed stays closed");
                })
                .thenSucceed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void alloyingIsSwitchedOffAndOn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Stations stations = ForgeweaveSmithing.stations();
        BlockPos core = helper.absolutePos(CORE);
        Fluid steel = PlayerlessSmithingGameTests.fluid("molten_steel");
        PlayerlessSmithingGameTests.buildSmeltery(helper);
        helper.assertTrue(smeltery(helper).alloying(), "a smeltery alloys as it is placed");
        with(ForgeweaveConfig.SMELTERY, false,
                () -> helper.assertFalse(stations.setAlloying(level, core, false), "switched off on this server"));
        helper.assertTrue(smeltery(helper).alloying() && stations.setAlloying(level, core, false) && stations.setAlloying(level, core, false)
                && !smeltery(helper).alloying(), "off, and still off when told twice");
        Pipes.fill(helper, DRAIN, new FluidStack(PlayerlessSmithingGameTests.fluid("molten_iron"), 144));
        Pipes.fill(helper, DRAIN, new FluidStack(PlayerlessSmithingGameTests.fluid("molten_carbon"), 72));
        helper.startSequence().thenIdle(60).thenExecute(() -> {
            helper.assertValueEqual(smeltery(helper).fluids().size(), 2, "fluids side by side");
            helper.assertTrue(stations.setAlloying(level, core, true) && smeltery(helper).alloying(), "on again");
        }).thenWaitUntil(() -> helper.assertValueEqual(PlayerlessSmithingGameTests.amount(smeltery(helper), steel), 144, "steel")).thenSucceed();
    }

    /** A channel's sides, checked by what flows where, and the sides of a Caster and a Hub by what a pipe finds there. */
    @GameTest(template = "smeltery", timeoutTicks = 200)
    public static void sidesOpenAndClose(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Stations stations = ForgeweaveSmithing.stations();
        BlockPos channel = new BlockPos(9, 2, 9);
        BlockPos at = helper.absolutePos(channel);
        helper.setBlock(channel, ForgeweaveBlocks.SEARED_CHANNEL.get());
        helper.setBlock(channel.east(), ForgeweaveBlocks.SEARED_TANK.get());
        helper.setBlock(channel.below(), ForgeweaveBlocks.SEARED_TANK.get());
        for (Flow flow : List.of(Flow.IN, Flow.CLOSED, Flow.OUT)) {
            helper.assertTrue(stations.setFlow(level, at, Direction.EAST, flow)
                    && stations.flow(level, at, Direction.EAST).orElseThrow() == flow, "east " + flow);
        }
        helper.assertTrue(stations.setFlow(level, at, Direction.DOWN, Flow.OUT)
                && stations.flow(level, at, Direction.DOWN).orElseThrow() == Flow.OUT
                && stations.setFlow(level, at, Direction.DOWN, Flow.CLOSED), "the bottom opens and shuts");
        helper.assertFalse(stations.setFlow(level, at, Direction.DOWN, Flow.IN) || stations.setFlow(level, at, Direction.UP, Flow.OUT)
                || stations.setFlow(level, at, Direction.NORTH, Flow.OUT) || stations.setFlow(level, at, Direction.EAST, Flow.IN_AND_OUT),
                "not from below, not at the top, not into thin air, and not both ways");
        helper.assertTrue(stations.setFlow(level, at, Direction.NORTH, Flow.CLOSED), "shut it can always be");
        Pipes.fill(helper, channel, new FluidStack(Fluids.WATER, 30));

        PlayerlessSmithingGameTests.buildSmeltery(helper);
        helper.setBlock(HUB, ForgeweaveBlocks.CASTER_HUB.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        helper.startSequence().thenWaitUntil(() -> {
            helper.assertValueEqual(Pipes.firstFluid(helper, channel.east()).getAmount(), 30, "water in the tank to the east");
            helper.assertTrue(Pipes.firstFluid(helper, channel.below()).isEmpty(), "none below");
        }).thenWaitUntil(() -> helper.assertFalse(stations.setFlow(level, helper.absolutePos(HUB), Direction.NORTH, Flow.IN),
                "the side that looks into the smeltery isn't the Hub's to set")).thenExecute(() -> {
            for (BlockPos block : List.of(CASTER, HUB)) {
                BlockPos pos = helper.absolutePos(block);
                helper.assertFalse(stations.setFlow(level, pos, Direction.NORTH, Flow.IN), "nothing to set inside");
                for (Flow flow : Flow.values()) {
                    helper.assertTrue(stations.setFlow(level, pos, Direction.SOUTH, flow)
                            && stations.flow(level, pos, Direction.SOUTH).orElseThrow() == flow, "the front " + flow);
                    helper.assertTrue(Pipes.reachItems(helper, block, Direction.SOUTH) == (flow != Flow.CLOSED), "a pipe at the front " + flow);
                }
                helper.assertTrue(stations.itemMoving(level, pos).orElseThrow().equals(new ItemMoving(false, true, false)), "as placed");
                helper.assertTrue(stations.setItemMoving(level, pos, new ItemMoving(true, false, true)), "set");
                helper.assertTrue(stations.itemMoving(level, pos).orElseThrow().equals(new ItemMoving(true, false, block == HUB)), "and read");
            }
        }).thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void tanksAndRacksTakeAHandToo(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Stations stations = ForgeweaveSmithing.stations();
        BlockPos pos = helper.absolutePos(POS);
        helper.setBlock(POS, ForgeweaveBlocks.ENERGIZED_TANK.get());
        helper.assertTrue(!stations.isOverdriven(level, pos) && stations.setOverdrive(level, pos, true) && stations.setOverdrive(level, pos, true)
                && stations.isOverdriven(level, pos), "overdrive on");
        with(ForgeweaveConfig.ENERGIZED_TANK, false, () -> helper.assertFalse(stations.setOverdrive(level, pos, false), "switched off on this server"));
        helper.assertTrue(stations.isOverdriven(level, pos) && stations.setOverdrive(level, pos, false) && !stations.isOverdriven(level, pos),
                "and off again");

        helper.setBlock(POS, ForgeweaveBlocks.DRYING_RACK.get());
        helper.assertTrue(stations.takeByHand(level, pos, false).isEmpty(), "an empty rack");
        helper.assertTrue(Pipes.put(helper, POS, new ItemStack(Items.CHICKEN)).isEmpty(), "chicken to dry");
        helper.assertTrue(Pipes.takeAnything(helper, POS).isEmpty() && stations.takeByHand(level, pos, true).is(Items.CHICKEN)
                && stations.takeByHand(level, pos, false).is(Items.CHICKEN) && stations.takeByHand(level, pos, false).isEmpty(),
                "raw, only a hand gets it back");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 200)
    public static void aReservoirPoursWhatItIsTold(GameTestHelper helper) {
        Stations stations = ForgeweaveSmithing.stations();
        BlockPos drain = new BlockPos(2, 2, 1);
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(2, 3, 2))) {
            if (!pos.equals(new BlockPos(1, 2, 1))) {
                helper.setBlock(pos, ForgeweaveBlocks.SEARED_BRICKS.get());
            }
        }
        helper.setBlock(drain, ForgeweaveBlocks.SEARED_DRAIN.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        helper.setBlock(CORE, ForgeweaveBlocks.SEARED_RESERVOIR_CONTROLLER.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.WEST));
        Fluid iron = PlayerlessSmithingGameTests.fluid("molten_iron");
        Fluid gold = PlayerlessSmithingGameTests.fluid("molten_gold");
        helper.assertTrue(Pipes.fill(helper, drain, new FluidStack(iron, 100)) == 100 && Pipes.fill(helper, drain, new FluidStack(gold, 100)) == 100,
                "it stands and holds both");
        for (Fluid fluid : List.of(gold, iron)) {
            helper.assertTrue(stations.pourFirst(helper.getLevel(), helper.absolutePos(CORE), fluid)
                    && Pipes.firstFluid(helper, drain).is(fluid), fluid + " first");
        }
        helper.assertFalse(stations.pourFirst(helper.getLevel(), helper.absolutePos(CORE), Fluids.LAVA), "it holds no lava");
        helper.succeed();
    }

    // ------------------------------------------------------------------ both ways side by side

    private static StationResult stencil(GameTestHelper helper, @Nullable ResourceLocation choice, ItemStack input) {
        helper.setBlock(OTHER, ForgeweaveBlocks.STENCIL_TABLE.get());
        return sameAsThePlayer(helper, StencilTableMenu.OUTPUT_SLOT, choice, List.of(input));
    }

    private static StationResult worktable(GameTestHelper helper, @Nullable ResourceLocation choice, ItemStack tool, ItemStack... reagents) {
        helper.setBlock(OTHER, ForgeweaveBlocks.MODIFIER_WORKTABLE.get());
        List<ItemStack> inputs = new ArrayList<>(List.of(reagents));
        inputs.addFirst(tool);
        return sameAsThePlayer(helper, ModifierWorktableMenu.RESULT_SLOT, choice, inputs);
    }

    /**
     * Puts the inputs into the screen's slots, presses the button, takes the result, and wants the same of the
     * API: the output, what is left of the inputs, what comes back, and the words when there is nothing.
     */
    private static StationResult sameAsThePlayer(GameTestHelper helper, int outputSlot, @Nullable ResourceLocation choice, List<ItemStack> inputs) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(OTHER);
        StationMenu menu = (StationMenu) ((MenuProvider) helper.getLevel().getBlockEntity(pos)).createMenu(0, player.getInventory(), player);
        List<Slot> slots = IntStream.range(0, inputs.size()).mapToObj(menu::getSlot).toList();
        boolean fits = IntStream.range(0, inputs.size()).allMatch(slot -> inputs.get(slot).isEmpty() || slots.get(slot).mayPlace(inputs.get(slot)));
        if (fits) {
            IntStream.range(0, inputs.size()).forEach(slot -> slots.get(slot).set(inputs.get(slot).copy()));
        }
        List<ResourceLocation> buttons = menu instanceof ModifierWorktableMenu worktable
                ? worktable.options().stream().map(ModifierEntry::id).toList()
                : StencilTableMenu.PATTERNS.stream().map(pattern -> BuiltInRegistries.ITEM.getKey(pattern.get())).toList();
        if (choice != null && buttons.contains(choice)) {
            menu.clickMenuButton(player, buttons.indexOf(choice));
        }
        menu.broadcastChanges();
        ItemStack output = PlayerlessSmithingGameTests.takeFrom(menu, outputSlot, player);

        // The player's items are out of the station by now, or stay in it, and the API must not mind either way.
        List<ItemStack> mine = PlayerlessSmithingGameTests.copies(inputs.toArray(ItemStack[]::new));
        Stations stations = ForgeweaveSmithing.stations();
        StationResult simulated = stations.work(helper.getLevel(), pos, mine, choice, null, true);
        assertSameItems(helper, mine, inputs, "a simulation");
        StationResult done = stations.work(helper.getLevel(), pos, mine, choice, null, false);
        assertSame(helper, done.output(), simulated.output(), "simulated and done");
        assertSame(helper, done.output(), output, "the API's and the player's");
        assertSameItems(helper, mine, fits ? slots.stream().map(Slot::getItem).toList() : inputs, "what is left of the inputs");
        assertSameItems(helper, done.returned(), IntStream.range(0, player.getInventory().getContainerSize())
                .mapToObj(player.getInventory()::getItem).filter(stack -> !stack.isEmpty()).toList(), "what comes back");
        helper.assertTrue(done.succeeded() == !output.isEmpty() && done.succeeded() == (done.refusal() == null), "one or the other: " + done);
        if (!done.succeeded() && menu instanceof ModifierWorktableMenu worktable && worktable.outcome().rejection() != null) {
            helper.assertTrue(worktable.outcome().rejection().equals(done.refusal()), "the player's words, got " + done.refusal());
        }
        slots.forEach(slot -> slot.set(ItemStack.EMPTY));
        return done;
    }

    private static List<ResourceLocation> choices(GameTestHelper helper, ItemStack input) {
        helper.setBlock(OTHER, ForgeweaveBlocks.STENCIL_TABLE.get());
        return ForgeweaveSmithing.stations().choices(helper.getLevel(), helper.absolutePos(OTHER), List.of(input));
    }

    private static List<ResourceLocation> worktableChoices(GameTestHelper helper, ItemStack tool, ItemStack reagent) {
        helper.setBlock(OTHER, ForgeweaveBlocks.MODIFIER_WORKTABLE.get());
        return ForgeweaveSmithing.stations().choices(helper.getLevel(), helper.absolutePos(OTHER), List.of(tool, reagent));
    }

    private static ItemStack modified(GameTestHelper helper, ItemStack tool, ItemStack reagent) {
        StationResult made = PlayerlessSmithingGameTests.work(helper, true, List.of(tool.copy(), reagent), false);
        helper.assertTrue(made.succeeded(), "a modifier from " + reagent + ": " + made);
        return made.output();
    }

    private static SmelteryState smeltery(GameTestHelper helper) {
        return ForgeweaveSmithing.stations().smeltery(helper.getLevel(), helper.absolutePos(CORE)).orElseThrow();
    }

    private PlayerlessBlockGameTests() {}
}
