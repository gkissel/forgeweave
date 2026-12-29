package dev.gkissel.forgeweave.gametest.addon;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.smithing.CasterState;
import dev.gkissel.forgeweave.api.smithing.Flow;
import dev.gkissel.forgeweave.api.smithing.ForgeweaveSmithing;
import dev.gkissel.forgeweave.api.smithing.Gear;
import dev.gkissel.forgeweave.api.smithing.GearInfo;
import dev.gkissel.forgeweave.api.smithing.GearType;
import dev.gkissel.forgeweave.api.smithing.ItemMoving;
import dev.gkissel.forgeweave.api.smithing.Melting;
import dev.gkissel.forgeweave.api.smithing.PartInfo;
import dev.gkissel.forgeweave.api.smithing.SmelteryState;
import dev.gkissel.forgeweave.api.smithing.StationResult;
import dev.gkissel.forgeweave.api.smithing.Stations;
import dev.gkissel.forgeweave.api.tool.ToolDefinition;
import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.PartBuilderBlockEntity;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.gametest.GameTest;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.PartBuilderMenu;
import dev.gkissel.forgeweave.menu.StationMenu;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.tool.ToolLevel;

/**
 * Issue #1510: the smeltery, the Casters and the stations at work with no player.
 *
 * <p>{@link #aVillagerSmithsFromRawIronToARepairedSword} has no player at all and touches Forgeweave through
 * the api package and the block capabilities only. The tests that do have a mock player use it for the other
 * side of a comparison: the same inputs go through the real menu, and both have to end up with the same items.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class PlayerlessSmithingGameTests {
    // A 3x3x1 smeltery with its core in the -X wall, as the seared Caster's own tests build it.
    private static final BlockPos CORE = new BlockPos(0, 2, 1);
    private static final BlockPos FUEL = new BlockPos(1, 2, 0);
    private static final BlockPos DRAIN = new BlockPos(4, 2, 2);
    private static final BlockPos CASTER = new BlockPos(2, 2, 4);
    private static final BlockPos FAUCET = new BlockPos(5, 2, 2);
    private static final BlockPos TABLE = new BlockPos(5, 1, 2);
    private static final BlockPos DUCT = new BlockPos(4, 2, 3);
    private static final BlockPos DUCT_FAUCET = new BlockPos(5, 2, 3);
    private static final BlockPos DUCT_TABLE = new BlockPos(5, 1, 3);
    private static final BlockPos STATION = new BlockPos(7, 1, 2);
    private static final BlockPos FORGE = new BlockPos(7, 1, 4);

    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final BlockPos OTHER = new BlockPos(3, 1, 3);

    private static final Identifier STEEL = id("steel");
    private static final Identifier BROADSWORD = id("broadsword");
    private static final Identifier DAGGER = id("dagger");
    private static final Identifier CLEAVER = id("cleaver");
    private static final Identifier PICKAXE = id("pickaxe");

    private static final int INGOT = 144;

    // ------------------------------------------------------------------ from ore to repaired sword

    /**
     * 9 raw iron are 1944 mB in a Standard Core and 14 coal are 1008. Together they make 1944 mB of steel. The
     * casting tables get 3 ingots' worth of that for the two blades, one through a drain and one through a duct.
     * The Caster makes the other 10 ingots, and 72 mB stay in the tank.
     */
    @GameTest(template = "smeltery", timeoutTicks = 12000)
    public static void aVillagerSmithsFromRawIronToARepairedSword(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Stations stations = ForgeweaveSmithing.stations();
        Gear gear = ForgeweaveSmithing.gear();
        BlockPos core = helper.absolutePos(CORE);
        BlockPos caster = helper.absolutePos(CASTER);
        BlockPos table = helper.absolutePos(TABLE);
        Fluid iron = fluid("molten_iron");
        Fluid carbon = fluid("molten_carbon");
        Fluid steel = fluid("molten_steel");

        buildSmeltery(helper);
        castingRow(helper);
        helper.setBlock(STATION, ForgeweaveBlocks.TOOL_STATION.get());
        helper.setBlock(FORGE, ForgeweaveBlocks.TOOL_FORGE.get());
        Villager smith = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, new BlockPos(6, 1, 3));
        SimpleContainer bag = smith.getInventory();
        bag.addItem(new ItemStack(Items.RAW_IRON, 9));
        bag.addItem(new ItemStack(Items.COAL, 14));

        SmelteryState cold = stations.smeltery(level, core).orElseThrow();
        helper.assertTrue(cold.formed(), "the smeltery must stand: " + cold.status().getString());
        helper.assertTrue(cold.temperature() > 0 && cold.fuel().is(Fluids.LAVA) && cold.fluids().isEmpty(),
                "lava to burn and nothing molten, got " + cold);
        Melting ore = stations.melting(level, core, new ItemStack(Items.RAW_IRON)).orElseThrow();
        helper.assertTrue(ore.hotEnough() && ore.fluids().getFirst().is(iron) && ore.fluids().getFirst().getAmount() == 216,
                "raw iron at 1.5x on lava, got " + ore);

        GameTestSequence work = helper.startSequence()
                .thenWaitUntil(() -> {
                    store(helper, CORE, bag);
                    helper.assertTrue(bag.isEmpty(), "ore and coal still to go in: " + bag);
                })
                .thenWaitUntil(() -> {
                    SmelteryState now = stations.smeltery(level, core).orElseThrow();
                    helper.assertTrue(amount(now, steel) == 1944 && amount(now, iron) == 0 && amount(now, carbon) == 36,
                            "1944 mB of steel, with 36 of carbon left, got " + now);
                    helper.assertTrue(now.slots().size() == 9 && now.slots().stream().allMatch(slot -> slot.item().isEmpty()),
                            "nothing left in the slots");
                })
                // The sword blade: a cast on the table, and the faucet open.
                .thenExecute(() -> {
                    helper.assertTrue(stations.pourFirst(level, core, steel), "the smeltery holds steel");
                    helper.assertFalse(stations.pourFirst(level, core, fluid("molten_gold")), "it holds no gold");
                    helper.assertTrue(Pipes.firstFluid(helper, DRAIN).is(steel), "steel pours first");
                    PartInfo blade = gear.part(level, id("sword_blade")).orElseThrow();
                    helper.assertTrue(blade.cost() == 2 * INGOT && blade.materials().contains(STEEL), "a sword blade: " + blade);
                    helper.assertTrue(Pipes.put(helper, TABLE, cast(helper, "sword_blade")).isEmpty(), "the cast lies on the table");
                    helper.assertFalse(stations.isPouring(level, helper.absolutePos(FAUCET)), "not yet");
                    helper.assertTrue(stations.setPouring(level, helper.absolutePos(FAUCET), true)
                            && stations.isPouring(level, helper.absolutePos(FAUCET)), "it pours");
                    helper.assertTrue(stations.takeByHand(level, table, false).isEmpty(), "too hot to touch");
                })
                .thenWaitUntil(() -> take(helper, TABLE, bag, id("sword_blade"), 1))
                // The cast comes off again, which no hopper can do, and makes room for the next one.
                .thenExecute(() -> {
                    helper.assertFalse(stations.isPouring(level, helper.absolutePos(FAUCET)), "a full table stops the faucet");
                    helper.assertTrue(Pipes.takeAnything(helper, TABLE).isEmpty(), "a hopper leaves the cast there");
                    helper.assertTrue(stations.takeByHand(level, table, true).is(item("cast_sword_blade"))
                            && bag.addItem(stations.takeByHand(level, table, false)).isEmpty(), "his cast back");
                    helper.assertTrue(stations.takeByHand(level, table, false).isEmpty() && Pipes.put(helper, TABLE,
                            cast(helper, "knife_blade")).isEmpty(), "an empty table takes another");
                    helper.assertTrue(bag.addItem(stations.takeByHand(level, table, false)).isEmpty(), "which he takes along as well");
                })
                // The knife blade through a duct. It passes what its bucket holds, whatever else pours first.
                .thenExecute(() -> {
                    helper.assertTrue(Pipes.firstFluid(helper, DUCT).isEmpty(), "a duct without a filter passes nothing");
                    ItemStack filter = Pipes.fillBucket(helper, DRAIN);
                    helper.assertTrue(filter.is(item("molten_steel_bucket")) && Pipes.put(helper, DUCT, filter).isEmpty(), "a bucket of steel");
                    helper.assertTrue(Pipes.firstItem(helper, DUCT).is(item("molten_steel_bucket")), "the filter can be read");
                    helper.assertTrue(stations.pourFirst(level, core, carbon) && Pipes.firstFluid(helper, DRAIN).is(carbon)
                            && Pipes.firstFluid(helper, DUCT).is(steel), "carbon from the drain, steel from the duct");
                    helper.assertTrue(Pipes.put(helper, DUCT_TABLE, bag.removeItemType(item("cast_knife_blade"), 1)).isEmpty(), "the cast");
                    helper.assertTrue(stations.setPouring(level, helper.absolutePos(DUCT_FAUCET), true), "it pours");
                })
                .thenWaitUntil(() -> {
                    BlockPos ductTable = helper.absolutePos(DUCT_TABLE);
                    helper.assertTrue(stations.takeByHand(level, ductTable, true).is(item("knife_blade")), "no knife blade yet");
                    helper.assertTrue(bag.addItem(stations.takeByHand(level, ductTable, false)).isEmpty(), "taken by hand");
                    helper.assertTrue(bag.addItem(stations.takeByHand(level, ductTable, false)).isEmpty(), "and the cast after it");
                })
                .thenExecute(() -> {
                    ItemStack filter = Pipes.take(helper, DUCT, item("molten_steel_bucket"), 1);
                    helper.assertTrue(Pipes.firstFluid(helper, DUCT).isEmpty(), "the filter is gone, and the duct shut");
                    helper.assertTrue(Pipes.emptyBucket(helper, DRAIN, filter).is(Items.BUCKET), "the steel goes back");
                    helper.assertValueEqual(amount(stations.smeltery(level, core).orElseThrow(), steel), 1944 - 3 * INGOT, "steel");
                    helper.assertTrue(bag.countItem(item("cast_sword_blade")) == 1 && bag.countItem(item("cast_knife_blade")) == 1, "both casts");
                })
                // The rest of the steel becomes ingots, straight from the tank.
                .thenExecute(() -> {
                    CasterState idle = stations.caster(level, caster).orElseThrow();
                    helper.assertTrue(idle.cast() == item("cast_ingot") && !idle.fromTank() && !idle.working()
                            && idle.alloy() == null && idle.alloys().isEmpty(), "a Caster as it is placed, got " + idle);
                    helper.assertTrue(stations.setSource(level, caster, steel), "it can cast from the tank");
                })
                .thenWaitUntil(() -> {
                    CasterState now = stations.caster(level, caster).orElseThrow();
                    helper.assertTrue(now.fromTank() && now.working() && now.progress() > 0, "progress, got " + now);
                })
                .thenWaitUntil(() -> take(helper, CASTER, bag, id("steel_ingot"), 10));
        // And three of those become the other parts, one Caster and three casts.
        for (String part : List.of("tool_handle", "wide_guard", "tool_handle")) {
            work.thenExecute(() -> {
                helper.assertTrue(VillageSmith.prepareCaster(level, caster, id(part)), "a cast for " + part);
                bag.addItem(Pipes.put(helper, CASTER, bag.removeItemType(item("steel_ingot"), 1)));
            }).thenWaitUntil(() -> take(helper, CASTER, bag, id(part), 1));
        }
        work.thenExecute(() -> {
            helper.assertValueEqual(amount(stations.smeltery(level, core).orElseThrow(), steel), 72, "steel left in the tank");
            BlockPos station = helper.absolutePos(STATION);
            BlockPos forge = helper.absolutePos(FORGE);

            work(helper, forge, smith, partSlots(bag, BROADSWORD));
            ItemStack sword = bag.getItem(slot(bag, BROADSWORD));
            helper.assertTrue(gear.info(sword).orElseThrow().materials().equals(List.of(STEEL, STEEL, STEEL)), "all steel");
            work(helper, station, smith, partSlots(bag, DAGGER));
            helper.assertTrue(bag.countItem(item("steel_ingot")) == 7 && Stream.of("sword_blade", "tool_handle", "wide_guard", "knife_blade")
                    .allMatch(part -> bag.countItem(item(part)) == 0), "every part is spent, got " + bag);

            // Worn down to broken, and two of the ingots bring it back.
            breakIt(helper, sword);
            helper.assertTrue(gear.info(sword).orElseThrow().broken(), "a broken sword");
            work(helper, station, smith, slot(bag, BROADSWORD), slot(bag, id("steel_ingot")));
            ItemStack repaired = bag.getItem(slot(bag, BROADSWORD));
            helper.assertTrue(!gear.info(repaired).orElseThrow().broken()
                    && repaired.getDamageValue() < repaired.getMaxDamage() - 1, "a repaired sword");
            helper.assertValueEqual(bag.countItem(item("steel_ingot")), 5, "steel ingots after the repair");

            bag.addItem(new ItemStack(Items.REDSTONE, 7));
            work(helper, forge, smith, slot(bag, BROADSWORD), slot(bag, Identifier.withDefaultNamespace("redstone")));
            helper.assertValueEqual(bag.countItem(Items.REDSTONE), 0, "redstone after the modifier");
            helper.assertFalse(ItemStack.isSameItemSameComponents(repaired, bag.getItem(slot(bag, BROADSWORD))), "it has haste now");
            helper.assertValueEqual(bag.countItem(item("broadsword")) + bag.countItem(item("dagger")), 2, "weapons");
            helper.assertTrue(helper.getEntities(EntityTypes.ITEM).isEmpty(), "nothing fell on the floor");
        }).thenSucceed();
    }

    // ------------------------------------------------------------------ the same as a player at the menu

    /** Building at both stations, large and small, armor included. */
    @GameTest(template = "empty")
    public static void whatItBuildsIsWhatThePlayerBuilds(GameTestHelper helper) {
        for (String material : List.of("steel", "iron")) {
            sameAsThePlayer(helper, true, parts(BROADSWORD, material));
            sameAsThePlayer(helper, false, parts(BROADSWORD, material));
            sameAsThePlayer(helper, false, parts(DAGGER, material));
            sameAsThePlayer(helper, true, parts(CLEAVER, material));
        }
        sameAsThePlayer(helper, false, new ItemStack[] {part("pickaxe_head", "iron"), part("tool_binding", "stone"), part("tool_handle", "wood")});
        sameAsThePlayer(helper, true, parts(id("chestplate"), "iron", "iron"));
        helper.succeed();
    }

    /** Repairs, part exchange with the old part handed back, and modifiers, at both stations. */
    @GameTest(template = "empty")
    public static void whatItDoesToAToolIsWhatThePlayerDoes(GameTestHelper helper) {
        ItemStack pickaxe = built(helper, PICKAXE, "iron", "wood", "wood");
        ItemStack worn = pickaxe.copy();
        breakIt(helper, worn);
        ItemStack broadsword = built(helper, BROADSWORD, "steel", "steel", "steel");
        for (boolean forge : new boolean[] {false, true}) {
            StationResult repair = sameAsThePlayer(helper, forge, worn, new ItemStack(Items.IRON_INGOT, 5));
            helper.assertTrue(repair.action() == StationResult.Action.REPAIR && !ToolItem.isBroken(repair.output()), "a repair");
            StationResult swap = sameAsThePlayer(helper, forge, pickaxe, part("pickaxe_head", "steel"));
            helper.assertTrue(swap.action() == StationResult.Action.SWAP_PARTS && swap.returned().size() == 1
                    && ForgeweaveSmithing.gear().partMaterial(swap.returned().getFirst()).equals(Optional.of(id("iron"))),
                    "the iron head comes back, got " + swap);
            sameAsThePlayer(helper, forge, broadsword, new ItemStack(Items.QUARTZ, 64), new ItemStack(Items.REDSTONE, 3));
            helper.assertTrue(sameAsThePlayer(helper, forge, broadsword, new ItemStack(Items.REDSTONE, 64)).action()
                    == StationResult.Action.MODIFY, "haste, with redstone left over");
        }
        helper.succeed();
    }

    /**
     * A repair changes the wear and the number of repairs and nothing else, so level, XP, modifiers, the
     * embossment, the name and the enchantments stay. Worn or broken makes no difference.
     */
    @GameTest(template = "empty")
    public static void aRepairedToolStaysTheSameTool(GameTestHelper helper) {
        for (boolean broken : new boolean[] {false, true}) {
            ItemStack tool = wellUsed(helper, broken);
            for (boolean forge : new boolean[] {false, true}) {
                StationResult repair = sameAsThePlayer(helper, forge, tool, new ItemStack(Items.COBBLESTONE, 64));
                ItemStack repaired = repair.output();
                helper.assertTrue(repair.action() == StationResult.Action.REPAIR && repaired.getDamageValue() == 0
                        && !ToolItem.isBroken(repaired), "as good as new, got " + repair);
                helper.assertValueEqual(repaired.get(ForgeweaveDataComponents.REPAIR_COUNT.get()), 5 + repair.used().get(1), "repairs");
                assertKept(helper, tool, repaired, Set.of(DataComponents.DAMAGE, ForgeweaveDataComponents.REPAIR_COUNT.get(),
                        ForgeweaveDataComponents.BROKEN.get()));
            }
        }
        helper.succeed();
    }

    /** A part swap follows the player's rules, for a worn tool and for a broken one. What the tool earned stays on it. */
    @GameTest(template = "empty")
    public static void aToolWithANewPartKeepsWhatItEarned(GameTestHelper helper) {
        for (boolean broken : new boolean[] {false, true}) {
            ItemStack tool = wellUsed(helper, broken);
            for (boolean forge : new boolean[] {false, true}) {
                StationResult swap = sameAsThePlayer(helper, forge, tool, part("pickaxe_head", "steel"));
                helper.assertTrue(swap.action() == StationResult.Action.SWAP_PARTS && swap.returned().isEmpty(),
                        "a damaged tool uses up the stone head, got " + swap);
                for (DataComponentType<?> kept : List.of(ForgeweaveDataComponents.TOOL_LEVEL.get(), ForgeweaveDataComponents.MODIFIERS.get(),
                        ForgeweaveDataComponents.REPAIR_COUNT.get(), DataComponents.CUSTOM_NAME, DataComponents.ENCHANTMENTS)) {
                    helper.assertTrue(Objects.equals(tool.get(kept), swap.output().get(kept)),
                            kept + " was " + tool.get(kept) + ", now " + swap.output().get(kept));
                }
            }
        }
        helper.succeed();
    }

    /** What {@code docs/addons.md} says about a mob's gear: its weapon neither earns nor wears, its armor earns and doesn't wear. */
    @GameTest(template = "empty")
    public static void whatAMobsGearEarnsAndLoses(GameTestHelper helper) {
        Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, POS);
        Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, OTHER);
        ItemStack sword = built(helper, BROADSWORD, "steel");
        ItemStack chestplate = built(helper, id("chestplate"), "iron");
        zombie.setItemInHand(InteractionHand.MAIN_HAND, sword.copy());
        zombie.setItemSlot(EquipmentSlot.CHEST, chestplate.copy());
        pig.setHealth(1);
        helper.assertTrue(zombie.doHurtTarget(helper.getLevel(), pig) && pig.isDeadOrDying(), "a kill, which would pay a player at once");
        assertSame(helper, zombie.getMainHandItem(), sword, "the sword before and after");

        helper.assertTrue(zombie.hurtServer(helper.getLevel(), helper.getLevel().damageSources().mobAttack(pig), 6), "a blow to the armor");
        ItemStack worn = zombie.getItemBySlot(EquipmentSlot.CHEST);
        helper.assertTrue(ToolLevel.of(worn).xp() > 0 && worn.getDamageValue() == 0, "XP and no wear, got " + ToolLevel.of(worn));
        helper.succeed();
    }

    /** Whatever the player gets no result for, neither does this, with the same words and nothing spent. */
    @GameTest(template = "empty")
    public static void whatItRefusesIsWhatThePlayerIsRefused(GameTestHelper helper) {
        ItemStack pickaxe = built(helper, PICKAXE, "iron", "wood", "wood");
        refusedLikeThePlayer(helper, false, "gui.forgeweave.tool_station.needs_forge", parts(CLEAVER, "steel"));
        refusedLikeThePlayer(helper, false, "gui.forgeweave.modifier.invalid_reagent", pickaxe, new ItemStack(Items.REDSTONE), new ItemStack(Items.STICK));
        refusedLikeThePlayer(helper, false, "gui.forgeweave.playerless.nothing_to_make", pickaxe, new ItemStack(Items.STICK));
        // Two parts in each other's slots, and an empty station: the player's result slot just stays empty.
        refusedLikeThePlayer(helper, true, "gui.forgeweave.playerless.nothing_to_make",
                part("tool_handle", "iron"), part("pickaxe_head", "iron"), part("tool_binding", "iron"));
        refusedLikeThePlayer(helper, true, "gui.forgeweave.playerless.nothing_to_make");
        // Bowstring has no head stats. The player reads this on the pickaxe's tab.
        StationResult useless = work(helper, true, List.of(part("pickaxe_head", "string"), part("tool_binding", "wood"), part("tool_handle", "wood")), false);
        assertRefusal(helper, useless, "gui.forgeweave.tool_station.wrong_material_part");
        helper.succeed();
    }

    /** A switched-off material and a switched-off family stop it at both kinds of station, and so does the classic preset. */
    @GameTest(template = "empty")
    public static void whatTheServerSwitchedOffStaysOff(GameTestHelper helper) {
        String material = "gui.forgeweave.tool_station.material_disabled";
        String family = "gui.forgeweave.tool_station.family_disabled";
        Gear gear = ForgeweaveSmithing.gear();
        ServerLevel level = helper.getLevel();
        ItemStack[] roseGold = {part("pickaxe_head", "rose_gold"), part("tool_binding", "wood"), part("tool_handle", "wood")};
        List<ItemStack> amethyst = List.of(new ItemStack(item("pattern_pickaxe_head")), new ItemStack(Items.AMETHYST_SHARD, 16));
        helper.assertTrue(work(helper, false, List.of(roseGold), true).succeeded() && makePart(helper, amethyst, true).succeeded(),
                "both work with everything on, or this test proves nothing");

        for (ModConfigSpec.BooleanValue option : List.of(ForgeweaveConfig.MODERN_MATERIALS, ForgeweaveConfig.CLASSIC)) {
            with(option, option == ForgeweaveConfig.CLASSIC, () -> {
                refusedLikeThePlayer(helper, false, material, roseGold);
                assertRefusal(helper, makePart(helper, amethyst, false), material);
                assertRefusal(helper, gear.buildForFree(level, PICKAXE, List.of(id("rose_gold"), id("wood"), id("wood"))), material);
                helper.assertFalse(gear.part(level, id("pickaxe_head")).orElseThrow().materials().contains(id("rose_gold")),
                        "rose gold isn't offered");
                helper.assertTrue(work(helper, false, List.of(parts(DAGGER, "iron")), true).succeeded(), "iron still works");
            });
        }
        with(ForgeweaveConfig.HARVEST_TOOLS, false, () -> {
            refusedLikeThePlayer(helper, false, family, parts(PICKAXE, "iron"));
            assertRefusal(helper, gear.buildForFree(level, PICKAXE, List.of(id("iron"), id("iron"), id("iron"))), family);
            helper.assertTrue(gear.types().stream().noneMatch(type -> type.id().equals(PICKAXE)) && gear.type(PICKAXE).isPresent(),
                    "not on offer, but still there to look up");
            helper.assertTrue(work(helper, false, List.of(parts(DAGGER, "iron")), true).succeeded(), "weapons still work");
        });
        helper.assertTrue(gear.types().stream().anyMatch(type -> type.id().equals(PICKAXE)), "back on offer");
        helper.succeed();
    }

    /** The Part Builder: value counted over both slots, shards back, the pattern kept. */
    @GameTest(template = "empty")
    public static void thePartBuilderPaysOutLikeThePlayersDoes(GameTestHelper helper) {
        ItemStack pattern = new ItemStack(item("pattern_pickaxe_head"));
        StationResult logs = samePartAsThePlayer(helper, pattern, new ItemStack(Items.OAK_LOG, 3), ItemStack.EMPTY);
        helper.assertTrue(logs.succeeded() && logs.used().getFirst() == 0, "a wooden head, got " + logs);
        samePartAsThePlayer(helper, pattern, new ItemStack(Items.COBBLESTONE, 1), new ItemStack(Items.COBBLESTONE, 5));
        StationResult shard = samePartAsThePlayer(helper, new ItemStack(item("pattern_shard")), new ItemStack(Items.OAK_LOG, 2), ItemStack.EMPTY);
        helper.assertTrue(shard.succeeded() && shard.returned().size() == 1 && shard.returned().getFirst().is(item("shard")),
                "a log is worth more than a shard, so shards come back: " + shard);
        // Too little, a metal, and no pattern at all.
        samePartAsThePlayer(helper, pattern, new ItemStack(Items.COBBLESTONE, 1), ItemStack.EMPTY);
        samePartAsThePlayer(helper, pattern, new ItemStack(Items.IRON_INGOT, 9), ItemStack.EMPTY);
        StationResult wrong = samePartAsThePlayer(helper, new ItemStack(Items.PAPER), new ItemStack(Items.COBBLESTONE, 9), ItemStack.EMPTY);
        assertRefusal(helper, wrong, "gui.forgeweave.part_builder.invalid_pattern");
        helper.succeed();
    }

    // ------------------------------------------------------------------ what a caller can get wrong

    @GameTest(template = "empty")
    public static void mistakesAreToldApartFromRefusals(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Stations stations = ForgeweaveSmithing.stations();
        BlockPos pos = helper.absolutePos(POS);
        helper.setBlock(POS, ForgeweaveBlocks.CASTING_TABLE.get());
        List<ItemStack> dagger = List.of(parts(DAGGER, "iron"));
        assertRefusal(helper, stations.work(level, pos, dagger, null, false), "gui.forgeweave.playerless.no_station");
        BlockPos farAway = pos.offset(1_000_000, 0, 0);
        assertRefusal(helper, stations.work(level, farAway, dagger, null, false), "gui.forgeweave.playerless.no_station");
                helper.assertTrue(stations.smeltery(level, pos).isEmpty() && stations.caster(level, pos).isEmpty()
                && stations.melting(level, pos, new ItemStack(Items.RAW_IRON)).isEmpty()
                && !stations.pourFirst(level, pos, Fluids.LAVA) && !stations.setCast(level, pos, item("cast_ingot"))
                && !stations.setAlloy(level, pos, STEEL) && !stations.setSource(level, pos, null)
                && !stations.setAlloying(level, pos, true) && !stations.setPouring(level, pos, true) && !stations.setPouring(level, pos, false)
                && !stations.isPouring(level, pos) && !stations.setOverdrive(level, pos, true) && !stations.isOverdriven(level, pos)
                && stations.flow(level, pos, Direction.UP).isEmpty() && !stations.setFlow(level, pos, Direction.UP, Flow.CLOSED)
                && stations.itemMoving(level, pos).isEmpty() && !stations.setItemMoving(level, pos, new ItemMoving(true, true, true))
                && stations.choices(level, pos, dagger).isEmpty(), "a table is none of those");
        helper.assertTrue(stations.takeByHand(level, farAway, false).isEmpty() && !stations.setFlow(level, farAway, Direction.UP, Flow.CLOSED),
                "nor is a chunk that isn't loaded");
        helper.assertFalse(level.isLoaded(farAway), "asking must not load it");

        helper.setBlock(POS, ForgeweaveBlocks.TOOL_FORGE.get());
        ItemStack handle = part("tool_handle", "iron");
        handle.setCount(2);
        assertThrows(helper, IllegalArgumentException.class, () -> stations.work(level, pos, List.of(handle, handle), null, true));
        assertThrows(helper, IllegalArgumentException.class,
                () -> stations.work(level, pos, java.util.Collections.nCopies(7, ItemStack.EMPTY), null, true));
        Throwable[] offThread = new Throwable[1];
        Thread other = new Thread(() -> {
            try {
                stations.work(level, pos, dagger, null, false);
            } catch (Throwable thrown) {
                offThread[0] = thrown;
            }
        });
        other.start();
        try {
            other.join();
        } catch (InterruptedException interrupted) {
            throw new IllegalStateException(interrupted);
        }
        helper.assertTrue(offThread[0] instanceof IllegalStateException, "off the server thread, got " + offThread[0]);
        helper.assertTrue(dagger.stream().allMatch(stack -> stack.getCount() == 1) && handle.getCount() == 2, "nothing was spent");
        helper.succeed();
    }

    // ------------------------------------------------------------------ gear and Casters

    @GameTest(template = "empty")
    public static void gearIsDescribedAndBuiltForFree(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Gear gear = ForgeweaveSmithing.gear();
        GearType sword = gear.type(BROADSWORD).orElseThrow();
        helper.assertTrue(sword.parts().stream().map(ToolDefinition.PartSlot::partId).toList()
                .equals(List.of(id("tool_handle"), id("sword_blade"), id("wide_guard"))) && !sword.needsForge(), "a broadsword: " + sword);
        helper.assertTrue(gear.type(CLEAVER).orElseThrow().needsForge(), "a cleaver needs the forge");
        for (GearType type : gear.types()) {
            List<Identifier> materials = type.parts().stream()
                    .map(slot -> gear.part(level, slot.partId()).orElseThrow().materials().getFirst()).toList();
            StationResult made = gear.buildForFree(level, type.id(), materials);
            helper.assertTrue(made.succeeded() && made.returned().isEmpty() && made.used().isEmpty(), type.id() + " of " + materials + ": " + made);
            GearInfo info = gear.info(made.output()).orElseThrow();
            helper.assertTrue(info.type().equals(type) && !info.broken() && info.materials().equals(materials), "it says what it is: " + info);
        }
        ItemStack bought = gear.buildForFree(level, BROADSWORD, List.of(STEEL, STEEL, STEEL)).output();
        assertSame(helper, bought, built(helper, BROADSWORD, "steel", "steel", "steel"), "free and paid for");
        helper.assertFalse(gear.buildForFree(level, BROADSWORD, List.of(STEEL)).succeeded(), "too few materials");
        helper.assertFalse(gear.buildForFree(level, id("spoon"), List.of(STEEL)).succeeded(), "no such tool");
        helper.assertFalse(gear.buildForFree(level, PICKAXE, List.of(id("nothing"), id("wood"), id("wood"))).succeeded(), "no such material");
        helper.assertTrue(gear.info(new ItemStack(Items.IRON_SWORD)).isEmpty() && gear.info(ItemStack.EMPTY).isEmpty()
                && gear.partMaterial(new ItemStack(Items.IRON_INGOT)).isEmpty() && gear.part(level, id("cast_ingot")).isEmpty(), "none of ours");
        helper.assertTrue(gear.partMaterial(part("tool_handle", "steel")).equals(Optional.of(STEEL)), "a steel handle");
        PartInfo macehead = gear.part(level, id("war_mace_head")).orElseThrow();
        helper.assertTrue(macehead.pattern().isEmpty() && macehead.cast().isPresent() && macehead.cost() > 0, "cast only: " + macehead);
        helper.succeed();
    }

    /** An Alloy Caster told to make steel does, with the basin as well as with a cast. */
    @GameTest(template = "smeltery", timeoutTicks = 4000)
    public static void anAlloyCasterMakesWhatItIsTold(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Stations stations = ForgeweaveSmithing.stations();
        BlockPos caster = helper.absolutePos(CASTER);
        buildSmeltery(helper, ForgeweaveBlocks.ALLOY_CASTER.get());
        CasterState idle = stations.caster(level, caster).orElseThrow();
        Identifier steel = idle.alloys().stream().filter(alloy -> alloy.getPath().equals("steel")).findFirst().orElseThrow();
        helper.assertTrue(stations.setAlloy(level, caster, steel) && !stations.setAlloy(level, caster, id("nothing")), "steel, not nothing");
        helper.assertFalse(stations.setSource(level, caster, Fluids.LAVA), "it has no tank mode");
        Item basin = ForgeweaveBlocks.CASTING_BASIN.get().asItem();
        helper.assertTrue(idle.casts().contains(basin) && stations.setCast(level, caster, basin)
                && stations.caster(level, caster).orElseThrow().cast() == basin, "blocks");
        helper.assertFalse(stations.setCast(level, caster, Items.STICK), "a stick is no cast");
        helper.assertTrue(stations.setCast(level, caster, item("cast_ingot")), "ingots");
        CasterState ready = stations.caster(level, caster).orElseThrow();
        helper.assertTrue(steel.equals(ready.alloy()) && ready.cast() == item("cast_ingot"), "as set, got " + ready);
        SimpleContainer bag = new SimpleContainer(new ItemStack(Items.IRON_INGOT, 4), new ItemStack(Items.COAL, 4), ItemStack.EMPTY);
        helper.assertTrue(stations.takeByHand(level, caster, false).isEmpty(), "nothing waits yet");
        bag.setItem(0, Pipes.put(helper, CASTER, bag.getItem(0)));
        helper.assertTrue(Pipes.takeAnything(helper, CASTER).isEmpty() && stations.takeByHand(level, caster, true).getCount() == 4,
                "iron that waits, which no pipe gets back");
        bag.setItem(0, stations.takeByHand(level, caster, false));
        helper.assertTrue(bag.getItem(0).is(Items.IRON_INGOT) && bag.getItem(0).getCount() == 4
                && stations.takeByHand(level, caster, true).isEmpty(), "a hand does");
        store(helper, CASTER, bag);
        helper.assertTrue(bag.isEmpty(), "it takes both, left: " + bag);
        helper.startSequence().thenWaitUntil(() -> take(helper, CASTER, bag, id("steel_ingot"), 4)).thenSucceed();
    }

    // ------------------------------------------------------------------ both ways side by side

    /** Runs {@code inputs} through the player's menu and through the API, and wants the same items afterwards. */
    private static StationResult sameAsThePlayer(GameTestHelper helper, boolean forge, ItemStack... inputs) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(OTHER, forge ? ForgeweaveBlocks.TOOL_FORGE.get() : ForgeweaveBlocks.TOOL_STATION.get());
        ToolStationBlockEntity station = helper.getBlockEntity(OTHER, ToolStationBlockEntity.class);
        ToolStationMenu menu = new ToolStationMenu(0, player.getInventory(), station.container(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(OTHER)), station.findSideInventory(), forge);
        fill(station.container(), inputs);
        menu.broadcastChanges();
        StationMenu.Rejection rejection = menu.rejection();
        ItemStack output = takeFrom(menu, ToolStationMenu.OUTPUT_SLOT, player);

        List<ItemStack> mine = copies(inputs);
        StationResult result = work(helper, forge, mine, true);
        assertSameItems(helper, mine, List.of(inputs), "a simulation");
        StationResult done = work(helper, forge, mine, false);
        assertSame(helper, done.output(), result.output(), "simulated and done");
        assertSame(helper, done.output(), output, "the API's and the player's");
        assertSameItems(helper, mine, contents(station.container(), inputs.length), "what is left of the inputs");
        assertSameItems(helper, done.returned(), contents(player.getInventory(), player.getInventory().getContainerSize())
                .stream().filter(stack -> !stack.isEmpty()).toList(), "what comes back");
        helper.assertTrue(done.succeeded() == !output.isEmpty() && done.succeeded() == (done.refusal() == null), "one or the other: " + done);
        if (!done.succeeded() && rejection != null) {
            helper.assertTrue(done.refusal().equals(rejection.message()), "the player reads " + rejection.message() + ", got " + done.refusal());
        }
        for (int slot = 0; slot < done.used().size(); slot++) {
            helper.assertValueEqual(done.used().get(slot), inputs[slot].getCount() - mine.get(slot).getCount(), "used of input " + slot);
        }
        station.container().clearContent();
        return done;
    }

    private static void refusedLikeThePlayer(GameTestHelper helper, boolean forge, String key, ItemStack... inputs) {
        assertRefusal(helper, sameAsThePlayer(helper, forge, inputs), key);
    }

    private static StationResult samePartAsThePlayer(GameTestHelper helper, ItemStack... inputs) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(OTHER, ForgeweaveBlocks.PART_BUILDER.get());
        PartBuilderBlockEntity builder = helper.getBlockEntity(OTHER, PartBuilderBlockEntity.class);
        PartBuilderMenu menu = new PartBuilderMenu(0, player.getInventory(), builder.container(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(OTHER)), builder.findSideInventory());
        fill(builder.container(), inputs);
        menu.broadcastChanges();
        ItemStack output = takeFrom(menu, PartBuilderMenu.OUTPUT_SLOT, player);
        ItemStack change = menu.getSlot(PartBuilderMenu.CHANGE_SLOT).getItem();

        List<ItemStack> mine = copies(inputs);
        assertSame(helper, makePart(helper, mine, true).output(), output, "simulated");
        assertSameItems(helper, mine, List.of(inputs), "a simulation");
        StationResult done = makePart(helper, mine, false);
        assertSame(helper, done.output(), output, "the API's and the player's");
        assertSameItems(helper, mine, contents(builder.container(), inputs.length), "what is left of the inputs");
        assertSameItems(helper, done.returned(), change.isEmpty() ? List.of() : List.of(change), "the shards");
        builder.container().clearContent();
        return done;
    }

    /** Works at a station that already holds a player's items, which have to stay where they are. */
    static StationResult work(GameTestHelper helper, boolean forge, List<ItemStack> inputs, boolean simulate) {
        helper.setBlock(POS, forge ? ForgeweaveBlocks.TOOL_FORGE.get() : ForgeweaveBlocks.TOOL_STATION.get());
        ToolStationBlockEntity station = helper.getBlockEntity(POS, ToolStationBlockEntity.class);
        station.container().setItem(0, new ItemStack(Items.DIAMOND, 3));
        StationResult result = ForgeweaveSmithing.stations().work(helper.getLevel(), helper.absolutePos(POS), inputs, null, simulate);
        helper.assertTrue(station.container().getItem(0).getCount() == 3
                && IntStream.range(1, station.container().getContainerSize()).allMatch(slot -> station.container().getItem(slot).isEmpty()),
                "the station's own items are the player's");
        station.container().clearContent();
        return result;
    }

    private static StationResult makePart(GameTestHelper helper, List<ItemStack> inputs, boolean simulate) {
        helper.setBlock(POS, ForgeweaveBlocks.PART_BUILDER.get());
        return ForgeweaveSmithing.stations().work(helper.getLevel(), helper.absolutePos(POS), inputs, null, simulate);
    }

    static ItemStack takeFrom(StationMenu menu, int slot, Player player) {
        ItemStack output = menu.getSlot(slot).getItem().copy();
        if (!output.isEmpty()) {
            menu.getSlot(slot).onTake(player, output);
        }
        return output;
    }

    private static void fill(Container container, ItemStack... stacks) {
        container.clearContent();
        for (int slot = 0; slot < stacks.length; slot++) {
            container.setItem(slot, stacks[slot].copy());
        }
    }

    static List<ItemStack> copies(ItemStack... stacks) {
        return Stream.of(stacks).map(ItemStack::copy).toList();
    }

    private static List<ItemStack> contents(Container container, int size) {
        return IntStream.range(0, size).mapToObj(container::getItem).toList();
    }

    static void assertSame(GameTestHelper helper, ItemStack got, ItemStack wanted, String what) {
        helper.assertTrue(ItemStack.matches(got, wanted), what + " differ: " + got + " " + got.getComponentsPatch()
                + " and " + wanted + " " + wanted.getComponentsPatch());
    }

    static void assertSameItems(GameTestHelper helper, List<ItemStack> got, List<ItemStack> wanted, String what) {
        helper.assertTrue(got.size() == wanted.size() && IntStream.range(0, got.size())
                .allMatch(slot -> ItemStack.matches(got.get(slot), wanted.get(slot))), what + ": got " + got + ", wanted " + wanted);
    }

    static void assertRefusal(GameTestHelper helper, StationResult result, String key) {
        helper.assertTrue(!result.succeeded() && result.action() == null && result.output().isEmpty() && result.returned().isEmpty()
                && result.refusal() != null && result.refusal().getContents() instanceof TranslatableContents text
                && text.getKey().equals(key), "expected the refusal " + key + ", got " + result);
    }

    private static void assertThrows(GameTestHelper helper, Class<? extends Exception> type, Runnable call) {
        try {
            call.run();
        } catch (Exception thrown) {
            helper.assertTrue(type.isInstance(thrown), "expected " + type + ", got " + thrown);
            return;
        }
        helper.fail("expected " + type);
    }

    static void with(ModConfigSpec.BooleanValue option, boolean value, Runnable check) {
        boolean original = option.get();
        option.set(value);
        try {
            check.run();
        } finally {
            option.set(original);
        }
    }

    // ------------------------------------------------------------------ rigs and small steps

    static void buildSmeltery(GameTestHelper helper) {
        buildSmeltery(helper, ForgeweaveBlocks.SEARED_CASTER.get());
    }

    static void buildSmeltery(GameTestHelper helper, Block caster) {
        for (int side = 1; side <= 3; side++) {
            for (int z = 1; z <= 3; z++) {
                helper.setBlock(new BlockPos(side, 1, z), ForgeweaveBlocks.SEARED_BRICKS.get());
            }
            for (BlockPos wall : List.of(new BlockPos(side, 2, 0), new BlockPos(side, 2, 4), new BlockPos(0, 2, side), new BlockPos(4, 2, side))) {
                helper.setBlock(wall, ForgeweaveBlocks.SEARED_BRICKS.get());
            }
        }
        helper.setBlock(FUEL, ForgeweaveBlocks.SEARED_TANK.get());
        Pipes.fill(helper, FUEL, new FluidStack(Fluids.LAVA, 4000));
        helper.setBlock(DRAIN, ForgeweaveBlocks.SEARED_DRAIN.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        helper.setBlock(CASTER, caster.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        helper.setBlock(CORE, ForgeweaveBlocks.STANDARD_CORE.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.WEST));
    }

    /** A faucet over a casting table at the drain, and the same again at a duct next to it. */
    private static void castingRow(GameTestHelper helper) {
        helper.setBlock(DUCT, ForgeweaveBlocks.SEARED_DUCT.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        for (BlockPos faucet : List.of(FAUCET, DUCT_FAUCET)) {
            helper.setBlock(faucet, ForgeweaveBlocks.FAUCET.get().defaultBlockState().setValue(FaucetBlock.FACING, Direction.WEST));
            helper.setBlock(faucet.below(), ForgeweaveBlocks.CASTING_TABLE.get());
        }
    }

    /** The cast the API names for {@code part}. */
    private static ItemStack cast(GameTestHelper helper, String part) {
        return new ItemStack(ForgeweaveSmithing.gear().part(helper.getLevel(), id(part)).flatMap(PartInfo::cast).orElseThrow());
    }

    static int amount(SmelteryState smeltery, Fluid fluid) {
        return smeltery.fluids().stream().filter(stack -> stack.is(fluid)).mapToInt(FluidStack::getAmount).sum();
    }

    /** Everything in the bag that fits goes into the block. */
    private static void store(GameTestHelper helper, BlockPos pos, Container bag) {
        for (int slot = 0; slot < bag.getContainerSize(); slot++) {
            bag.setItem(slot, Pipes.put(helper, pos, bag.getItem(slot)));
        }
    }

    /** Takes {@code count} of an item out of a block and into the bag, or fails while they aren't there yet. */
    private static void take(GameTestHelper helper, BlockPos pos, SimpleContainer bag, Identifier item, int count) {
        ItemStack taken = Pipes.take(helper, pos, item(item.getPath()), count);
        helper.assertValueEqual(taken.getCount(), count, item + " taken");
        helper.assertTrue(bag.addItem(taken).isEmpty(), "no room for " + item);
    }

    private static void work(GameTestHelper helper, BlockPos station, Villager smith, int... slots) {
        Component refusal = VillageSmith.work(helper.getLevel(), station, smith, slots);
        helper.assertTrue(refusal == null, "refused: " + refusal);
    }

    /** Uses {@code tool} until it breaks. */
    private static void breakIt(GameTestHelper helper, ItemStack tool) {
        tool.hurtAndBreak(tool.getMaxDamage(), helper.getLevel(), null, item -> {});
    }

    private static int slot(Container bag, Identifier item) {
        return IntStream.range(0, bag.getContainerSize()).filter(slot -> bag.getItem(slot).is(BuiltInRegistries.ITEM.getValue(item)))
                .findFirst().orElseThrow(() -> new AssertionError("no " + item + " in the bag"));
    }

    /** Where in the bag the parts of {@code gear} lie, in the order its station wants them. */
    private static int[] partSlots(Container bag, Identifier gear) {
        return ForgeweaveSmithing.gear().type(gear).orElseThrow().parts().stream()
                .mapToInt(part -> slot(bag, part.partId())).toArray();
    }

    static ItemStack built(GameTestHelper helper, Identifier gear, String... materials) {
        StationResult made = work(helper, true, List.of(parts(gear, materials)), false);
        helper.assertTrue(made.succeeded() && made.action() == StationResult.Action.ASSEMBLE, "building " + gear + ": " + made);
        return made.output();
    }

    /** A stone pickaxe with levels, haste, an iron embossment, a name, an enchantment and five repairs behind it. */
    private static ItemStack wellUsed(GameTestHelper helper, boolean broken) {
        ItemStack tool = built(helper, PICKAXE, "stone", "wood", "wood");
        tool = work(helper, true, List.of(tool, new ItemStack(Items.REDSTONE, 10)), false).output();
        StationResult embossed = work(helper, true, List.of(tool, part("pickaxe_head", "iron"), new ItemStack(item("green_slime_crystal")),
                new ItemStack(item("blue_slime_crystal")), new ItemStack(item("magma_slime_crystal")), new ItemStack(Items.GOLD_BLOCK)), false);
        helper.assertTrue(embossed.action() == StationResult.Action.MODIFY, "an embossment: " + embossed);
        tool = embossed.output();
        if (broken) {
            breakIt(helper, tool);
        } else {
            tool.setDamageValue(tool.getMaxDamage() / 2);
        }
        helper.assertTrue(ToolItem.isBroken(tool) == broken, "worn or broken");
        tool.set(ForgeweaveDataComponents.TOOL_LEVEL.get(), new ToolLevel(2, 37, 2));
        tool.set(ForgeweaveDataComponents.REPAIR_COUNT.get(), 5);
        tool.set(DataComponents.CUSTOM_NAME, Component.literal("Old Faithful"));
        tool.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY), 2);
        return tool;
    }

    private static void assertKept(GameTestHelper helper, ItemStack before, ItemStack after, Set<DataComponentType<?>> except) {
        // What is stored. ItemStack#get also shows the attributes, which a broken tool doesn't have (StoredAttributes).
        DataComponentMap had = before.getComponents();
        DataComponentMap has = after.getComponents();
        Stream.concat(had.keySet().stream(), has.keySet().stream())
                .filter(type -> !except.contains(type))
                .forEach(type -> helper.assertTrue(Objects.equals(had.get(type), has.get(type)),
                        type + " was " + had.get(type) + ", now " + has.get(type)));
    }

    /** The parts of {@code gear}, one material each, or all of the same. */
    private static ItemStack[] parts(Identifier gear, String... materials) {
        List<ItemStack> parts = new ArrayList<>();
        for (ToolDefinition.PartSlot slot : ForgeweaveSmithing.gear().type(gear).orElseThrow().parts()) {
            ItemStack part = new ItemStack(BuiltInRegistries.ITEM.getValue(slot.partId()));
            part.set(ForgeweaveDataComponents.MATERIAL.get(), id(materials[materials.length == 1 ? 0 : parts.size()]));
            parts.add(part);
        }
        return parts.toArray(ItemStack[]::new);
    }

    static ItemStack part(String part, String material) {
        ItemStack stack = new ItemStack(item(part));
        stack.set(ForgeweaveDataComponents.MATERIAL.get(), id(material));
        return stack;
    }

    static Item item(String path) {
        return BuiltInRegistries.ITEM.getOptional(id(path)).orElseThrow(() -> new AssertionError("no item " + path));
    }

    static Fluid fluid(String path) {
        return BuiltInRegistries.FLUID.getOptional(id(path)).orElseThrow(() -> new AssertionError("no fluid " + path));
    }

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private PlayerlessSmithingGameTests() {}
}
