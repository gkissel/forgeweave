package dev.gkissel.forgeweave.gametest;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatProviders;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.combat.CombatSeams;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.tool.AoeHarvest;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.VeinmineKey;

/**
 * docs/SCOPE.md M3 issue #157's verification: the five large harvest tools' area behaviors and their
 * combat riders, each tested through the same path a player takes -- a tool assembled at a real Tool
 * Forge, held in a real {@link ServerPlayer}'s main hand, breaking a real block through
 * {@code ServerPlayerGameMode#destroyBlock}. Nothing here calls {@link AoeHarvest} directly except
 * the two tests that are about its arithmetic rather than its effect.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class LargeToolGameTests {

    private static final BlockPos STATION = new BlockPos(0, 1, 0);
    /** Clear of the station, so the block scenes never overlap the Tool Forge that built the tool. */
    private static final BlockPos ORIGIN = new BlockPos(3, 2, 3);

    // ------------------------------------------------------------------ 3x3 mining

    /**
     * The hammer breaks its 3x3 and nothing else -- nine blocks, counted as the stone that is gone,
     * with a tenth block one step outside the plane left standing to prove the shape has an edge.
     */
    @GameTest(template = "empty")
    public static void hammerBreaksExactlyNineBlocks(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_HAMMER.get(), "stone");
        fill(helper, ORIGIN, 1, Blocks.STONE.defaultBlockState());
        BlockPos outside = ORIGIN.offset(0, 0, 2);
        helper.setBlock(outside, Blocks.STONE);

        int broken = breakAndCount(helper, player, ORIGIN, 1);

        helper.assertTrue(broken == 9, "a hammer must break exactly its 3x3, broke " + broken);
        helper.assertBlockPresent(Blocks.STONE, outside);
        helper.succeed();
    }

    /**
     * The client's AoE outline draws {@link AoeHarvest#plan}; this proves that list is exactly what a
     * break takes. A stone hammer swung at stone with obsidian in two of its nine spots must plan, and
     * then break, the six stone neighbours and nothing else in the 5x5x5 around it.
     */
    @GameTest(template = "empty")
    public static void plannedBlocksAreExactlyTheBrokenBlocks(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_HAMMER.get(), "stone");
        fill(helper, ORIGIN, 2, Blocks.STONE.defaultBlockState());
        helper.setBlock(ORIGIN.offset(1, 0, 0), Blocks.OBSIDIAN);
        helper.setBlock(ORIGIN.offset(0, 1, 0), Blocks.OBSIDIAN);
        BlockPos origin = helper.absolutePos(ORIGIN);

        java.util.Set<BlockPos> planned = new java.util.HashSet<>(AoeHarvest.plan(player.getMainHandItem(), player,
                origin, helper.getLevel().getBlockState(origin), false).extra());
        player.gameMode.destroyBlock(origin);
        java.util.Set<BlockPos> broken = new java.util.HashSet<>();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-2, -2, -2), origin.offset(2, 2, 2))) {
            if (!pos.equals(origin) && helper.getLevel().getBlockState(pos).isAir()) {
                broken.add(pos.immutable());
            }
        }

        helper.assertTrue(planned.size() == 6, "the plan must skip the two obsidian, planned " + planned);
        helper.assertTrue(planned.equals(broken), "planned " + planned + " but broke " + broken);
        helper.succeed();
    }

    /**
     * The 3x3 honors tool tier: a stone-headed hammer takes the stone it is swung at and leaves the
     * obsidian beside it, because the head material's {@code incorrect_for_tool} tag denies drops on
     * it -- which is the one check {@link AoeHarvest} makes ({@code ItemStack#isCorrectToolForDrops}).
     */
    @GameTest(template = "empty")
    public static void aoeHonorsToolTier(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_HAMMER.get(), "stone");
        fill(helper, ORIGIN, 1, Blocks.STONE.defaultBlockState());
        BlockPos obsidian = ORIGIN.offset(1, 0, 0);
        helper.setBlock(obsidian, Blocks.OBSIDIAN);

        breakAndCount(helper, player, ORIGIN, 1);

        helper.assertBlockPresent(Blocks.OBSIDIAN, obsidian);
        helper.succeed();
    }

    /**
     * Issue #294: a multi-head tool takes its mining tier from its <b>highest</b> head, not from
     * whichever HEAD slot the station lists first. Upstream 1.12's {@code ToolNBT#head}
     * ({@code library/tools/ToolNBT.java}, pinned {@code c01173c}) averages durability/attack/speed
     * across every head it is handed but keeps the harvest level as the maximum -- its own comment
     * reads "use highest harvestlevel".
     *
     * <p>The hammer's slots are handle, hammer head, large plate, large plate. Wood heads sit at
     * {@code incorrect_for_wooden_tool} and stone ones at {@code incorrect_for_stone_tool} (issue
     * #433), so iron ore separates those two tiers exactly
     * ({@code ToolBehaviorGameTests#headMaterialDecidesTier} pins the single-head half of the same
     * ladder).
     */
    @GameTest(template = "empty")
    public static void hammerTakesTierFromHighestHead(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockState ironOre = Blocks.IRON_ORE.defaultBlockState();
        ToolAssemblyRecipes.Entry hammer = ToolAssembly.entryFor(ForgeweaveItems.TOOL_HAMMER.get());

        ItemStack allWood = ToolAssembly.assembleAtForge(helper, player, STATION, hammer,
                List.of("wood", "wood", "wood", "wood"));
        helper.assertFalse(allWood.isCorrectToolForDrops(ironOre),
                "an all-wood hammer must not harvest iron ore -- this test's low-tier baseline");

        // Cheap head slot, better large plate: the plate's tier has to win.
        ItemStack platedHigh = ToolAssembly.assembleAtForge(helper, player, STATION, hammer,
                List.of("wood", "wood", "stone", "wood"));
        helper.assertTrue(platedHigh.isCorrectToolForDrops(ironOre),
                "a hammer with a stone large plate must mine at stone's tier however cheap its hammer head");

        // Better head slot, cheap plates: the max must not be dragged back down toward an average.
        ItemStack headHigh = ToolAssembly.assembleAtForge(helper, player, STATION, hammer,
                List.of("wood", "stone", "wood", "wood"));
        helper.assertTrue(headHigh.isCorrectToolForDrops(ironOre),
                "a stone hammer head must keep its tier when the large plates are cheaper");

        helper.succeed();
    }

    /**
     * Durability cost per extra block, upstream's {@code ToolCore#onBlockDestroyed} reached through
     * {@code breakExtraBlock}: 1 for a block the tool is meant for, 2 for anything else. Nine blocks
     * of stone in a pickaxe-tier tool's plane therefore cost exactly 9 -- the same per-block price
     * the first block pays, which is what makes area mining expensive rather than free.
     */
    @GameTest(template = "empty")
    public static void eachExtraBlockCostsOneDurability(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_HAMMER.get(), "stone");
        ItemStack hammer = player.getMainHandItem();
        fill(helper, ORIGIN, 1, Blocks.STONE.defaultBlockState());

        helper.assertTrue(hammer.getDamageValue() == 0, "the test needs an undamaged hammer");
        int broken = breakAndCount(helper, player, ORIGIN, 1);

        helper.assertTrue(broken == 9, "expected the full 3x3, broke " + broken);
        helper.assertTrue(hammer.getDamageValue() == 9,
                "expected 1 durability per block of the 3x3, got " + hammer.getDamageValue());
        helper.succeed();
    }

    /** The excavator digs the same 3x3, in its own {@code mineable/shovel} material. */
    @GameTest(template = "empty")
    public static void excavatorBreaksExactlyNineBlocks(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_EXCAVATOR.get(), "stone");
        fill(helper, ORIGIN, 1, Blocks.DIRT.defaultBlockState());

        int broken = breakAndCount(helper, player, ORIGIN, 1);

        helper.assertTrue(broken == 9, "an excavator must break exactly its 3x3, broke " + broken);
        helper.succeed();
    }

    // ------------------------------------------------------------------ tree felling

    /**
     * The lumber axe takes the whole trunk and stops at the first non-log: a six-log trunk under a
     * leaf canopy goes, and the log two blocks above it with air in between stays.
     *
     * <p>issue #299: the fell is now spread across ticks (a scheduled chop task, {@link AoeHarvest}),
     * so this waits for it rather than asserting synchronously right after the swing.
     */
    @GameTest(template = "empty")
    public static void lumberAxeFellsTheTrunkAndStopsAtNonLog(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_LUMBERAXE.get(), "stone");
        // Canopy first, trunk second, so the trunk's own column is logs rather than leaves.
        fill(helper, ORIGIN.offset(0, 6, 0), 1, Blocks.OAK_LEAVES.defaultBlockState());
        for (int y = 0; y < 6; y++) {
            helper.setBlock(ORIGIN.offset(0, y, 0), Blocks.OAK_LOG);
        }
        // Three blocks of air away: a separate tree as far as the fell is concerned, and the plain
        // statement of "stops at a non-log" -- the fell reaches the air beside the trunk and halts.
        BlockPos detached = ORIGIN.offset(3, 0, 0);
        helper.setBlock(detached, Blocks.OAK_LOG);

        helper.startSequence()
                .thenExecute(() -> player.gameMode.destroyBlock(helper.absolutePos(ORIGIN)))
                .thenWaitUntil(() -> {
                    for (int y = 0; y < 6; y++) {
                        helper.assertBlockPresent(Blocks.AIR, ORIGIN.offset(0, y, 0));
                    }
                })
                .thenExecute(() -> helper.assertBlockPresent(Blocks.OAK_LOG, detached))
                .thenSucceed();
    }

    /**
     * issue #299: upstream's {@code detectTree}'s stack-based diagonal-neighbour search, not a single
     * column climb -- a 2x2 dark-oak-style trunk where the clicked corner is shorter than its three
     * neighbours. That corner's own column tops out well below the canopy, so a single-column climb
     * never finds the five leaves upstream requires; only climbing from the corner, then hopping to a
     * taller neighbouring column and climbing again (the diagonal push) reaches them. This is the exact
     * case the pre-fix {@code isTree} missed, and it is what turns "fell the trunk" into "fell all four
     * columns of an irregular multi-trunk tree".
     */
    @GameTest(template = "empty")
    public static void lumberAxeFellsAMultiColumnTrunk(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_LUMBERAXE.get(), "stone");
        BlockPos shortCorner = ORIGIN;
        List<BlockPos> tallCorners = List.of(ORIGIN.offset(1, 0, 0), ORIGIN.offset(0, 0, 1), ORIGIN.offset(1, 0, 1));

        // Canopy first, trunk second (as in lumberAxeFellsTheTrunkAndStopsAtNonLog above), so the
        // canopy fill below doesn't overwrite the tall columns' own topmost logs with leaves. Canopy
        // only at the tall columns' own top (y=5), nowhere near the short corner's top (y=3): a
        // single-column climb from the short corner never sees it.
        fill(helper, ORIGIN.offset(1, 5, 1), 2, persistentLeaves());
        for (int y = 0; y < 3; y++) {
            helper.setBlock(shortCorner.offset(0, y, 0), Blocks.DARK_OAK_LOG);
        }
        for (BlockPos corner : tallCorners) {
            for (int y = 0; y < 5; y++) {
                helper.setBlock(corner.offset(0, y, 0), Blocks.DARK_OAK_LOG);
            }
        }

        helper.startSequence()
                .thenExecute(() -> player.gameMode.destroyBlock(helper.absolutePos(shortCorner)))
                .thenWaitUntil(() -> {
                    for (int y = 0; y < 3; y++) {
                        helper.assertBlockPresent(Blocks.AIR, shortCorner.offset(0, y, 0));
                    }
                    for (BlockPos corner : tallCorners) {
                        for (int y = 0; y < 5; y++) {
                            helper.assertBlockPresent(Blocks.AIR, corner.offset(0, y, 0));
                        }
                    }
                })
                .thenSucceed();
    }

    /**
     * issue #299: {@link AoeHarvest}'s chop task spreads a fell across ticks -- a trunk taller than
     * one tick's {@code BLOCKS_PER_TICK} budget must still be standing right after the first tick, and
     * fully gone only some ticks later.
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void lumberAxeFellsALargeTreeAcrossTicks(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_LUMBERAXE.get(), "stone");
        int height = 20; // extra logs (19) comfortably clear one tick's 8-block budget.
        // Canopy first, trunk second, so the canopy fill doesn't overwrite the trunk's own topmost
        // logs with leaves (as in lumberAxeFellsTheTrunkAndStopsAtNonLog above).
        fill(helper, ORIGIN.offset(0, height, 0), 2, persistentLeaves());
        for (int y = 0; y < height; y++) {
            helper.setBlock(ORIGIN.offset(0, y, 0), Blocks.OAK_LOG);
        }

        helper.startSequence()
                .thenExecute(() -> player.gameMode.destroyBlock(helper.absolutePos(ORIGIN)))
                .thenIdle(1)
                .thenExecute(() -> {
                    boolean anyStanding = false;
                    for (int y = 1; y < height; y++) {
                        anyStanding |= !helper.getBlockState(ORIGIN.offset(0, y, 0)).isAir();
                    }
                    helper.assertTrue(anyStanding,
                            "a tree taller than one tick's budget must not fell in a single tick");
                })
                .thenWaitUntil(() -> {
                    for (int y = 0; y < height; y++) {
                        helper.assertBlockPresent(Blocks.AIR, ORIGIN.offset(0, y, 0));
                    }
                })
                .thenSucceed();
    }

    /**
     * Issue #1496: sneaking, the lumber axe takes the aimed log of a real tree and leaves the other
     * five, for 1 durability; standing up again fells what is left. The plan, which the client's
     * outline and cracks draw, is empty for the first swing and has the four logs above for the second.
     */
    @GameTest(template = "empty")
    public static void sneakingLumberAxeTakesOneLogAndStandingFells(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_LUMBERAXE.get(), "stone");
        ItemStack axe = player.getMainHandItem();
        fill(helper, ORIGIN.offset(0, 6, 0), 1, persistentLeaves());
        for (int y = 0; y < 6; y++) {
            helper.setBlock(ORIGIN.offset(0, y, 0), Blocks.OAK_LOG);
        }

        helper.startSequence()
                .thenExecute(() -> {
                    player.setShiftKeyDown(true);
                    helper.assertTrue(planned(helper, player, ORIGIN).isEmpty(),
                            "a sneaking swing must plan no extra block, planned " + planned(helper, player, ORIGIN));
                    player.gameMode.destroyBlock(helper.absolutePos(ORIGIN));
                })
                // A fell runs over the next ticks, so give one the time it would need to show itself.
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertBlockPresent(Blocks.AIR, ORIGIN);
                    for (int y = 1; y < 6; y++) {
                        helper.assertBlockPresent(Blocks.OAK_LOG, ORIGIN.offset(0, y, 0));
                    }
                    helper.assertTrue(axe.getDamageValue() == 1,
                            "one log must cost 1 durability, cost " + axe.getDamageValue());
                    player.setShiftKeyDown(false);
                    helper.assertTrue(planned(helper, player, ORIGIN.above()).size() == 4,
                            "a standing swing must plan the four logs above, planned "
                                    + planned(helper, player, ORIGIN.above()));
                    player.gameMode.destroyBlock(helper.absolutePos(ORIGIN.above()));
                })
                .thenWaitUntil(() -> {
                    for (int y = 1; y < 6; y++) {
                        helper.assertBlockPresent(Blocks.AIR, ORIGIN.offset(0, y, 0));
                    }
                })
                .thenSucceed();
    }

    /** Issue #1496's own case: one log out of a cabin wall, where a standing swing takes a 3x3x3 cube. */
    @GameTest(template = "empty")
    public static void sneakingLumberAxeTakesOneLogFromAWall(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_LUMBERAXE.get(), "stone");
        fill(helper, ORIGIN, 2, Blocks.OAK_LOG.defaultBlockState());
        helper.assertTrue(planned(helper, player, ORIGIN).size() == 26,
                "standing, the plan must be the cube, planned " + planned(helper, player, ORIGIN).size());
        player.setShiftKeyDown(true);
        helper.startSequence()
                .thenExecute(() -> player.gameMode.destroyBlock(helper.absolutePos(ORIGIN)))
                .thenIdle(5)
                .thenExecute(() -> {
                    int gone = countAir(helper, ORIGIN, 2);
                    helper.assertTrue(gone == 1, "sneaking must take one log out of the wall, took " + gone);
                    helper.assertTrue(player.getMainHandItem().getDamageValue() == 1,
                            "and cost 1 durability, cost " + player.getMainHandItem().getDamageValue());
                })
                .thenSucceed();
    }

    /**
     * With {@code lumberAxeSneak} off, or the classic preset on, a sneaking swing fells like a standing
     * one and keeps the felling speed. The swing decides its blocks at once, so both options are back to
     * their old values before any other test ticks.
     */
    @GameTest(template = "empty")
    public static void sneakingLumberAxeFellsWithTheToggleOff(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_LUMBERAXE.get(), "stone");
        fill(helper, ORIGIN, 2, Blocks.OAK_LOG.defaultBlockState());
        BlockPos origin = helper.absolutePos(ORIGIN);
        BlockState log = helper.getBlockState(ORIGIN);
        float standing = player.getDestroySpeed(log, origin);
        player.setShiftKeyDown(true);

        boolean classic = ForgeweaveConfig.CLASSIC.get();
        ForgeweaveConfig.CLASSIC.set(true);
        try {
            helper.assertTrue(planned(helper, player, ORIGIN).size() == 26, "classic must fell while sneaking");
        } finally {
            ForgeweaveConfig.CLASSIC.set(classic);
        }
        boolean sneak = ForgeweaveConfig.LUMBER_AXE_SNEAK.get();
        ForgeweaveConfig.LUMBER_AXE_SNEAK.set(false);
        try {
            helper.assertTrue(player.getDestroySpeed(log, origin) == standing, "the toggle off must keep the felling speed");
            player.gameMode.destroyBlock(origin);
        } finally {
            ForgeweaveConfig.LUMBER_AXE_SNEAK.set(sneak);
        }
        helper.succeedWhen(() -> {
            int gone = countAir(helper, ORIGIN, 2);
            helper.assertTrue(gone == 27, "with the toggle off sneaking must take the cube, took " + gone);
        });
    }

    /**
     * One block, one block's speed: sneaking lifts the lumber axe's 0.35 felling penalty on wood and on
     * nothing it is not made for. Read through {@code Player#getDestroySpeed}, so the real event runs.
     */
    @GameTest(template = "empty")
    public static void sneakingLumberAxeMinesWithoutTheFellingPenalty(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_LUMBERAXE.get(), "iron");
        player.setOnGround(true);
        helper.setBlock(ORIGIN, Blocks.OAK_LOG);
        helper.setBlock(ORIGIN.above(), Blocks.STONE);
        BlockState log = helper.getBlockState(ORIGIN);
        BlockState stone = helper.getBlockState(ORIGIN.above());
        float standing = player.getDestroySpeed(log, helper.absolutePos(ORIGIN));
        float standingStone = player.getDestroySpeed(stone, helper.absolutePos(ORIGIN.above()));
        player.setShiftKeyDown(true);
        float sneaking = player.getDestroySpeed(log, helper.absolutePos(ORIGIN));
        helper.assertTrue(Math.abs(sneaking * ToolConstants.LUMBERAXE.miningSpeedModifier() - standing) < 0.01F,
                "sneaking must lift the 0.35 penalty, standing " + standing + ", sneaking " + sneaking);
        helper.assertTrue(player.getDestroySpeed(stone, helper.absolutePos(ORIGIN.above())) == standingStone,
                "stone is no work for a lumber axe, so sneaking must not change its speed there");
        helper.succeed();
    }

    /** Only the lumber axe has the rule: every other area tool plans the same blocks sneaking, at the same speed. */
    @GameTest(template = "empty")
    public static void sneakingChangesNoOtherAreaTool(GameTestHelper helper) {
        assertSneakChangesNothing(helper, ForgeweaveItems.TOOL_HAMMER.get(), Blocks.STONE.defaultBlockState(), 8);
        assertSneakChangesNothing(helper, ForgeweaveItems.TOOL_EXCAVATOR.get(), Blocks.DIRT.defaultBlockState(), 8);
        assertSneakChangesNothing(helper, ForgeweaveItems.TOOL_SCYTHE.get(), persistentLeaves(), 26);
        helper.succeed();
    }

    private static void assertSneakChangesNothing(GameTestHelper helper, ToolItem tool, BlockState block, int extra) {
        ServerPlayer player = holdingLargeTool(helper, tool, "stone");
        fill(helper, ORIGIN, 2, block);
        float speed = player.getDestroySpeed(block, helper.absolutePos(ORIGIN));
        player.setShiftKeyDown(true);
        int sneaking = planned(helper, player, ORIGIN).size();
        helper.assertTrue(sneaking == extra, tool + " must still take " + extra + " blocks sneaking, planned " + sneaking);
        helper.assertTrue(player.getDestroySpeed(block, helper.absolutePos(ORIGIN)) == speed,
                tool + " must mine at the same speed sneaking");
    }

    /** The extra blocks a swing at {@code pos} would take, read the way the client's outline reads them. */
    private static List<BlockPos> planned(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
        BlockPos origin = helper.absolutePos(pos);
        return AoeHarvest.plan(player.getMainHandItem(), player, origin, helper.getLevel().getBlockState(origin), false)
                .extra();
    }

    /**
     * issue #299: upstream {@code LumberAxe#isEffective}'s {@code GOURD}/{@code CACTUS} materials --
     * pumpkin (already in vanilla's {@code mineable/axe}) and cactus (added to it by
     * {@code ForgeweaveBlockTagsProvider}, the one member upstream's set has that vanilla's tag lacked).
     */
    @GameTest(template = "empty")
    public static void lumberAxeIsEffectiveOnGourdsAndCactus(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ItemStack lumberaxe = largeTool(helper, player, ForgeweaveItems.TOOL_LUMBERAXE.get(), "stone");

        Tool tool = lumberaxe.get(DataComponents.TOOL);
        helper.assertTrue(tool != null, "an assembled lumber axe must carry a tool component");

        BlockState pumpkin = Blocks.PUMPKIN.defaultBlockState();
        helper.assertTrue(tool.isCorrectForDrops(pumpkin), "the lumber axe must be correct-for-drops on pumpkin");
        helper.assertTrue(tool.getMiningSpeed(pumpkin) > 1.0F, "pumpkin-cutting speed must be above the default");

        BlockState cactus = Blocks.CACTUS.defaultBlockState();
        helper.assertTrue(tool.isCorrectForDrops(cactus), "the lumber axe must be correct-for-drops on cactus");
        helper.assertTrue(tool.getMiningSpeed(cactus) > 1.0F, "cactus-cutting speed must be above the default");
        helper.succeed();
    }

    // ------------------------------------------------------------------ vein mining

    /**
     * The vein mine follows connected ore and stops at the maintainer's 64-block cap (2026-08-12).
     * The scene is a 5x5x5 solid block of ore -- 125 connected blocks, comfortably past the cap -- so
     * "stopped at the cap" and "ran out of ore" cannot be confused for each other.
     */
    @GameTest(template = "empty")
    public static void veinMineStopsAtTheBlockCap(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_VEIN_HAMMER.get(), "stone");
        VeinmineKey.set(player, true); // #719: the vein only runs while the key is held
        BlockPos center = new BlockPos(3, 3, 3);
        fill(helper, center, 2, Blocks.IRON_ORE.defaultBlockState());

        int broken = breakAndCount(helper, player, center, 2);

        helper.assertTrue(broken == AoeHarvest.VEIN_LIMIT + 1,
                "expected the origin plus the " + AoeHarvest.VEIN_LIMIT + "-block cap, broke " + broken);
        helper.succeed();
    }

    /** A vein is only the connected run: ore with a block of stone between it is a different vein. */
    @GameTest(template = "empty")
    public static void veinMineTakesOnlyTheConnectedVein(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_VEIN_HAMMER.get(), "stone");
        VeinmineKey.set(player, true); // #719: the vein only runs while the key is held
        helper.setBlock(ORIGIN, Blocks.IRON_ORE);
        helper.setBlock(ORIGIN.offset(1, 0, 0), Blocks.IRON_ORE);
        helper.setBlock(ORIGIN.offset(2, 0, 0), Blocks.STONE);
        BlockPos detached = ORIGIN.offset(3, 0, 0);
        helper.setBlock(detached, Blocks.IRON_ORE);

        player.gameMode.destroyBlock(helper.absolutePos(ORIGIN));

        helper.assertBlockPresent(Blocks.AIR, ORIGIN.offset(1, 0, 0));
        helper.assertBlockPresent(Blocks.STONE, ORIGIN.offset(2, 0, 0));
        helper.assertBlockPresent(Blocks.IRON_ORE, detached);
        helper.succeed();
    }

    // ------------------------------------------------------------------ scythe

    /**
     * The scythe harvests a 3x3x3 of mature wheat and replants every one of them: the crops are back
     * at age 0 rather than gone, which is what separates a harvest from a break.
     */
    @GameTest(template = "empty")
    public static void scytheHarvestsAndReplantsCrops(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_SCYTHE.get(), "stone");
        BlockState mature = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
        List<BlockPos> crops = List.of(ORIGIN, ORIGIN.offset(1, 0, 0), ORIGIN.offset(-1, 0, 1));
        for (BlockPos pos : crops) {
            helper.setBlock(pos.below(), Blocks.FARMLAND);
            helper.setBlock(pos, mature);
        }

        BlockPos clicked = helper.absolutePos(ORIGIN);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(clicked), Direction.UP, clicked, false)));

        for (BlockPos pos : crops) {
            BlockState state = helper.getBlockState(pos);
            helper.assertTrue(state.is(Blocks.WHEAT), "a harvested crop must be replanted, found " + state);
            helper.assertTrue(state.getValue(CropBlock.AGE) == 0,
                    "a replanted crop must start over, found age " + state.getValue(CropBlock.AGE));
        }
        helper.succeed();
    }

    /**
     * The scythe's area attack passes the blow to everything around what it hit (upstream's own
     * sweep).
     *
     * <p>timeoutTicks: the sweep needs the level's <em>entity index</em> to serve the pigs, and a
     * GameTest server runs unthrottled -- game ticks race far ahead of the async chunk promotion
     * that makes a freshly force-loaded plot's entities query-visible, so the default 100 ticks can
     * elapse in well under a second of wall time while the index is still empty (reproduced locally
     * at a plot 12.6M blocks out). The wait below is on the index itself; the budget buys the chunk
     * system the wall time it needs.
     */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void scytheAttackHitsEveryoneAroundTheTarget(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_SCYTHE.get(), "stone");
        Pig target = staticAdultPig(helper, new BlockPos(2, 2, 2));
        Pig bystander = staticAdultPig(helper, new BlockPos(2, 2, 3));
        Pig outOfReach = staticAdultPig(helper, new BlockPos(2, 2, 6));
        float before = bystander.getHealth();
        float outOfReachBefore = outOfReach.getHealth();

        // The sweep finds its bystanders through the level's entity index, which registers freshly
        // spawned entities asynchronously -- in a just-force-loaded plot that can lag several ticks
        // (one CI-only failure, 2026-08-12; see SpawnCapture for the mechanism). A fixed settle
        // tick was not a guarantee, so wait until the index actually serves all three pigs before
        // swinging. The edge assertion stays exact.
        helper.startSequence()
                .thenWaitUntil(() -> SpawnCapture.assertIndexServes(helper, target, bystander, outOfReach))
                .thenExecute(() -> {
                    DamageSource source = helper.getLevel().damageSources().playerAttack(player);
                    helper.assertTrue(source.getWeaponItem() == player.getMainHandItem(),
                            "the blow must be attributed to the scythe being tested");
                    target.hurt(source, 2.0F);
                })
                .thenWaitUntil(() -> helper.assertTrue(bystander.getHealth() < before,
                        "the scythe's area attack must reach a second target, it read " + bystander.getHealth()))
                .thenExecute(() -> {
                    helper.assertTrue(outOfReach.getHealth() == outOfReachBefore,
                            "the area attack must have an edge; a pig four blocks away took "
                                    + (outOfReachBefore - outOfReach.getHealth()));
                    target.discard();
                    bystander.discard();
                    outOfReach.discard();
                })
                .thenSucceed();
    }

    /** Issue #1511: the area attack leaves the attacker's team alone and still hits everyone else. */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void scytheAttackSkipsAllies(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_SCYTHE.get(), "stone");
        Pig target = staticAdultPig(helper, new BlockPos(2, 2, 2));
        Pig teammate = staticAdultPig(helper, new BlockPos(2, 2, 3));
        Pig stranger = staticAdultPig(helper, new BlockPos(3, 2, 2));
        float before = teammate.getHealth();

        helper.startSequence()
                .thenWaitUntil(() -> SpawnCapture.assertIndexServes(helper, target, teammate, stranger))
                .thenExecute(() -> {
                    Scoreboard scoreboard = helper.getLevel().getScoreboard();
                    PlayerTeam team = scoreboard.addPlayerTeam("scythe_sweep");
                    try {
                        scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
                        scoreboard.addPlayerToTeam(teammate.getScoreboardName(), team);
                        target.hurt(helper.getLevel().damageSources().playerAttack(player), 2.0F);
                    } finally {
                        scoreboard.removePlayerTeam(team);
                    }
                    helper.assertTrue(stranger.getHealth() < before, "the area attack must still reach a stranger");
                    helper.assertTrue(teammate.getHealth() == before,
                            "the area attack must skip a teammate, it took " + (before - teammate.getHealth()));
                    target.discard();
                    teammate.discard();
                    stranger.discard();
                })
                .thenSucceed();
    }

    /**
     * docs/SCOPE.md issue #298: upstream's {@code Scythe#breakExtraBlock} is
     * {@code isSilkTouch(stack) ? shearExtraBlock(...) : ToolHelper.breakExtraBlock(...)} -- but
     * {@code shearExtraBlock}'s own fallback, for a block that isn't {@code IShearable}, is that
     * exact same {@code breakExtraBlock}. Read plainly, upstream's extra blocks break either way;
     * Silk Touch only adds a shearing attempt in front. So the full cube goes without Silk Touch too
     * (see {@link AoeHarvest#canBreakExtra}'s javadoc for the drop-side adaptation note) -- this test
     * pins that against the earlier, incorrect draft of this fix, which nerfed the AoE to nothing
     * without the enchantment.
     */
    @GameTest(template = "empty")
    public static void scytheAoeBreaksExtraBlocksWithoutSilkTouch(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_SCYTHE.get(), "cobalt");
        // Persistent leaves: in the scythe's own mineable/hoe tag (unlike stone, which the scythe was
        // never correct-tool-for-drops on -- this has to be a block canBreakExtra would otherwise
        // take), and not subject to natural decay racing the assertions below.
        //
        // Radius 2, not 1 (issue #438): upstream's calcAOEBlocks centres only width and height on the
        // block hit -- depth runs from the mined face *into* the block, so a 3x3x3 is a 3x3 face three
        // deep rather than a cube centred on the origin. A radius-1 scene only ever held two of those
        // three layers. Cobalt, not stone, because 27 leaf blocks outlast a stone scythe.
        fill(helper, ORIGIN, 2, persistentLeaves());

        int broken = breakAndCount(helper, player, ORIGIN, 2);

        helper.assertTrue(broken == 27,
                "a silk-touch-less scythe must still break its full 3x3x3 (origin + 26), broke " + broken);
        helper.assertTrue(droppedLeavesItem(helper, ORIGIN).isEmpty(),
                "without Silk Touch, no leaf block itself should drop -- vanilla's own leaves loot "
                        + "table only awards that item to a silk-touch tool");
        helper.succeed();
    }

    /**
     * As above, with Silk Touch enchanted onto the assembled scythe: the same full 3x3x3 cube goes
     * (Silk Touch never changes <em>whether</em> the AoE breaks anything upstream), but the drops
     * differ -- {@code ServerPlayerGameMode#destroyBlock} reads the swinging player's actual held
     * item, enchantments included, so a silk-touch scythe's AoE gets the leaf block itself back
     * (vanilla's leaves loot table's own silk-touch branch) with no Forgeweave-side shearing code
     * needed. That is this architecture's equivalent of upstream's {@code shearExtraBlock} intent.
     */
    @GameTest(template = "empty")
    public static void scytheAoeDropsTheLeafBlockItselfWithSilkTouch(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_SCYTHE.get(), "cobalt");
        ItemStack scythe = player.getMainHandItem();
        scythe.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SILK_TOUCH), 1);
        // Radius 2 and cobalt for the same two reasons as the test above (issue #438).
        fill(helper, ORIGIN, 2, persistentLeaves());

        int broken = breakAndCount(helper, player, ORIGIN, 2);

        helper.assertTrue(broken == 27,
                "a silk-touch scythe must break its full 3x3x3 (origin + 26), broke " + broken);
        helper.assertTrue(droppedLeavesItem(helper, ORIGIN).isPresent(),
                "with Silk Touch, at least one leaf block itself must drop");
        helper.succeed();
    }

    /**
     * docs/SCOPE.md issue #467: upstream's {@code Scythe#itemInteractionForEntity}/{@code
     * #getAoeEntities} shears every {@link net.neoforged.neoforge.common.IShearable} entity in the
     * 3x3x3 around the one right-clicked, not just the one clicked -- the kama's own reach is the
     * single-entity case this widens. A sheep two blocks off the clicked one (outside the 3x3x3 cube)
     * proves the shape has an edge, same idiom as {@link #hammerBreaksExactlyNineBlocks}'s tenth block.
     */
    @GameTest(template = "empty")
    public static void scytheShearsEveryShearableEntityInA3x3x3AreaAroundTheTarget(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_SCYTHE.get(), "stone");
        ItemStack scythe = player.getMainHandItem();

        Sheep target = spawnUnshornSheep(helper, ORIGIN);
        Sheep withinArea = spawnUnshornSheep(helper, ORIGIN.offset(1, 0, 0));
        Sheep outOfReach = spawnUnshornSheep(helper, ORIGIN.offset(3, 0, 0));

        InteractionResult result = scythe.getItem().interactLivingEntity(scythe, player, target, InteractionHand.MAIN_HAND);

        helper.assertTrue(result.consumesAction(), "shearing a ready sheep must consume the interaction");
        helper.assertTrue(target.isSheared(), "the clicked sheep must end up sheared");
        helper.assertTrue(withinArea.isSheared(), "a sheep inside the 3x3x3 area must also be sheared");
        helper.assertFalse(outOfReach.isSheared(), "a sheep outside the 3x3x3 area must be left alone");
        target.discard();
        withinArea.discard();
        outOfReach.discard();
        helper.succeed();
    }

    // ------------------------------------------------------------------ combat riders

    /**
     * Every rider the maintainer decided on (2026-08-12) is attached, and attached through the shared
     * pipeline rather than by a tool class of its own -- {@link CombatSeams#seams} is exactly what the
     * per-hit hooks iterate. Asserted against {@link ForgeweaveInnates}'s own constants, which is
     * where the magnitudes live: a rider resolving to a different seam entirely is what this catches,
     * and it is the failure a behavioral test on a 20%-chance effect would miss.
     */
    @GameTest(template = "empty")
    public static void everyLargeToolCarriesItsRider(GameTestHelper helper) {
        assertRider(helper, ForgeweaveItems.TOOL_HAMMER.get(), "hammer", ForgeweaveInnates.HAMMER_SEAM);
        assertRider(helper, ForgeweaveItems.TOOL_EXCAVATOR.get(), "excavator", ForgeweaveInnates.FLAT_SMACK_SEAM);
        assertRider(helper, ForgeweaveItems.TOOL_LUMBERAXE.get(), "lumber axe", ForgeweaveInnates.TIMBER_SEAM);
        assertRider(helper, ForgeweaveItems.TOOL_SCYTHE.get(), "scythe", ForgeweaveInnates.SWEEP_SEAM);
        assertRider(helper, ForgeweaveItems.TOOL_VEIN_HAMMER.get(), "vein hammer", ForgeweaveInnates.CRUSHING_BLOW_SEAM);
        helper.succeed();
    }

    /**
     * A rider firing for real, on the one that is deterministic and observable: the lumber axe's
     * "timber" adds 15% against a target that has lost no health, and nothing against one that has.
     */
    @GameTest(template = "empty")
    public static void lumberAxeHitsHarderOnAFullHealthTarget(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_LUMBERAXE.get(), "stone");
        DamageSource source = helper.getLevel().damageSources().playerAttack(player);

        Pig fresh = helper.spawn(EntityTypes.PIG, new BlockPos(2, 2, 2));
        float freshMax = fresh.getMaxHealth();
        fresh.hurt(source, 4.0F);
        float firstBlow = freshMax - fresh.getHealth();

        fresh.damageCooldownTime = 0;
        fresh.hurt(source, 4.0F);
        float secondBlow = freshMax - fresh.getHealth() - firstBlow;

        helper.assertTrue(firstBlow > secondBlow,
                "timber must make the first blow the bigger one, got " + firstBlow + " then " + secondBlow);
        fresh.discard();
        helper.succeed();
    }

    /**
     * The hammer's flat +3..+6 bonus damage against the undead (parity audit T35, issue #466,
     * upstream {@code Hammer#dealDamage}'s {@code damage += 3 + random.nextInt(4)}), run at the seam
     * level rather than through a real {@code hurt()} call so the assertion is about the seam's own
     * math, not vanilla's armor mitigation on top of it (a zombie carries base armor).
     */
    @GameTest(template = "empty")
    public static void hammerDealsBonusDamageAgainstTheUndead(GameTestHelper helper) {
        ServerPlayer player = holdingLargeTool(helper, ForgeweaveItems.TOOL_HAMMER.get(), "stone");
        ItemStack hammer = player.getMainHandItem();
        Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(2, 2, 2));
        zombie.setNoAi(true);
        Pig pig = helper.spawn(EntityTypes.PIG, new BlockPos(3, 2, 3));

        for (int i = 0; i < 20; i++) {
            float bonus = preHit(helper, player, hammer, zombie, 2.0F) - 2.0F;
            helper.assertTrue(bonus >= 3.0F && bonus <= 6.0F,
                    "expected +3..+6 against the undead, got bonus " + bonus);
        }
        float vsPig = preHit(helper, player, hammer, pig, 2.0F);
        helper.assertTrue(Math.abs(vsPig - 2.0F) < 0.001F,
                "the undead bonus must not touch a living target, got " + vsPig);

        zombie.discard();
        pig.discard();
        helper.succeed();
    }

    // ------------------------------------------------------------------ helpers

    /** One hit's damage after every seam the tool carries has adjusted it, without landing a real blow. */
    private static float preHit(GameTestHelper helper, Player attacker, ItemStack weapon, LivingEntity target,
            float damage) {
        CombatHit hit = new CombatHit(helper.getLevel(), weapon, attacker, target,
                helper.getLevel().damageSources().playerAttack(attacker));
        float result = damage;
        for (CombatSeam seam : CombatProviders.seams(weapon)) {
            result = seam.preHit(hit, damage, result);
        }
        return result;
    }

    /** Assembles {@code tool} at a Tool Forge and puts it in a real server player's main hand. */
    private static ServerPlayer holdingLargeTool(GameTestHelper helper, ToolItem tool, String material) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        // Survival, not the mock player's default: a creative break skips ItemStack#mineBlock
        // entirely, so the per-block durability cost these tests are about would never be charged.
        player.setGameMode(GameType.SURVIVAL);
        ItemStack assembled = largeTool(helper, player, tool, material);
        helper.assertTrue(assembled.is(tool), "the Tool Forge must build the tool under test, got " + assembled);
        player.setItemInHand(InteractionHand.MAIN_HAND, assembled);
        return player;
    }

    /**
     * One large tool, every part of the same material -- no large-tool behavior here depends on the
     * parts differing, and a four-part tool would otherwise need four names at every call site.
     */
    private static ItemStack largeTool(GameTestHelper helper, Player player, ToolItem tool, String material) {
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryFor(tool);
        return ToolAssembly.assembleAtForge(helper, player, STATION, entry,
                Collections.nCopies(entry.slotCount(), material));
    }

    /** Oak leaves that won't decay mid-test, so a break count taken right after the swing is exact. */
    private static BlockState persistentLeaves() {
        return Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    /**
     * Whether a dropped {@code minecraft:oak_leaves} item entity exists anywhere in the 3x3x3 area
     * around {@code center} -- vanilla's own leaves loot table only ever awards the leaf block itself
     * to a silk-touch tool, never otherwise, which is what makes this a clean silk-touch signal.
     */
    private static Optional<ItemEntity> droppedLeavesItem(GameTestHelper helper, BlockPos center) {
        AABB area = new AABB(helper.absolutePos(center)).inflate(2.0);
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream()
                .filter(item -> item.getItem().is(Items.OAK_LEAVES))
                .findAny();
    }

    /** A solid cube of {@code state} of the given radius, centered on {@code center}. */
    private static void fill(GameTestHelper helper, BlockPos center, int radius, BlockState state) {
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    helper.setBlock(center.offset(x, y, z), state);
                }
            }
        }
    }

    /** Breaks {@code origin} as the player would, and counts how much of the cube around it went. */
    private static int breakAndCount(GameTestHelper helper, ServerPlayer player, BlockPos origin, int radius) {
        player.gameMode.destroyBlock(helper.absolutePos(origin));
        return countAir(helper, origin, radius);
    }

    private static int countAir(GameTestHelper helper, BlockPos origin, int radius) {
        int broken = 0;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    if (helper.getBlockState(origin.offset(x, y, z)).isAir()) {
                        broken++;
                    }
                }
            }
        }
        return broken;
    }

    /** That {@code large}'s assembled tool resolves to exactly {@code expected} through the pipeline. */
    private static void assertRider(GameTestHelper helper, ToolItem large, String name,
            CombatSeam expected) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ItemStack tool = largeTool(helper, player, large, "stone");
        List<CombatSeam> seams = CombatProviders.seams(tool);
        helper.assertTrue(seams.stream().anyMatch(seam -> seam == expected),
                "the " + name + " must carry its innate through the combat seams, got " + seams);
    }

    /** An unsheared white sheep at {@code pos}, ready for a shear test. */
    private static Sheep spawnUnshornSheep(GameTestHelper helper, BlockPos pos) {
        Sheep sheep = helper.spawn(EntityTypes.SHEEP, pos);
        sheep.setSheared(false);
        sheep.setColor(DyeColor.WHITE);
        return sheep;
    }

    /**
     * A pig with every source of spawn randomness removed: no AI (it cannot wander off its block
     * between spawn and blow) and forced adult (a randomly-spawned baby's hitbox is small enough to
     * slip out of an AoE reach assertion). The scythe sweep test failed on every CI run and almost
     * never locally, which is what per-run spawn randomness looks like across differently-seeded
     * machines.
     */
    private static Pig staticAdultPig(GameTestHelper helper, BlockPos pos) {
        Pig pig = helper.spawn(EntityTypes.PIG, pos);
        pig.setNoAi(true);
        pig.setBaby(false);
        pig.snapTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(
                pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5)));
        return pig;
    }
}
