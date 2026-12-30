package dev.gkissel.forgeweave.gametest;

import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import dev.gkissel.forgeweave.block.TransferBridge;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatProviders;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.combat.CombatSeams;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.tool.ToolStats;
import dev.gkissel.forgeweave.trait.EnergyBuffer;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * Issue #830's verification: one test per registered trait id (energized, solar_recharge,
 * kinetic_charge) plus the item capability's own round trip, per the issue's test strategy list.
 * Like {@link MiningTraitGameTests}/{@link CombatTraitGameTests}, tools are assembled by hand
 * ({@link #pickaxe}/{@link #hatchet}) with the trait ids set directly -- material wiring is a later
 * M6 issue. Magnitudes asserted here (Energized I's 12,000 FE capacity, 25 FE/durability point after
 * issue #1103 made the trait the bottom rung of a four-rung ladder, 2 FE/tick solar,
 * 5 FE/damage kinetic) are {@code ForgeweaveTraits}' proposed issue #830 numbers; a maintainer
 * retune updates both places together, same as every other M6 batch's tests.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class EnergyTraitGameTests {

    /** {@code forgeweave:energized}: spends the buffer before durability, then falls back once empty. */
    @GameTest(template = "empty")
    public static void energizedSpendsEnergyBeforeDurabilityThenFallsBackOnceEmpty(GameTestHelper helper) {
        ItemStack pickaxe = pickaxe(List.of(traitId("energized")), 1000);
        pickaxe.set(ForgeweaveDataComponents.ENERGY.get(), 250); // 250 FE / 25 per point = 10 points covered
        RandomSource random = helper.getLevel().getRandom();

        int fullyCovered = ForgeweaveTraits.durabilityDamage(pickaxe, random, 6);
        helper.assertTrue(fullyCovered == 0,
                "a full-enough buffer must take no durability damage, got " + fullyCovered);
        helper.assertTrue(EnergyBuffer.stored(pickaxe) == 100,
                "expected 250 - 6*25 = 100 FE left, got " + EnergyBuffer.stored(pickaxe));

        int partiallyCovered = ForgeweaveTraits.durabilityDamage(pickaxe, random, 6);
        helper.assertTrue(partiallyCovered == 2,
                "the remaining 100 FE covers only 4 of the 6 points, expected 2 left over, got " + partiallyCovered);
        helper.assertTrue(EnergyBuffer.stored(pickaxe) == 0, "the buffer must be drained to zero");

        int emptyBuffer = ForgeweaveTraits.durabilityDamage(pickaxe, random, 5);
        helper.assertTrue(emptyBuffer == 5, "an empty buffer must pay the full durability cost, got " + emptyBuffer);

        helper.succeed();
    }

    /**
     * The item capability's own round trip: {@code Capabilities.EnergyStorage.ITEM}'s per-stack
     * provider ({@link EnergyBuffer#capability}) reports the trait's capacity, accepts energy up to
     * it, respects {@code simulate}, and extracts.
     */
    @GameTest(template = "empty")
    public static void theCapabilityReportsCapacityAndRespectsSimulateOnInsertAndExtract(GameTestHelper helper) {
        ItemStack pickaxe = pickaxe(List.of(traitId("energized")), 1000);
        EnergyHandler capability = EnergyBuffer.capability(pickaxe);
        helper.assertTrue(capability != null, "a tool with the energized trait must expose the capability");
        helper.assertTrue(capability.getCapacityAsInt() == 12000,
                "expected Energized I's 12,000 FE capacity, got " + capability.getCapacityAsInt());

        int simulated = TransferBridge.insertEnergy(capability, 50000, true);
        helper.assertTrue(simulated == 12000, "a simulated insert must clamp to capacity, got " + simulated);
        helper.assertTrue(capability.getAmountAsInt() == 0, "a simulated insert must not mutate the stack");

        int accepted = TransferBridge.insertEnergy(capability, 8000, false);
        helper.assertTrue(accepted == 8000, "expected the full 8,000 FE accepted, got " + accepted);
        int topUp = TransferBridge.insertEnergy(capability, 8000, false);
        helper.assertTrue(topUp == 4000, "expected only the remaining 4,000 FE accepted, got " + topUp);
        helper.assertTrue(capability.getAmountAsInt() == 12000, "the buffer must now read full");

        int extracted = TransferBridge.extractEnergy(capability, 5000, false);
        helper.assertTrue(extracted == 5000, "expected 5,000 FE extracted, got " + extracted);
        helper.assertTrue(capability.getAmountAsInt() == 7000,
                "expected 7,000 FE left after the extraction, got " + capability.getAmountAsInt());

        helper.succeed();
    }

    /** Round trip: energy inserted through the capability is what {@code durabilityDamage} then spends. */
    @GameTest(template = "empty")
    public static void energyInsertedThroughTheCapabilityIsConsumedByDurabilityDamage(GameTestHelper helper) {
        ItemStack pickaxe = pickaxe(List.of(traitId("energized")), 1000);
        EnergyHandler capability = EnergyBuffer.capability(pickaxe);
        helper.assertTrue(capability != null, "setup: the capability must be present");
        TransferBridge.insertEnergy(capability, 250, false);

        RandomSource random = helper.getLevel().getRandom();
        int covered = ForgeweaveTraits.durabilityDamage(pickaxe, random, 10);
        helper.assertTrue(covered == 0,
                "the 250 FE charged through the capability must cover all 10 durability points, got " + covered);
        helper.assertTrue(EnergyBuffer.stored(pickaxe) == 0, "the charge must be fully spent");

        int afterDrained = ForgeweaveTraits.durabilityDamage(pickaxe, random, 3);
        helper.assertTrue(afterDrained == 3, "with the charge spent, durability must pay the full cost again");

        helper.succeed();
    }

    /** A tool with no energy trait exposes no capability and sums to zero capacity. */
    @GameTest(template = "empty")
    public static void aToolWithNoEnergyTraitExposesNoCapability(GameTestHelper helper) {
        ItemStack pickaxe = pickaxe(List.of(), 1000);
        helper.assertTrue(ForgeweaveTraits.energyCapacity(pickaxe) == 0, "expected zero summed capacity");
        helper.assertTrue(EnergyBuffer.capability(pickaxe) == null,
                "a tool with no energy trait must expose no energy capability");
        helper.succeed();
    }

    /** {@code forgeweave:solar_recharge}: fills at the stated rate in daylight, not underground or at night. */
    @GameTest(template = "empty")
    public static void solarRechargeFillsInDaylightNotUndergroundOrAtNight(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        ItemStack pickaxe = pickaxe(List.of(traitId("energized"), traitId("solar_recharge")), 1000);

        GameTestCompat.setDayTime(level, 6000); // noon
        finishLightUpdates(level, pos);
        pickaxe.getItem().inventoryTick(pickaxe, level, player, null);
        int afterDaylight = EnergyBuffer.stored(pickaxe);
        helper.assertTrue(afterDaylight == 2,
                "expected 2 FE gained on one daylight tick under open sky, got " + afterDaylight);

        helper.setBlock(new BlockPos(2, 6, 2), Blocks.STONE);
        finishLightUpdates(level, pos);
        pickaxe.getItem().inventoryTick(pickaxe, level, player, null);
        int underRoof = EnergyBuffer.stored(pickaxe);
        helper.assertTrue(underRoof == afterDaylight,
                "must not recharge without open sky even at noon, got " + underRoof);

        helper.setBlock(new BlockPos(2, 6, 2), Blocks.AIR);
        finishLightUpdates(level, pos);
        GameTestCompat.setDayTime(level, 18000); // midnight
        pickaxe.getItem().inventoryTick(pickaxe, level, player, null);
        int atNight = EnergyBuffer.stored(pickaxe);
        GameTestCompat.setDayTime(level, 6000); // the clock is shared with every other test
        helper.assertTrue(atNight == afterDaylight, "must not recharge at night, got " + atNight);
        helper.succeed();
    }

    /**
     * Blocks until the light engine has worked through every block change made so far in {@code pos}'s
     * chunk. It runs on its own thread, and the GameTest server never sleeps between ticks, so a wait
     * counted in ticks can end first.
     */
    private static void finishLightUpdates(ServerLevel level, BlockPos pos) {
        ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
        CompletableFuture<?> done = light.waitForPendingTasks(
                SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        level.getServer().managedBlock(() -> {
            light.tryScheduleUpdate(); // a server that is behind does not start it by itself
            return done.isDone();
        });
    }

    /** {@code forgeweave:kinetic_charge}: converts damage dealt into stored energy. */
    @GameTest(template = "empty")
    public static void kineticChargeAddsEnergyProportionalToDamageDealt(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack hatchet = hatchet(List.of(traitId("energized"), traitId("kinetic_charge")), 1000);
        Pig target = helper.spawn(EntityTypes.PIG, new BlockPos(2, 2, 2));

        CombatHit hit = new CombatHit(helper.getLevel(), hatchet, player, target,
                helper.getLevel().damageSources().playerAttack(player));
        for (CombatSeam seam : CombatProviders.seams(hatchet)) {
            seam.onHit(hit, 4.0F);
        }

        int gained = EnergyBuffer.stored(hatchet);
        helper.assertTrue(gained == 20, "expected 4.0 damage * 5.0 FE/damage = 20 FE gained, got " + gained);

        target.discard();
        helper.succeed();
    }

    // ------------------------------------------------------------------ plumbing

    private static ItemStack pickaxe(List<Identifier> traits, int durability) {
        return tool(ForgeweaveItems.TOOL_PICKAXE.get(), traits, durability, 1.0F, 1.0F);
    }

    private static ItemStack hatchet(List<Identifier> traits, int durability) {
        return tool(ForgeweaveItems.TOOL_HATCHET.get(), traits, durability, 1.0F, 3.0F);
    }

    /** Builds a tool {@code ItemStack} with the given traits/stats directly (see class javadoc). */
    private static ItemStack tool(ToolItem toolItem, List<Identifier> traits, int durability,
            float miningSpeed, float attackDamage) {
        ToolStats.Stats stats = new ToolStats.Stats(durability, miningSpeed, attackDamage);
        Material head = new Material(
                new Material.Head(durability, miningSpeed, attackDamage),
                new Material.Handle(1.0F, 0),
                0,
                TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace("incorrect_for_stone_tool")),
                new Material.Traits(List.of(), List.of()),
                List.of(),
                Ingredient.of(Items.STICK),
                TextColor.fromRgb(0xFFFFFF));

        ItemStack stack = new ItemStack(toolItem);
        stack.set(ForgeweaveDataComponents.TOOL_STATS.get(), stats);
        stack.set(ForgeweaveDataComponents.TRAITS.get(), traits);
        stack.set(DataComponents.TOOL, toolItem.toolComponent(head, stats));
        stack.set(DataComponents.MAX_DAMAGE, durability);
        stack.set(DataComponents.DAMAGE, 0);
        return stack;
    }

    private static Identifier traitId(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }
}
