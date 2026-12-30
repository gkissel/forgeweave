package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatDefense;
import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.DefendedBlow;
import dev.gkissel.forgeweave.block.CraftingStationBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SideInventory;
import dev.gkissel.forgeweave.combat.BroadswordSweep;
import dev.gkissel.forgeweave.combat.Channeling;
import dev.gkissel.forgeweave.combat.LightningOnHit;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.StationGroup;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.AreaPermission;
import dev.gkissel.forgeweave.trait.FertilizeOnUse;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;
import dev.gkissel.forgeweave.trait.LowHealthBurst;
import dev.gkissel.forgeweave.trait.StoredRetaliation;

/**
 * Every effect that reaches past the clicked block or entity asks for each one it reaches, in the name of the
 * player behind it, and does nothing to one that is refused. {@link Guard} stands in for a mod that protects a
 * place: it listens to the events NeoForge posts for the same thing done by hand and cancels them there.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class AreaPermissionGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final BlockPos CENTER = new BlockPos(6, 2, 6);
    /** Where a player stands who has to be in reach of {@link #CENTER} but not on it. */
    private static final BlockPos STANDING = new BlockPos(6, 2, 4);

    // ------------------------------------------------------------------ blocks

    @GameTest(template = "empty")
    public static void scytheHarvestsOnlyTheCropsItMay(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_SCYTHE.get());
        ItemStack scythe = player.getMainHandItem();
        field(helper);
        try (Guard guard = Guard.against(player, east(helper))) {
            click(player, helper.absolutePos(CENTER));
        }
        for (BlockPos pos : around(CENTER)) {
            boolean refused = pos.getX() > CENTER.getX();
            helper.assertTrue(age(helper, pos) == (refused ? 7 : 0),
                    pos.toShortString() + (refused ? " is refused and must stay ripe" : " must be harvested") + ", age " + age(helper, pos));
        }
        helper.assertTrue(scythe.getDamageValue() == 6, "6 crops cost 6 durability, got " + scythe.getDamageValue());
        helper.assertTrue(drops(helper).stream().noneMatch(drop -> drop.getX() > helper.absolutePos(CENTER).getX() + 1.0),
                "a refused crop must drop nothing");
        helper.succeed();
    }

    /** A place that lets a crop be broken but nothing planted: the harvest is both, so it does not happen. */
    @GameTest(template = "empty")
    public static void aCropThatMayNotBeReplantedDropsNothing(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_SCYTHE.get());
        field(helper);
        try (Guard guard = new Guard().refuse(BlockEvent.EntityPlaceEvent.class, event -> true)) {
            click(player, helper.absolutePos(CENTER));
        }
        for (BlockPos pos : around(CENTER)) {
            helper.assertTrue(age(helper, pos) == 7, pos.toShortString() + " must stay ripe");
        }
        helper.assertTrue(drops(helper).isEmpty(), "nothing was harvested, but it dropped " + drops(helper));
        helper.assertTrue(player.getMainHandItem().getDamageValue() == 0, "and it must cost nothing");
        helper.succeed();
    }

    /** A machine's fake player is asked about as itself, so one that belongs to the owner still works. */
    @GameTest(template = "empty")
    public static void aFakePlayerIsAskedAboutByItsOwnName(GameTestHelper helper) {
        ItemStack scythe = holding(helper, ForgeweaveItems.TOOL_SCYTHE.get()).getMainHandItem();
        ServerPlayer stranger = fakePlayer(helper, "AreaStranger", scythe.copy());
        ServerPlayer friend = fakePlayer(helper, "AreaFriend", scythe.copy());
        field(helper);
        try (Guard guard = Guard.against(stranger, pos -> true)) {
            click(stranger, helper.absolutePos(CENTER));
            helper.assertTrue(around(CENTER).stream().allMatch(pos -> age(helper, pos) == 7), "the stranger's scythe must harvest nothing");
            click(friend, helper.absolutePos(CENTER));
            helper.assertTrue(around(CENTER).stream().allMatch(pos -> age(helper, pos) == 0), "the friend's must harvest all of it");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void shovelsAndAxesChangeOnlyTheBlocksTheyMay(GameTestHelper helper) {
        ServerPlayer digger = holding(helper, ForgeweaveItems.TOOL_EXCAVATOR.get());
        assertAreaChange(helper, digger, Blocks.GRASS_BLOCK, Blocks.DIRT_PATH);
        ServerPlayer chopper = holding(helper, ForgeweaveItems.TOOL_LUMBERAXE.get());
        assertAreaChange(helper, chopper, Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG);
        helper.succeed();
    }

    private static void assertAreaChange(GameTestHelper helper, ServerPlayer player, Block from, Block to) {
        around(CENTER).forEach(pos -> {
            helper.setBlock(pos, from);
            helper.setBlock(pos.above(), Blocks.AIR);
        });
        player.getMainHandItem().setDamageValue(0);
        lookDownAt(helper, player);
        try (Guard guard = Guard.against(player, east(helper))) {
            click(player, helper.absolutePos(CENTER));
        }
        int changed = 0;
        for (BlockPos pos : around(CENTER)) {
            boolean isChanged = helper.getBlockState(pos).is(to);
            helper.assertTrue(isChanged == pos.getX() <= CENTER.getX(), pos.toShortString() + " is " + helper.getBlockState(pos));
            changed += isChanged ? 1 : 0;
        }
        int cost = player.getMainHandItem().getDamageValue();
        helper.assertTrue(cost == changed, changed + " blocks changed for " + cost + " durability");
    }

    @GameTest(template = "empty")
    public static void hammerBreaksOnlyTheBlocksItMay(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_HAMMER.get());
        lookDownAt(helper, player);
        around(CENTER).forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        try (Guard guard = Guard.against(player, east(helper))) {
            player.gameMode.destroyBlock(helper.absolutePos(CENTER));
        }
        for (BlockPos pos : around(CENTER)) {
            helper.assertTrue(helper.getBlockState(pos).isAir() == pos.getX() <= CENTER.getX(), pos.toShortString() + " is " + helper.getBlockState(pos));
        }
        helper.assertTrue(player.getMainHandItem().getDamageValue() == 6, "6 blocks cost 6 durability, got " + player.getMainHandItem().getDamageValue());

        // The clicked block refused by a listener that comes after ours: the area must not go without it.
        around(CENTER).forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        BlockPos clicked = helper.absolutePos(CENTER);
        try (Guard guard = Guard.against(player, clicked::equals)) {
            player.gameMode.destroyBlock(clicked);
        }
        helper.assertTrue(around(CENTER).stream().allMatch(pos -> helper.getBlockState(pos).is(Blocks.STONE)),
                "a refused break must take no area with it");
        helper.succeed();
    }

    /** {@code veinseeker} charges 5 durability a block, and a block that was refused is none. */
    @GameTest(template = "empty")
    public static void veinseekerPaysOnlyForWhatItBroke(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get(), "veinseeker");
        for (int x = -2; x <= 3; x++) {
            helper.setBlock(CENTER.offset(x, 0, 0), Blocks.COAL_ORE);
        }
        try (Guard guard = Guard.against(player, east(helper))) {
            player.gameMode.destroyBlock(helper.absolutePos(CENTER));
        }
        helper.assertTrue(helper.getBlockState(CENTER.west(2)).isAir(), "the allowed end of the vein must go");
        helper.assertTrue(helper.getBlockState(CENTER.east()).is(Blocks.COAL_ORE), "the refused end must stay");
        int cost = player.getMainHandItem().getDamageValue();
        helper.assertTrue(cost == 11, "1 for the clicked block and 5 for each of the 2 others, got " + cost);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void quakecrumbleCracksOnlyTheBlocksItMay(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get());
        boolean cracked = false;
        try (Guard guard = Guard.against(player, east(helper))) {
            for (int i = 0; i < 200; i++) {
                List.of(CENTER, CENTER.east(), CENTER.west()).forEach(pos -> helper.setBlock(pos, Blocks.STONE));
                ForgeweaveTraits.QUAKECRUMBLE.afterBlockBreak(player.getMainHandItem(), helper.getLevel(),
                        Blocks.STONE.defaultBlockState(), helper.absolutePos(CENTER), player, true);
                cracked |= helper.getBlockState(CENTER.west()).isAir();
                helper.assertTrue(helper.getBlockState(CENTER.east()).is(Blocks.STONE), "a refused neighbour must not crack");
            }
        }
        helper.assertTrue(cracked, "an allowed neighbour must crack within 200 blocks");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tidebreakerTakesOnlyTheWaterItMay(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get());
        helper.setBlock(CENTER.east(), Blocks.WATER);
        helper.setBlock(CENTER.west(), Blocks.WATER);
        try (Guard guard = Guard.against(player, east(helper))) {
            ForgeweaveTraits.TIDEBREAKER.afterBlockBreak(player.getMainHandItem(), helper.getLevel(),
                    Blocks.STONE.defaultBlockState(), helper.absolutePos(CENTER), player, true);
        }
        helper.assertTrue(helper.getBlockState(CENTER.east()).is(Blocks.WATER), "refused water must stay");
        helper.assertTrue(helper.getBlockState(CENTER.west()).isAir(), "allowed water must go");
        clearFluids(helper);
        helper.succeed();
    }

    /** Magmaforge's lava and Fallout's deepslate, each first where it is refused and then where it is not. */
    @GameTest(template = "empty")
    public static void traitsPlaceBlocksOnlyWhereTheyMay(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get());
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (boolean refused : new boolean[] {true, false}) {
            boolean lava = false;
            boolean deepslate = false;
            try (Guard guard = Guard.against(player, pos -> refused)) {
                for (int i = 0; i < 600; i++) {
                    helper.setBlock(CENTER, Blocks.STONE);
                    helper.setBlock(CENTER.above(), Blocks.STONE);
                    ForgeweaveTraits.MAGMAFORGE.afterBlockBreak(player.getMainHandItem(), helper.getLevel(), stone, helper.absolutePos(CENTER), player, true);
                    ForgeweaveTraits.FALLOUT.afterBlockBreak(player.getMainHandItem(), helper.getLevel(), stone, helper.absolutePos(CENTER), player, true);
                    lava |= helper.getBlockState(CENTER).is(Blocks.LAVA);
                    deepslate |= helper.getBlockState(CENTER.above()).is(Blocks.DEEPSLATE);
                }
            }
            helper.assertTrue(lava != refused, "lava where it is " + (refused ? "refused" : "allowed") + ": " + lava);
            helper.assertTrue(deepslate != refused, "deepslate where it is " + (refused ? "refused" : "allowed") + ": " + deepslate);
        }
        clearFluids(helper);
        helper.succeed();
    }

    /** The question names the block that would be there: a listener that saw air would have nothing to refuse. */
    @GameTest(template = "empty")
    public static void theQuestionNamesTheBlockThatWouldBePlaced(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get());
        List<BlockState> asked = new ArrayList<>();
        try (Guard guard = new Guard().refuse(BlockEvent.EntityPlaceEvent.class, event -> {
            asked.add(event.getPlacedBlock());
            asked.add(event.getState());
            asked.add(event.getBlockSnapshot().getState());
            return event.getEntity() == player;
        })) {
            helper.assertFalse(AreaPermission.mayPlace(helper.getLevel(), helper.absolutePos(CENTER), Blocks.LIGHT.defaultBlockState(), player),
                    "the listener refuses this player");
        }
        BlockState light = Blocks.LIGHT.defaultBlockState();
        helper.assertTrue(asked.equals(List.of(light, light, Blocks.AIR.defaultBlockState())), "asked about " + asked);
        helper.succeed();
    }

    /** In a sealed box, so it is dark whatever the world around the structure is. */
    @GameTest(template = "empty")
    public static void glowingDropsNoLightWhereItMayNot(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get());
        ItemStack tool = player.getMainHandItem();
        tool.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("glowing"), 1)));
        BlockPos.betweenClosed(CENTER.offset(-2, -1, -2), CENTER.offset(2, 3, 2)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.STONE));
        helper.setBlock(CENTER, Blocks.AIR);
        helper.setBlock(CENTER.above(), Blocks.AIR);
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER)));
        int[] asked = {0};
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            try (Guard guard = new Guard().refuse(BlockEvent.EntityPlaceEvent.class, event -> {
                asked[0]++;
                return event.getEntity() == player;
            })) {
                for (int i = 0; i < 20; i++) {
                    ForgeweaveModifiers.inventoryTick(tool, helper.getLevel(), player, true);
                }
            }
            helper.assertTrue(helper.getBlockState(CENTER).isAir() && tool.getDamageValue() == 0, "a refused light must cost nothing");
            helper.assertTrue(asked[0] == 1, "a refusal must not be asked for again every tick, asked " + asked[0] + " times");
        }).thenIdle(45).thenExecute(() -> {
            ForgeweaveModifiers.inventoryTick(tool, helper.getLevel(), player, true);
            helper.assertTrue(helper.getBlockState(CENTER).is(Blocks.LIGHT) && tool.getDamageValue() == 1, "and it must try again later");
        }).thenSucceed();
    }

    @GameTest(template = "empty")
    public static void fertilizingAsksTheBoneMealQuestion(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get());
        FertilizeOnUse always = new FertilizeOnUse(1, 1.0F);
        helper.setBlock(CENTER.below(), Blocks.FARMLAND);
        helper.setBlock(CENTER, Blocks.WHEAT);
        var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper.absolutePos(CENTER)));
        try (Guard guard = new Guard().refuse(BonemealEvent.class, event -> event.getPlayer() == player)) {
            always.useOnBlock(player.getMainHandItem(), context);
        }
        helper.assertTrue(age(helper, CENTER) == 0 && player.getMainHandItem().getDamageValue() == 0, "refused: no growth, no cost");
        try (Guard guard = new Guard().refuse(BonemealEvent.class, event -> {
            if (event.getPlayer() == player) {
                event.getStack().shrink(1); // what a mod with a growth of its own does to the bone meal
                event.setSuccessful(true);
            }
            return false;
        })) {
            always.useOnBlock(player.getMainHandItem(), context);
        }
        helper.assertTrue(player.getMainHandItem().getCount() == 1 && player.getMainHandItem().getDamageValue() == 0,
                "a listener that uses up the bone meal must not use up the tool, left with " + player.getMainHandItem());
        always.useOnBlock(player.getMainHandItem(), context);
        helper.assertTrue(age(helper, CENTER) > 0 && player.getMainHandItem().getDamageValue() == 1, "allowed: it grows for 1 durability");
        helper.succeed();
    }

    /** A chest next to a station, and another station of the same workshop, are blocks the player did not click. */
    @GameTest(template = "empty")
    public static void stationsReachOnlyTheNeighboursThePlayerMayOpen(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        helper.setBlock(CENTER, ForgeweaveBlocks.CRAFTING_STATION.get());
        helper.setBlock(CENTER.east(), Blocks.CHEST);
        helper.setBlock(CENTER.west(), ForgeweaveBlocks.PART_CHEST.get());
        CraftingStationBlockEntity station = helper.getBlockEntity(CENTER, CraftingStationBlockEntity.class);
        StationGroup tabs = StationGroup.tabsFor(helper.getLevel(), helper.absolutePos(CENTER));
        int chest = tabs.members().indexOf(helper.absolutePos(CENTER.west()));
        helper.assertTrue(chest >= 0, "the part chest must be a tab of " + tabs.members());

        int[] slots = new int[2];
        Runnable look = () -> slots[0] = station.findSideInventory() == null ? 0 : station.findSideInventory().getSlots();
        SideInventory.openedBy(player, look);
        helper.assertTrue(slots[0] == 27 && tabs.open(player, chest), "both must open for a player who may open them");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.DIRT));
        List<ItemStack> clickedWith = new ArrayList<>();
        try (Guard guard = new Guard().refuse(PlayerInteractEvent.RightClickBlock.class, event -> {
            if (event.getEntity() == player) {
                clickedWith.add(event.getItemStack());
            }
            return false;
        })) {
            SideInventory.openedBy(player, look);
        }
        helper.assertTrue(clickedWith.size() == 1 && clickedWith.get(0).isEmpty() && player.getMainHandItem().is(Blocks.DIRT.asItem()),
                "the question must not use what the player holds, clicked with " + clickedWith);
        try (Guard guard = Guard.against(player, helper.absolutePos(CENTER)::equals).and(player, pos -> !pos.equals(helper.absolutePos(CENTER)))) {
            SideInventory.openedBy(player, look);
            helper.assertTrue(slots[0] == 0, "the station must not show a chest the player may not open");
            helper.assertFalse(tabs.open(player, chest), "nor open such a tab");
        }
        helper.succeed();
    }

    /** Each block of an area is asked for once, the clicked one too, and never again when the click is over. */
    @GameTest(template = "empty")
    public static void everyBlockIsAskedForOnce(GameTestHelper helper) {
        for (ToolItem tool : List.of(ForgeweaveItems.TOOL_EXCAVATOR.get(), ForgeweaveItems.TOOL_LUMBERAXE.get(), ForgeweaveItems.TOOL_SCYTHE.get())) {
            ServerPlayer player = holding(helper, tool);
            layOut(helper, tool);
            lookDownAt(helper, player);
            List<BlockPos> asked = new ArrayList<>();
            try (Guard guard = new Guard().refuse(BlockEvent.EntityPlaceEvent.class, event -> {
                if (event.getEntity() == player) {
                    asked.addAll(event instanceof BlockEvent.EntityMultiPlaceEvent many
                            ? many.getReplacedBlockSnapshots().stream().map(BlockSnapshot::getPos).toList() : List.of(event.getPos()));
                }
                return false;
            })) {
                click(player, helper.absolutePos(CENTER));
            }
            helper.assertTrue(asked.size() == 9 && new HashSet<>(asked).size() == 9, tool + " must ask for 9 blocks once each, asked for " + asked);
            helper.assertTrue(player.getMainHandItem().getDamageValue() == 9, tool + " must pay for 9 blocks, paid " + player.getMainHandItem().getDamageValue());
        }
        helper.succeed();
    }

    /** The clicked block refused: the area does not go without it. */
    @GameTest(template = "empty")
    public static void aRefusedClickChangesNoArea(GameTestHelper helper) {
        for (ToolItem tool : List.of(ForgeweaveItems.TOOL_EXCAVATOR.get(), ForgeweaveItems.TOOL_LUMBERAXE.get())) {
            ServerPlayer player = holding(helper, tool);
            layOut(helper, tool);
            lookDownAt(helper, player);
            BlockState before = helper.getBlockState(CENTER);
            BlockPos clicked = helper.absolutePos(CENTER);
            try (Guard guard = new Guard().refuse(BlockEvent.EntityPlaceEvent.class, event -> event.getEntity() == player && event.getPos().equals(clicked))) {
                click(player, clicked);
            }
            helper.assertTrue(around(CENTER).stream().allMatch(pos -> helper.getBlockState(pos) == before) && player.getMainHandItem().getDamageValue() == 0,
                    tool + " must change nothing and cost nothing");
        }
        helper.succeed();
    }

    /** Another mod's area feature hears of each block and uses the same tool on it. Our area must not start over there. */
    @GameTest(template = "empty")
    public static void aListenerThatUsesTheToolStartsNoSecondArea(GameTestHelper helper) {
        for (ToolItem tool : List.of(ForgeweaveItems.TOOL_EXCAVATOR.get(), ForgeweaveItems.TOOL_LUMBERAXE.get())) {
            ServerPlayer player = holding(helper, tool);
            layOut(helper, tool);
            lookDownAt(helper, player);
            BlockState before = helper.getBlockState(CENTER);
            int[] heard = {0};
            try (Guard guard = new Guard().refuse(PlayerInteractEvent.RightClickBlock.class, event -> {
                if (event.getEntity() == player && heard[0]++ < 200) {
                    player.getMainHandItem().useOn(new UseOnContext(player, event.getHand(), event.getHitVec()));
                }
                return false;
            })) {
                click(player, helper.absolutePos(CENTER));
            }
            helper.assertTrue(heard[0] == 9, tool + ": the click and its 8 other blocks are 9 questions, heard " + heard[0]);
            helper.assertTrue(around(CENTER).stream().noneMatch(pos -> helper.getBlockState(pos) == before), tool + " must still change all 9");
            helper.assertTrue(player.getMainHandItem().getDamageValue() == 9, "and pay once for each, paid " + player.getMainHandItem().getDamageValue());
        }
        for (ToolItem tool : List.of(ForgeweaveItems.TOOL_EXCAVATOR.get(), ForgeweaveItems.TOOL_LUMBERAXE.get(),
                ForgeweaveItems.TOOL_SCYTHE.get(), ForgeweaveItems.TOOL_KAMA.get())) {
            assertNoRepeat(helper, tool);
        }
        ServerPlayer shearer = holding(helper, ForgeweaveItems.TOOL_SCYTHE.get());
        Sheep clicked = helper.spawnWithNoFreeWill(EntityType.SHEEP, CENTER.above(2));
        Sheep near = helper.spawnWithNoFreeWill(EntityType.SHEEP, CENTER.above(2).west());
        int[] heard = {0};
        try (Guard guard = new Guard().refuse(PlayerInteractEvent.EntityInteract.class, event -> {
            if (event.getEntity() == shearer && heard[0]++ < 200) {
                shearer.getMainHandItem().interactLivingEntity(shearer, (LivingEntity) event.getTarget(), event.getHand());
            }
            return false;
        })) {
            shearer.getMainHandItem().interactLivingEntity(shearer, clicked, InteractionHand.MAIN_HAND);
        }
        helper.assertTrue(heard[0] == 1 && clicked.isSheared() && near.isSheared() && shearer.getMainHandItem().getDamageValue() == 2,
                "2 sheep, 1 question and 2 durability, got " + heard[0] + " and " + shearer.getMainHandItem().getDamageValue());
        helper.succeed();
    }

    /** The same for a listener of the other two questions, which the clicked block is asked first. */
    private static void assertNoRepeat(GameTestHelper helper, ToolItem tool) {
        ServerPlayer player = holding(helper, tool);
        layOut(helper, tool);
        lookDownAt(helper, player);
        BlockState before = helper.getBlockState(CENTER);
        int[] heard = {0};
        Consumer<BlockPos> useAgain = pos -> {
            if (heard[0]++ < 200) {
                player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(pos)));
            }
        };
        try (Guard guard = new Guard().refuse(BlockEvent.EntityPlaceEvent.class, event -> {
            if (event.getEntity() == player) {
                useAgain.accept(event.getPos());
            }
            return false;
        }).refuse(BreakBlockEvent.class, event -> {
            if (event.getPlayer() == player) {
                useAgain.accept(event.getPos());
            }
            return false;
        })) {
            click(player, helper.absolutePos(CENTER));
        }
        boolean crops = tool == ForgeweaveItems.TOOL_SCYTHE.get() || tool == ForgeweaveItems.TOOL_KAMA.get();
        int blocks = tool == ForgeweaveItems.TOOL_KAMA.get() ? 1 : 9;
        helper.assertTrue(heard[0] == blocks * (crops ? 2 : 1), tool + ": " + blocks + " blocks, heard " + heard[0] + " questions");
        long changed = around(CENTER).stream().filter(pos -> helper.getBlockState(pos) != before).count();
        helper.assertTrue(changed == blocks && player.getMainHandItem().getDamageValue() == blocks,
                tool + " must change and pay for " + blocks + ", changed " + changed + " for " + player.getMainHandItem().getDamageValue());
    }

    /** A listener may take the crop itself while it is asked. What is there then is not the crop to harvest. */
    @GameTest(template = "empty")
    public static void aCropThatIsGoneAfterTheQuestionIsNotHarvested(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_SCYTHE.get());
        field(helper);
        try (Guard guard = new Guard().refuse(BreakBlockEvent.class, event -> {
            if (event.getPlayer() == player) {
                helper.getLevel().setBlockAndUpdate(event.getPos(), Blocks.TORCH.defaultBlockState());
            }
            return false;
        })) {
            click(player, helper.absolutePos(CENTER));
        }
        helper.assertTrue(around(CENTER).stream().allMatch(pos -> helper.getBlockState(pos).is(Blocks.TORCH)), "the listener's blocks must stay");
        helper.assertTrue(drops(helper).isEmpty() && player.getMainHandItem().getDamageValue() == 0, "nothing was harvested: " + drops(helper));
        helper.succeed();
    }

    /** Sugar cane that replants to the state it already had: nothing breaks, so nobody is asked, charged or paid. */
    @GameTest(template = "empty")
    public static void caneThatDoesNotChangeIsNoHarvest(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_KAMA.get());
        helper.setBlock(CENTER.below(), Blocks.SUGAR_CANE);
        helper.setBlock(CENTER, Blocks.SUGAR_CANE);
        ItemStack kama = player.getMainHandItem();
        ItemStack before = kama.copy();
        int[] asked = {0};
        try (Guard guard = new Guard().refuse(BreakBlockEvent.class, event -> asked[0]++ < 0)
                .refuse(BlockEvent.EntityPlaceEvent.class, event -> asked[0]++ < 0)) {
            for (int i = 0; i < 5; i++) {
                click(player, helper.absolutePos(CENTER));
            }
        }
        helper.assertTrue(asked[0] == 0, "nothing changes, so there is nothing to ask, asked " + asked[0] + " times");
        helper.assertTrue(ItemStack.matches(kama, before), "neither durability nor experience may move, " + kama.getComponentsPatch() + " from " + before.getComponentsPatch());
        helper.succeed();
    }

    /** The bolt asks for what it burns, not for what the death of its victim leaves behind. */
    @GameTest(template = "empty")
    public static void aBoltDoesNotAskForWhatADeathPlaces(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_HATCHET.get());
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 12))));
        Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, CENTER);
        cow.setHealth(1.0F);
        BlockPos grave = helper.absolutePos(CENTER.above(3));
        try (Guard guard = new Guard().refuse(BlockEvent.EntityPlaceEvent.class, event -> event.getEntity() == player)
                .refuse(LivingDeathEvent.class, event -> {
                    if (event.getEntity() == cow) {
                        helper.getLevel().setBlockAndUpdate(grave, Blocks.CHEST.defaultBlockState());
                    }
                    return false;
                })) {
            new LightningOnHit().onHit(hit(helper, player, cow), 5.0F);
            LightningBolt bolt = helper.getLevel().getEntitiesOfClass(LightningBolt.class, cow.getBoundingBox().inflate(1.0)).getFirst();
            for (int tick = 0; tick < 200 && bolt.isAlive(); tick++) {
                bolt.tick();
            }
        }
        helper.assertTrue(cow.isDeadOrDying(), "the bolt must kill the cow");
        helper.assertBlockPresent(Blocks.CHEST, CENTER.above(3));
        helper.succeed();
    }

    /** A block that changes twice in one step goes back to what it was first, whichever way the answers come. */
    @GameTest(template = "empty")
    public static void refusedChangesAreUndoneFromTheLast(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get());
        BlockPos pos = helper.absolutePos(CENTER);
        helper.setBlock(CENTER, Blocks.EXPOSED_COPPER);
        try (Guard guard = Guard.against(player, pos::equals)) {
            AreaPermission.askForEachBlock(helper.getLevel(), player, () -> {
                helper.getLevel().setBlockAndUpdate(pos, Blocks.COPPER_BLOCK.defaultBlockState());
                helper.getLevel().setBlockAndUpdate(pos, Blocks.GOLD_BLOCK.defaultBlockState());
            });
        }
        helper.assertBlockPresent(Blocks.EXPOSED_COPPER, CENTER);
        helper.succeed();
    }

    /** What the area of {@code tool} works on, in a 3x3 around {@link #CENTER}. */
    private static void layOut(GameTestHelper helper, ToolItem tool) {
        if (tool == ForgeweaveItems.TOOL_SCYTHE.get() || tool == ForgeweaveItems.TOOL_KAMA.get()) {
            field(helper);
            return;
        }
        around(CENTER).forEach(pos -> {
            helper.setBlock(pos, tool == ForgeweaveItems.TOOL_EXCAVATOR.get() ? Blocks.GRASS_BLOCK : Blocks.OAK_LOG);
            helper.setBlock(pos.above(), Blocks.AIR);
        });
    }

    // ------------------------------------------------------------------ entities

    @GameTest(template = "empty")
    public static void scytheShearsOnlyTheSheepItMay(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_SCYTHE.get());
        Sheep clicked = helper.spawnWithNoFreeWill(EntityType.SHEEP, CENTER);
        Sheep near = helper.spawnWithNoFreeWill(EntityType.SHEEP, CENTER.west());
        Sheep refused = helper.spawnWithNoFreeWill(EntityType.SHEEP, CENTER.east());
        try (Guard guard = Guard.against(player, east(helper))) {
            player.getMainHandItem().interactLivingEntity(player, clicked, InteractionHand.MAIN_HAND);
        }
        helper.assertTrue(clicked.isSheared() && near.isSheared() && !refused.isSheared(), "sheared: clicked " + clicked.isSheared()
                + ", near " + near.isSheared() + ", refused " + refused.isSheared());
        helper.assertTrue(player.getMainHandItem().getDamageValue() == 2, "2 sheep cost 2 durability, got " + player.getMainHandItem().getDamageValue());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void broadswordSweepShovesNobodyItMayNotHurt(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_BROADSWORD.get());
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER.south())));
        player.setOnGround(true);
        Cow target = helper.spawnWithNoFreeWill(EntityType.COW, CENTER);
        Cow near = helper.spawnWithNoFreeWill(EntityType.COW, CENTER.west());
        Cow refused = helper.spawnWithNoFreeWill(EntityType.COW, CENTER.east());
        // Some mods answer before any event, by making the target immune to whoever may not hurt it.
        Cow immune = new Cow(EntityType.COW, helper.getLevel()) {
            @Override
            public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
                return source.getEntity() == player || super.isInvulnerableTo(level, source);
            }
        };
        immune.setNoAi(true);
        immune.snapTo(near.position().add(0.0, 0.0, 0.5));
        helper.getLevel().addFreshEntity(immune);
        List.of(target, near, refused, immune).forEach(cow -> cow.setDeltaMovement(Vec3.ZERO));
        try (Guard guard = Guard.against(player, east(helper))) {
            new BroadswordSweep().onHit(hit(helper, player, target), 5.0F);
        }
        helper.assertTrue(near.getHealth() < near.getMaxHealth() && near.getDeltaMovement().length() > 0.1, "the sweep must reach the allowed cow");
        assertUntouched(helper, refused);
        assertUntouched(helper, immune);
        helper.succeed();
    }

    /** The frying pan's launch: the blow, the shove and the spark all belong to a target it may hit. */
    @GameTest(template = "empty")
    public static void fryingPanLaunchesNobodyItMayNotHit(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_FRYING_PAN.get());
        ItemStack pan = player.getMainHandItem();
        Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, CENTER);
        cow.setDeltaMovement(Vec3.ZERO);
        player.snapTo(cow.getX(), cow.getY() - 0.8, cow.getZ() - 2.0, 0.0F, 0.0F);
        for (Class<? extends Event> question : List.of(AttackEntityEvent.class, LivingIncomingDamageEvent.class)) {
            try (Guard guard = Guard.only(question, player, pos -> true)) {
                ((ToolItem) pan.getItem()).releaseUsing(pan, helper.getLevel(), player, pan.getUseDuration(player) - 40);
            }
            assertUntouched(helper, cow);
        }
        ((ToolItem) pan.getItem()).releaseUsing(pan, helper.getLevel(), player, pan.getUseDuration(player) - 40);
        helper.assertTrue(cow.getDeltaMovement().length() > 0.5, "an allowed target must fly, got " + cow.getDeltaMovement());
        helper.succeed();
    }

    /**
     * Damage around the wearer names them, which is what PvP rules and protected places go by. The refused
     * zombie keeps its health and its place, and so does a player on a server without PvP their place. Nobody
     * aims a burst, so it spares everybody who is not against the wearer.
     */
    @GameTest(template = "empty")
    public static void burstsAreTheWearersDoing(GameTestHelper helper) {
        ServerPlayer wearer = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get());
        wearer.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER)));
        Zombie near = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CENTER.west(2));
        Zombie refused = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CENTER.east(2));
        Wolf pet = helper.spawnWithNoFreeWill(EntityType.WOLF, CENTER.south(2));
        pet.tame(wearer);
        List<Mob> calm = calmCrowd(helper);
        List<Mob> angry = angryCrowd(helper, wearer);
        pet.setDeltaMovement(Vec3.ZERO);
        Player bystander = helper.makeMockPlayer(GameType.SURVIVAL);
        bystander.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER.north(2))));
        helper.getLevel().addFreshEntity(bystander);
        List.of(near, refused, bystander).forEach(one -> one.setDeltaMovement(Vec3.ZERO));
        boolean pvp = helper.getLevel().getGameRules().get(GameRules.PVP);
        helper.getLevel().getGameRules().set(GameRules.PVP, false, helper.getLevel().getServer());
        try (Guard guard = Guard.against(wearer, east(helper))) {
            var source = helper.getLevel().damageSources().playerAttack(bystander);
            new StoredRetaliation(1.0F, 5, 4.0, 0.5F).onDefend(new CombatDefense(helper.getLevel(), wearer.getMainHandItem(),
                    wearer, bystander, source, false, false), new DefendedBlow(10.0F));
        } finally {
            helper.getLevel().getGameRules().set(GameRules.PVP, pvp, helper.getLevel().getServer());
        }
        helper.assertTrue(near.getHealth() == near.getMaxHealth() - 5.0F && near.getDeltaMovement().length() > 0.1,
                "the burst must reach the allowed zombie, health " + near.getHealth());
        helper.assertTrue(near.getKillCredit() == wearer, "and name the wearer");
        assertUntouched(helper, refused);
        assertUntouched(helper, pet);
        calm.forEach(one -> assertCalm(helper, one, wearer));
        angry.forEach(one -> helper.assertTrue(one.getHealth() < one.getMaxHealth(), one + " fights the wearer and must be hit"));
        helper.assertTrue(bystander.getDeltaMovement().equals(Vec3.ZERO), "without PvP it must not shove a player");
        bystander.discard();
        helper.succeed();
    }

    /** Unstable Core reaches the same enemies as Backlash, and spares the same crowd. */
    @GameTest(template = "empty")
    public static void unstableCoreSparesWhoeverIsCalm(GameTestHelper helper) {
        ServerPlayer holder = holding(helper, ForgeweaveItems.TOOL_BROADSWORD.get());
        holder.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER)));
        ItemStack tool = holder.getMainHandItem();
        holder.startUsingItem(InteractionHand.MAIN_HAND);
        helper.assertTrue(holder.getUseItem() == tool, "the tool must be in use, got " + holder.getUseItem());
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CENTER.west());
        Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, CENTER.south());
        List<Mob> calm = calmCrowd(helper);
        List<Mob> angry = angryCrowd(helper, holder);
        List.of(calm, angry).forEach(crowd -> crowd.forEach(one -> one.snapTo(holder.position().add(1.0, 0.0, 0.5))));
        cow.setDeltaMovement(Vec3.ZERO);
        for (int i = 0; i < 20000 && zombie.getHealth() == zombie.getMaxHealth(); i++) {
            ForgeweaveTraits.UNSTABLE_CORE.inventoryTick(tool, helper.getLevel(), holder);
        }
        helper.assertTrue(zombie.getHealth() == zombie.getMaxHealth() - 1.0F, "a burst must hurt the zombie by 1, health " + zombie.getHealth());
        angry.forEach(one -> helper.assertTrue(one.getHealth() < one.getMaxHealth(), one + " fights the holder and must be hit"));
        assertUntouched(helper, cow);
        calm.forEach(one -> assertCalm(helper, one, holder));
        helper.succeed();
    }

    /** Lightning strikes a calm piglin beside its target as any lightning does, and the piglin blames nobody. */
    @GameTest(template = "empty")
    public static void calledLightningProvokesNoPiglin(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_HATCHET.get());
        Cow target = helper.spawnWithNoFreeWill(EntityType.COW, CENTER);
        Piglin piglin = helper.spawnWithNoFreeWill(EntityType.PIGLIN, CENTER.west(2));
        new LightningOnHit().onHit(hit(helper, player, target), 5.0F);
        LightningBolt bolt = helper.getLevel().getEntitiesOfClass(LightningBolt.class, target.getBoundingBox().inflate(1.0)).getFirst();
        for (int tick = 0; tick < 200 && bolt.isAlive(); tick++) {
            bolt.tick();
        }
        helper.assertTrue(piglin.getHealth() < piglin.getMaxHealth(), "the bolt must strike the piglin");
        helper.assertFalse(piglin.getBrain().hasMemoryValue(MemoryModuleType.ANGRY_AT), "and it must stay calm");
        piglin.invulnerableTime = 0;
        piglin.hurt(helper.getLevel().damageSources().playerAttack(player), 1.0F);
        helper.assertTrue(piglin.getBrain().hasMemoryValue(MemoryModuleType.ANGRY_AT), "a blow of the player's own must still provoke it");
        helper.succeed();
    }

    /** Fire and a shove deal no damage, so nothing asks for them but the burst itself. */
    @GameTest(template = "empty")
    public static void flashpointBurnsNobodyItMayNotAttack(GameTestHelper helper) {
        ServerPlayer wearer = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get());
        wearer.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER)));
        wearer.setHealth(4.0F);
        Zombie near = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CENTER.west(2));
        Zombie refused = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CENTER.east(2));
        LowHealthBurst burst = new LowHealthBurst(0.5F, 4.0, 5, 1.0, 600, 0);
        DamageSource source = helper.getLevel().damageSources().mobAttack(refused);
        try (Guard guard = Guard.only(AttackEntityEvent.class, wearer, pos -> true)) {
            burst.afterHurt(ItemStack.EMPTY, helper.getLevel(), wearer, source);
        }
        assertUntouched(helper, near);
        try (Guard guard = Guard.only(LivingIncomingDamageEvent.class, wearer, east(helper))) {
            burst.afterHurt(ItemStack.EMPTY, helper.getLevel(), wearer, source); // a burst refused for everybody stays ready
        }
        helper.assertTrue(near.isOnFire() && near.getDeltaMovement().length() > 0.1, "the burst must reach the allowed zombie");
        assertUntouched(helper, refused);
        helper.succeed();
    }

    /** The bolt strikes everything within 3 blocks and sets fires around it, all of it asked for one by one. */
    @GameTest(template = "empty")
    public static void calledLightningBurnsAndStrikesOnlyWhereItMay(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_HATCHET.get());
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 12))));
        AABB floor = new AABB(CENTER).inflate(4.0, 0.0, 4.0);
        BlockPos.betweenClosedStream(floor.contract(0.5, 0.0, 0.5)).forEach(pos -> helper.setBlock(pos.below().immutable(), Blocks.STONE));
        Cow target = helper.spawnWithNoFreeWill(EntityType.COW, CENTER);
        Cow near = helper.spawnWithNoFreeWill(EntityType.COW, CENTER.west(2));
        Cow refused = helper.spawnWithNoFreeWill(EntityType.COW, CENTER.east(2));
        int fires = 0;
        var rules = helper.getLevel().getGameRules(); // the test server starts with fire off
        int spread = rules.get(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER);
        rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, -1, helper.getLevel().getServer());
        try (Guard guard = Guard.against(player, east(helper))) {
            for (int i = 0; i < 30; i++) {
                new LightningOnHit().onHit(hit(helper, player, target), 5.0F);
                List<LightningBolt> bolts = helper.getLevel().getEntitiesOfClass(LightningBolt.class, target.getBoundingBox().inflate(1.0));
                helper.assertTrue(bolts.size() == 1, "expected 1 bolt, got " + bolts.size());
                for (int tick = 0; tick < 200 && bolts.get(0).isAlive(); tick++) {
                    bolts.get(0).tick();
                }
                assertUntouched(helper, refused);
                helper.assertTrue(near.isOnFire() && near.getHealth() < near.getMaxHealth(), "the bolt must strike the allowed cow");
                for (BlockPos pos : BlockPos.betweenClosed(CENTER.offset(-2, -1, -2), CENTER.offset(2, 2, 2))) {
                    if (helper.getBlockState(pos).is(Blocks.FIRE)) {
                        helper.assertTrue(pos.getX() <= CENTER.getX(), "a fire where it is refused, at " + pos.toShortString());
                        fires++;
                        helper.setBlock(pos.immutable(), Blocks.AIR);
                    }
                }
                List.of(target, near).forEach(cow -> {
                    cow.setHealth(cow.getMaxHealth());
                    cow.clearFire();
                    cow.invulnerableTime = 0;
                });
            }
        } finally {
            rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, spread, helper.getLevel().getServer());
        }
        helper.assertTrue(fires > 0, "30 bolts must set a fire where they may");
        helper.assertFalse(helper.getLevel().captureBlockSnapshots, "the level must be left as it was");
        helper.succeed();
    }

    /** The Channeling modifier's lightning, asked for by its damage alone, as a mod with PvP rules does. */
    @GameTest(template = "empty")
    public static void channelingIsTheAttackersDoing(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get());
        Cow near = helper.spawnWithNoFreeWill(EntityType.COW, CENTER.west(2));
        Cow refused = helper.spawnWithNoFreeWill(EntityType.COW, CENTER.east(2));
        try (Guard guard = Guard.only(LivingIncomingDamageEvent.class, player, east(helper))) {
            Channeling.strike(helper.getLevel(), near, player, false);
            Channeling.strike(helper.getLevel(), refused, player, false);
        }
        helper.assertTrue(near.getHealth() == near.getMaxHealth() - Channeling.DAMAGE && near.getKillCredit() == player,
                "the lightning must hurt the allowed cow and name the player, health " + near.getHealth() + ", by " + near.getKillCredit());
        assertUntouched(helper, refused);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void traitsTeleportNobodyWhereTheyMayNot(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ForgeweaveItems.TOOL_PICKAXE.get());
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER)));
        Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, CENTER.east());
        Vec3 cowAt = cow.position();
        Vec3 playerAt = player.position();
        int[] asked = {0};
        try (Guard guard = new Guard().refuse(EntityTeleportEvent.ItemConsumption.class, event -> {
            boolean ours = event.getEntity() == cow || event.getEntity() == player;
            asked[0] += ours ? 1 : 0;
            return ours;
        })) {
            while (asked[0] == 0) {
                ForgeweaveTraits.RIFTSTEP.afterHit(player.getMainHandItem(), helper.getLevel(), player, cow);
            }
            helper.assertTrue(asked[0] == 1, "1 refusal must end the attempts of that hit, asked " + asked[0] + " times");
            for (int i = 0; i < 300; i++) {
                ForgeweaveTraits.RIFTSTEP.afterHit(player.getMainHandItem(), helper.getLevel(), player, cow);
                ForgeweaveTraits.ENDERCLEARANCE.onDefend(new CombatDefense(helper.getLevel(), player.getMainHandItem(), player, cow,
                        helper.getLevel().damageSources().mobAttack(cow), false, false), new DefendedBlow(1.0F));
            }
        }
        helper.assertTrue(cow.position().equals(cowAt) && player.position().equals(playerAt), "a refused teleport must move nobody");
        helper.succeed();
    }

    // ------------------------------------------------------------------ plumbing

    /** A protected place: cancels, for one player, whatever they do to a block or an entity in it. */
    private static final class Guard implements AutoCloseable {
        private final List<Object> listeners = new ArrayList<>();

        static Guard against(Player player, Predicate<BlockPos> where) {
            return new Guard().and(player, where);
        }

        Guard and(Player player, Predicate<BlockPos> where) {
            return refuse(BreakBlockEvent.class, event -> event.getPlayer() == player && where.test(event.getPos()))
                    .refuse(BlockEvent.EntityPlaceEvent.class, event -> event.getEntity() == player && where.test(event.getPos()))
                    .refuse(PlayerInteractEvent.RightClickBlock.class, event -> event.getEntity() == player && where.test(event.getPos()))
                    .refuse(PlayerInteractEvent.EntityInteract.class, event -> event.getEntity() == player && where.test(event.getTarget().blockPosition()))
                    .refuse(LivingIncomingDamageEvent.class, event -> hurts(event, player, where));
        }

        static Guard only(Class<? extends Event> question, Player player, Predicate<BlockPos> where) {
            return question == AttackEntityEvent.class
                    ? new Guard().refuse(AttackEntityEvent.class, event -> event.getEntity() == player && where.test(event.getTarget().blockPosition()))
                    : new Guard().refuse(LivingIncomingDamageEvent.class, event -> hurts(event, player, where));
        }

        private static boolean hurts(LivingIncomingDamageEvent event, Player player, Predicate<BlockPos> where) {
            return event.getSource().getEntity() == player && event.getEntity() != player && where.test(event.getEntity().blockPosition());
        }

        <T extends Event & ICancellableEvent> Guard refuse(Class<T> question, Predicate<T> refused) {
            Consumer<T> listener = event -> {
                if (refused.test(event)) {
                    event.setCanceled(true);
                }
            };
            NeoForge.EVENT_BUS.addListener(question, listener);
            listeners.add(listener);
            return this;
        }

        @Override
        public void close() {
            listeners.forEach(NeoForge.EVENT_BUS::unregister);
        }
    }

    /** The protected side of every scene here: everything past {@link #CENTER} to the east. */
    private static Predicate<BlockPos> east(GameTestHelper helper) {
        int border = helper.absolutePos(CENTER).getX();
        return pos -> pos.getX() > border;
    }

    private static void assertUntouched(GameTestHelper helper, LivingEntity entity) {
        helper.assertTrue(entity.getHealth() == entity.getMaxHealth() && !entity.isOnFire() && entity.getDeltaMovement().horizontalDistance() < 1.0E-6,
                "a refused target must be left alone: health " + entity.getHealth() + ", on fire " + entity.isOnFire() + ", motion " + entity.getDeltaMovement());
    }

    /** Mobs that only fight back, none of them in a fight, 2 blocks from {@link #CENTER} on its free side. */
    private static List<Mob> calmCrowd(GameTestHelper helper) {
        List<Mob> crowd = List.of(helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, CENTER.offset(-2, 0, 2)),
                helper.spawnWithNoFreeWill(EntityType.VILLAGER, CENTER.offset(-1, 0, 2)),
                helper.spawnWithNoFreeWill(EntityType.WOLF, CENTER.offset(0, 0, 2)),
                helper.spawnWithNoFreeWill(EntityType.ENDERMAN, CENTER.offset(-2, 0, 1)),
                helper.spawnWithNoFreeWill(EntityType.PIGLIN, CENTER.offset(-2, 0, -1)),
                helper.spawnWithNoFreeWill(EntityType.ZOMBIFIED_PIGLIN, CENTER.offset(-2, 0, -2)));
        crowd.forEach(one -> one.setDeltaMovement(Vec3.ZERO));
        return crowd;
    }

    /** Three of the same kinds that are after {@code player}, and a brute, which never is calm. */
    private static List<Mob> angryCrowd(GameTestHelper helper, Player player) {
        Mob wolf = helper.spawnWithNoFreeWill(EntityType.WOLF, CENTER.offset(-1, 0, -2));
        wolf.setTarget(player);
        Mob zombified = helper.spawnWithNoFreeWill(EntityType.ZOMBIFIED_PIGLIN, CENTER.offset(-1, 0, -1));
        zombified.setTarget(player);
        Piglin piglin = helper.spawnWithNoFreeWill(EntityType.PIGLIN, CENTER.offset(-1, 0, 1));
        piglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, player);
        return List.of(wolf, zombified, piglin, helper.spawnWithNoFreeWill(EntityType.PIGLIN_BRUTE, CENTER.offset(-2, 0, 0)));
    }

    private static void assertCalm(GameTestHelper helper, Mob mob, Player player) {
        assertUntouched(helper, mob);
        helper.assertTrue(mob.getLastHurtByMob() == null && mob.getTarget() == null
                && !mob.getBrain().hasMemoryValue(MemoryModuleType.ANGRY_AT), mob + " must not turn on " + player.getScoreboardName());
    }

    private static ServerPlayer holding(GameTestHelper helper, ToolItem tool, String... traits) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryFor(tool);
        ItemStack stack = ToolAssembly.assembleAtForge(helper, player, STATION, entry, Collections.nCopies(entry.slotCount(), "iron"));
        stack.set(ForgeweaveDataComponents.TRAITS.get(), java.util.Arrays.stream(traits).map(AreaPermissionGameTests::id).toList());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(STANDING)));
        return player;
    }

    private static ServerPlayer fakePlayer(GameTestHelper helper, String name, ItemStack held) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name));
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(STANDING)));
        return player;
    }

    /** A right click as the server runs it, the event and the block capture around the item included. */
    private static void click(ServerPlayer player, BlockPos pos) {
        player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit(pos));
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0.0, 0.5, 0.0), Direction.UP, pos, false);
    }

    private static CombatHit hit(GameTestHelper helper, Player attacker, LivingEntity target) {
        ServerLevel level = helper.getLevel();
        return new CombatHit(level, attacker.getMainHandItem(), attacker, target, level.damageSources().playerAttack(attacker));
    }

    /** The area of a hammer lies across the face its holder looks at. */
    private static void lookDownAt(GameTestHelper helper, ServerPlayer player) {
        Vec3 above = Vec3.atBottomCenterOf(helper.absolutePos(CENTER.above()));
        player.snapTo(above.x, above.y, above.z, 0.0F, 90.0F);
    }

    private static List<BlockPos> around(BlockPos center) {
        return BlockPos.betweenClosedStream(center.offset(-1, 0, -1), center.offset(1, 0, 1)).map(BlockPos::immutable).toList();
    }

    private static void field(GameTestHelper helper) {
        for (BlockPos pos : around(CENTER)) {
            helper.setBlock(pos.below(), Blocks.FARMLAND);
            helper.setBlock(pos, ((CropBlock) Blocks.WHEAT).getStateForAge(7));
        }
    }

    private static int age(GameTestHelper helper, BlockPos pos) {
        BlockState state = helper.getBlockState(pos);
        return state.getBlock() instanceof CropBlock crop ? crop.getAge(state) : -1;
    }

    private static List<ItemEntity> drops(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(CENTER)).inflate(4.0), Entity::isAlive);
    }

    private static void clearFluids(GameTestHelper helper) {
        BlockPos.betweenClosed(CENTER.offset(-3, 0, -3), CENTER.offset(3, 2, 3)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }
}
