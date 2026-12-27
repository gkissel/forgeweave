package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;


import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SlimeChannelBlock;
import dev.gkissel.forgeweave.block.SlimeChannelMovement;
import dev.gkissel.forgeweave.block.SlimeColour;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.WornModifiers;
import dev.gkissel.forgeweave.movement.DoubleJump;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * Double Jump (issue #1498). The server side is driven with the packets a real client sends, one move a
 * tick, because what a fall costs is worked out from those.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class DoubleJumpGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    static final BlockPos STAND = new BlockPos(7, 1, 4);
    /** A new player takes no damage for 60 ticks. */
    private static final int SPAWN_PROTECTION = 61;

    static ItemStack chestplate(GameTestHelper helper, Player player, ItemStack... reagents) {
        ItemStack piece = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_STATION.get(),
                ToolAssembly.entryOf(ToolConstants.CHESTPLATE), List.of("iron", "iron"));
        for (ItemStack reagent : reagents) {
            piece = ArmorModifierGameTests.apply(helper, player, piece, reagent);
        }
        return piece;
    }

    private static ItemStack jumping(GameTestHelper helper, Player player) {
        return chestplate(helper, player, new ItemStack(Items.WIND_CHARGE, 8));
    }

    private static double floor(GameTestHelper helper) {
        for (int x = 5; x <= 9; x++) {
            for (int z = 2; z <= 6; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        return helper.absoluteVec(Vec3.atBottomCenterOf(STAND)).y;
    }

    /** A survival player the server knows, {@code height} blocks over a stone floor. */
    static ServerPlayer airborne(GameTestHelper helper, double height) {
        double floor = floor(helper);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(STAND));
        for (int id = 1; id <= 3; id++) { // the client answering the teleports that put it in the world
            player.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(id, player.getX(), player.getY(), player.getZ(), 0.0F, 0.0F));
        }
        player.connection.markClientLoaded();
        for (int i = 0; i < SPAWN_PROTECTION; i++) {
            player.tick();
        }
        player.snapTo(at.x, floor + height, at.z, 0.0F, 0.0F);
        player.setOnGround(false);
        player.resetFallDistance();
        player.connection.resetPosition();
        return player;
    }

    /**
     * One client tick: the move, then the server's own tick. The connection's tick and not the player's
     * alone, since it puts the player back where their client has them and starts the next move from there.
     */
    static void step(ServerPlayer player, double y, boolean onGround) {
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(player.getX(), y, player.getZ(), onGround, false));
        player.connection.handleClientTickEnd(ServerboundClientTickEndPacket.INSTANCE);
        player.connection.tick();
    }

    /** Touches a block put under the feet for it, and is off it again. */
    static void land(GameTestHelper helper, ServerPlayer player) {
        double y = Math.rint(player.getY());
        player.setPos(player.getX(), y, player.getZ());
        player.connection.resetPosition();
        BlockPos under = BlockPos.containing(player.getX(), y - 0.5, player.getZ());
        helper.getLevel().setBlockAndUpdate(under, Blocks.STONE.defaultBlockState());
        player.setOnGround(true);
        player.connection.tick();
        helper.getLevel().setBlockAndUpdate(under, Blocks.AIR.defaultBlockState());
        player.setOnGround(false);
    }

    /**
     * Falls to the floor under vanilla's gravity, asking for the second jump once {@code jumpAfter} blocks are
     * behind. What it cost; {@code each} sees every tick in the air.
     */
    private static float fall(GameTestHelper helper, ServerPlayer player, double jumpAfter, Consumer<ServerPlayer> each) {
        double floor = helper.absoluteVec(Vec3.atBottomCenterOf(STAND)).y;
        double top = player.getY();
        double speed = 0.0;
        boolean jumped = false;
        float health = player.getHealth();
        for (int i = 0; i < 400 && player.getY() > floor; i++) {
            if (!jumped && top - player.getY() >= jumpAfter) {
                jumped = true;
                helper.assertTrue(DoubleJump.accept(player), "the server must accept the jump");
                speed = DoubleJump.SPEED;
            }
            double y = Math.max(floor, player.getY() + speed);
            step(player, y, y <= floor);
            each.accept(player);
            speed = (speed - 0.08) * 0.98;
        }
        return health - player.getHealth();
    }

    private static void near(GameTestHelper helper, double actual, double expected, double slack, String what) {
        helper.assertTrue(Math.abs(actual - expected) <= slack, what + ": expected " + expected + ", got " + actual);
    }

    /** A wall channel around {@code feet} and the block above: slime to swim in that is no fluid. */
    static void slime(GameTestHelper helper, BlockPos feet, boolean there) {
        BlockState channel = ForgeweaveBlocks.slimeChannels().get(SlimeColour.GREEN).get().defaultBlockState()
                .setValue(SlimeChannelBlock.SIDE, Direction.WEST);
        for (BlockPos pos : List.of(feet, feet.above())) {
            helper.getLevel().setBlockAndUpdate(pos, there ? channel : Blocks.AIR.defaultBlockState());
        }
    }

    // ---------------------------------------------------------------- the jump

    /** 1.25 blocks on top of whatever the first jump gave, Springy's higher one included. */
    @GameTest(template = "empty", skyAccess = true)
    public static void theSecondJumpAddsOneAndAQuarterBlocks(GameTestHelper helper) {
        double floor = floor(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(STAND));
        for (int springy = 0; springy <= 1; springy++) {
            if (springy > 0) {
                ItemStack leggings = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_STATION.get(),
                        ToolAssembly.entryOf(ToolConstants.LEGGINGS), List.of("iron", "iron"));
                player.setItemSlot(EquipmentSlot.LEGS,
                        ArmorModifierGameTests.apply(helper, player, leggings, new ItemStack(Items.RABBIT_FOOT, springy)));
                player.tick();
            }
            player.snapTo(at.x, floor, at.z, 0.0F, 0.0F);
            player.setDeltaMovement(Vec3.ZERO);
            player.move(MoverType.SELF, new Vec3(0.0, -0.1, 0.0));
            player.jumpFromGround();
            double first = floor;
            while (player.getDeltaMovement().y > 0.0) {
                player.tick();
                first = Math.max(first, player.getY());
            }
            DoubleJump.leap(player);
            double second = first;
            for (int i = 0; i < 20; i++) {
                player.tick();
                second = Math.max(second, player.getY());
            }
            near(helper, first - floor, 1.25 + springy, 0.02, "the first jump with Springy " + springy);
            near(helper, second - floor, 2.5 + springy, 0.1, "both jumps with Springy " + springy);
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- who may

    /** The server's own look at the player decides, whatever the client believes it is wearing or doing. */
    @GameTest(template = "empty", skyAccess = true)
    public static void theServerRefusesAJumpThePlayerHasNoRightTo(GameTestHelper helper) {
        ServerPlayer player = airborne(helper, 6.0);
        ItemStack jumping = jumping(helper, player);
        helper.assertFalse(DoubleJump.accept(player), "nothing worn");
        player.setItemSlot(EquipmentSlot.CHEST, chestplate(helper, player));
        helper.assertFalse(DoubleJump.accept(player), "a plain chestplate");
        player.setItemSlot(EquipmentSlot.CHEST, chestplate(helper, player, new ItemStack(Items.WIND_CHARGE, 7)));
        helper.assertFalse(DoubleJump.accept(player), "7 of the 8 wind charges");
        ItemStack broken = jumping.copy();
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);
        player.setItemSlot(EquipmentSlot.CHEST, broken);
        helper.assertFalse(DoubleJump.accept(player), "a Broken chestplate");

        player.setItemSlot(EquipmentSlot.CHEST, jumping);
        BlockPos under = player.blockPosition().below();
        helper.getLevel().setBlockAndUpdate(under, Blocks.STONE.defaultBlockState());
        player.setOnGround(true);
        helper.assertFalse(DoubleJump.accept(player), "standing on the ground");
        helper.getLevel().setBlockAndUpdate(under, Blocks.AIR.defaultBlockState());
        player.setOnGround(false);
        player.getAbilities().mayfly = true;
        helper.assertFalse(DoubleJump.accept(player), "a player who can fly");
        player.getAbilities().mayfly = false;
        player.startFallFlying();
        helper.assertFalse(DoubleJump.accept(player), "gliding on wings");
        player.stopFallFlying();

        BlockPos feet = player.blockPosition();
        helper.getLevel().setBlockAndUpdate(feet, Blocks.WATER.defaultBlockState());
        player.connection.tick(); // looks at the block again
        helper.assertFalse(DoubleJump.accept(player), "swimming");
        helper.getLevel().setBlockAndUpdate(feet.south(), Blocks.STONE.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(feet, Blocks.LADDER.defaultBlockState());
        player.connection.tick();
        helper.assertFalse(DoubleJump.accept(player), "on a ladder");
        helper.getLevel().setBlockAndUpdate(feet, Blocks.AIR.defaultBlockState());
        player.connection.tick();
        var boat = helper.spawn(EntityTypes.OAK_BOAT, STAND.above(5));
        player.startRiding(boat, true, true);
        helper.assertFalse(DoubleJump.accept(player), "riding");
        player.stopRiding();
        boat.discard();
        player.setOnGround(false);

        double y = player.getY();
        helper.assertTrue(DoubleJump.accept(player), "in the air with the chestplate on");
        near(helper, player.getY(), y, 1.0E-6, "the server's position, which the jump itself leaves alone");
        helper.succeed();
    }

    /** One a flight. Ground, water and a ladder bring it back; time and falling do not. */
    @GameTest(template = "empty", skyAccess = true)
    public static void thereIsOneJumpEachTimeOffTheGround(GameTestHelper helper) {
        ServerPlayer player = airborne(helper, 8.0);
        player.setItemSlot(EquipmentSlot.CHEST, jumping(helper, player));
        helper.assertTrue(DoubleJump.accept(player), "the first");
        helper.assertFalse(DoubleJump.accept(player), "the second at once");
        for (int i = 0; i < 20; i++) {
            step(player, player.getY() - 0.1, false);
        }
        helper.assertFalse(DoubleJump.accept(player), "the second a second later");

        player.setOnGround(true);
        player.connection.tick();
        player.setOnGround(false);
        helper.assertFalse(DoubleJump.accept(player), "after a landing with nothing under the feet");
        land(helper, player);
        helper.assertTrue(DoubleJump.accept(player), "after touching the ground");

        BlockPos feet = player.blockPosition();
        helper.getLevel().setBlockAndUpdate(feet, Blocks.WATER.defaultBlockState());
        player.connection.tick();
        player.connection.tick();
        helper.getLevel().setBlockAndUpdate(feet, Blocks.AIR.defaultBlockState());
        player.connection.tick();
        helper.assertTrue(DoubleJump.accept(player), "after touching water");
        helper.succeed();
    }

    /** A channel has no fluid in it, but whoever is in one swims: the key stays theirs, and the jump comes back. */
    @GameTest(template = "empty", skyAccess = true)
    public static void aSlimeChannelIsSwimming(GameTestHelper helper) {
        ServerPlayer player = airborne(helper, 6.0);
        player.setItemSlot(EquipmentSlot.CHEST, jumping(helper, player));
        BlockPos feet = player.blockPosition();
        helper.assertTrue(DoubleJump.accept(player), "in the air");
        slime(helper, feet, true);
        helper.assertTrue(SlimeChannelMovement.isInChannel(player), "the player must be in the slime");
        player.connection.tick();
        helper.assertFalse(DoubleJump.accept(player), "swimming in a slime channel");
        slime(helper, feet, false);
        helper.assertTrue(DoubleJump.accept(player), "out of it the jump is back, as after water");
        helper.succeed();
    }

    /** A client that claims to land between every two jumps still cannot make the server take them without end. */
    @GameTest(template = "empty", skyAccess = true)
    public static void aFloodOfJumpsIsCutOff(GameTestHelper helper) {
        ServerPlayer player = airborne(helper, 6.0);
        player.setItemSlot(EquipmentSlot.CHEST, jumping(helper, player));
        int accepted = 0;
        for (int i = 0; i < 100; i++) {
            if (DoubleJump.accept(player)) {
                accepted++;
            }
            land(helper, player);
        }
        helper.assertTrue(accepted >= 4 && accepted <= 10, "jumps accepted out of 100 in one tick: " + accepted);
        helper.succeed();
    }

    // ---------------------------------------------------------------- the fall

    /** Wherever on the way down it is used, the second jump saves nothing. */
    @GameTest(template = "empty", skyAccess = true, timeoutTicks = 200)
    public static void aFallHurtsAsMuchWithTheJumpAsWithoutIt(GameTestHelper helper) {
        double height = 15.5; // away from a whole number, where the last bit of a float decides a half heart
        ServerPlayer plain = airborne(helper, height);
        float expected = fall(helper, plain, Double.MAX_VALUE, p -> {});
        near(helper, expected, 13.0, 1.0, "a plain fall of 15.5 blocks");
        for (double after : new double[] {1.0, 8.0, 15.0}) {
            ServerPlayer player = airborne(helper, height);
            player.setItemSlot(EquipmentSlot.CHEST, jumping(helper, player));
            float hurt = fall(helper, player, after, p -> {});
            helper.assertTrue(hurt >= expected - 0.01F,
                    "jumping after " + after + " blocks cost " + hurt + ", the plain fall " + expected);
            player.discard();
        }
        helper.succeed();
    }

    /** The fall is on the player, where a logout saves it, and not only in the mod's memory. */
    @GameTest(template = "empty", skyAccess = true)
    public static void theFallBeforeTheJumpIsSavedWithThePlayer(GameTestHelper helper) {
        ServerPlayer player = airborne(helper, 16.0);
        player.setItemSlot(EquipmentSlot.CHEST, jumping(helper, player));
        double top = player.getY();
        double[] least = {Double.MAX_VALUE};
        boolean[] after = {false};
        fall(helper, player, 10.0, p -> {
            after[0] |= top - p.getY() >= 10.0;
            if (after[0] && !p.onGround()) {
                least[0] = Math.min(least[0], p.fallDistance);
            }
        });
        helper.assertTrue(after[0] && least[0] >= 8.5, "fall distance never drops below what was fallen, less the rise: " + least[0]);
        helper.succeed();
    }

    /** Whatever else ends a fall still does: Slow Falling, a cobweb, another mod. */
    @GameTest(template = "empty", skyAccess = true)
    public static void somethingElseEndingTheFallStillEndsIt(GameTestHelper helper) {
        ServerPlayer player = airborne(helper, 16.0);
        player.setItemSlot(EquipmentSlot.CHEST, jumping(helper, player));
        double floor = helper.absoluteVec(Vec3.atBottomCenterOf(STAND)).y;
        boolean[] done = {false};
        float hurt = fall(helper, player, 8.0, p -> {
            if (!done[0] && p.getY() < floor + 5.0) {
                p.resetFallDistance();
                done[0] = true;
            }
        });
        helper.assertTrue(done[0] && hurt <= 2.5F, "only the last 5 blocks count, got " + hurt);
        helper.succeed();
    }

    // ---------------------------------------------------------------- beside the flights

    /** Elytra Flight takes its place, slots and all, and does not let it back on. */
    @GameTest(template = "empty", skyAccess = true)
    public static void elytraFlightTakesDoubleJumpsPlace(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack jumping = jumping(helper, player);
        int free = ForgeweaveModifiers.freeSlots(jumping);
        ItemStack gliding = ArmorModifierGameTests.apply(helper, player, jumping, new ItemStack(Items.ELYTRA));
        helper.assertTrue(ForgeweaveModifiers.entry(gliding, WornModifiers.DOUBLE_JUMP_ID) == null, "Double Jump is gone");
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(gliding), free, "free slots: 1 back, 1 spent");
        ArmorModifierGameTests.assertRefused(helper,
                ArmorModifierGameTests.load(helper, player, gliding, new ItemStack(Items.WIND_CHARGE, 8)),
                "a piece with Elytra Flight refuses Double Jump");
        helper.succeed();
    }

    /** Both reagents at once would burn the wind charges for nothing, whichever slot they are in. */
    @GameTest(template = "empty", skyAccess = true)
    public static void bothInOneCraftAreRefused(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack plain = chestplate(helper, player);
        ItemStack charges = new ItemStack(Items.WIND_CHARGE, 8);
        ItemStack elytra = new ItemStack(Items.ELYTRA);
        for (List<ItemStack> slots : List.of(List.of(charges, elytra), List.of(elytra, charges))) {
            var outcome = ModifierApplication
                    .resolve(helper.getLevel().registryAccess(), plain, slots).orElseThrow();
            helper.assertTrue(outcome.output().isEmpty() && outcome.rejection() != null, "refused with a reason: " + slots);
        }
        helper.succeed();
    }
}
