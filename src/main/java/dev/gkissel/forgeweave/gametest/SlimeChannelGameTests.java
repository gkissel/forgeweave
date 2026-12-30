package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.util.FakePlayer;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ChannelDirection;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SlimeChannelBlock;
import dev.gkissel.forgeweave.block.SlimeChannelBlock.Connection;
import dev.gkissel.forgeweave.block.SlimeChannelMovement;
import dev.gkissel.forgeweave.block.SlimeColour;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;

/** The slime channel (issue #1497), upstream 1.12's {@code BlockSlimeChannel}. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SlimeChannelGameTests {

    private static final BlockPos POS = new BlockPos(4, 3, 4);

    // ------------------------------------------------------------------------------- pushing

    /**
     * An item, a mob and a player that start at rest in the slime end up further along the flow than in
     * the same channel with a signal: on the floor, the ceiling and all four walls, in all 8 directions.
     * Across the flow they do not drift, and where it does not run down they also fall less.
     */
    @GameTest(template = "empty")
    public static void everyDirectionOnEverySidePushesItemsMobsAndPlayers(GameTestHelper helper) {
        List<String> wrong = new ArrayList<>();
        for (Direction side : Direction.values()) {
            for (ChannelDirection direction : ChannelDirection.values()) {
                BlockState running = channel(side, direction);
                List<Direction> flows = direction.getFlows(side);
                for (Map.Entry<String, Supplier<Entity>> kind : entities(helper).entrySet()) {
                    Vec3 pushed = drift(helper, running, false, kind.getValue().get())
                            .subtract(drift(helper, running, true, kind.getValue().get()));
                    for (Direction.Axis axis : Direction.Axis.values()) {
                        double expected = flows.stream().filter(flow -> flow.getAxis() == axis)
                                .mapToDouble(flow -> flow.getAxisDirection().getStep()).sum();
                        if (axis == Direction.Axis.Y && expected == 0) {
                            expected = 1; // slowed fall
                        }
                        double got = pushed.get(axis);
                        if (expected == 0 ? Math.abs(got) > 1.0E-6 : got * expected < 1.0E-3) {
                            wrong.add(kind.getKey() + " on " + side + " flowing " + direction + " moved " + pushed);
                            break;
                        }
                    }
                }
            }
        }
        helper.assertTrue(wrong.isEmpty(), wrong.size() + " wrong: " + wrong);
        helper.succeed();
    }

    /** How far {@code entity} gets in 4 ticks after starting at rest in a lone {@code channel}. */
    private static Vec3 drift(GameTestHelper helper, BlockState channel, boolean powered, Entity entity) {
        Direction side = channel.getValue(SlimeChannelBlock.SIDE);
        // The signal comes from a neighbour the entity does not reach.
        BlockPos signal = side.getAxis() == Direction.Axis.X ? POS.north() : POS.east();
        helper.setBlock(POS.north(), Blocks.AIR);
        helper.setBlock(POS.east(), Blocks.AIR);
        if (powered) {
            helper.setBlock(signal, Blocks.REDSTONE_BLOCK);
        }
        helper.setBlock(POS, channel);
        helper.assertBlockProperty(POS, SlimeChannelBlock.POWERED, powered);
        Vec3 start = Vec3.atBottomCenterOf(helper.absolutePos(POS)).add(side.getStepX() * 0.25D,
                side == Direction.UP ? 0.7D : side == Direction.DOWN ? 0.2D : 0.3D, side.getStepZ() * 0.25D);
        entity.snapTo(start.x, start.y, start.z, 0, 0);
        entity.setDeltaMovement(Vec3.ZERO);
        for (int i = 0; i < 4; i++) {
            tick(entity);
        }
        return entity.position().subtract(start);
    }

    private static Map<String, Supplier<Entity>> entities(GameTestHelper helper) {
        return Map.of("item", () -> new ItemEntity(helper.getLevel(), 0, 0, 0, new ItemStack(Items.STICK)),
                "pig", () -> quietPig(helper), "player", () -> helper.makeMockPlayer(GameType.SURVIVAL));
    }

    /** Ticks {@code entity} as its level does: the slime tells ticks apart by the count. */
    private static void tick(Entity entity) {
        entity.tickCount++;
        entity.tick();
    }

    /** A pig that only moves when it is moved. */
    private static Pig quietPig(GameTestHelper helper) {
        Pig pig = EntityTypes.PIG.create(helper.getLevel(), EntitySpawnReason.LOAD);
        pig.goalSelector.removeAllGoals(goal -> true);
        pig.getNavigation().setCanFloat(false);
        return pig;
    }

    /**
     * Upstream's numbers: 0.01 a tick, half again for items, three times that upwards. Something alive gets
     * them less the fifth that water takes off right after the push on 1.12.
     */
    @GameTest(template = "empty")
    public static void pushIsUpstreamsStrength(GameTestHelper helper) {
        assertPush(helper, Direction.DOWN, ChannelDirection.NORTH, quietPig(helper), new Vec3(0, 0, -0.008));
        assertPush(helper, Direction.DOWN, ChannelDirection.SOUTHEAST, quietPig(helper), new Vec3(0.008, 0, 0.008));
        assertPush(helper, Direction.WEST, ChannelDirection.NORTH, quietPig(helper), new Vec3(0, 0.024, 0));
        assertPush(helper, Direction.WEST, ChannelDirection.SOUTH, quietPig(helper), new Vec3(0, -0.008, 0));
        ItemEntity item = new ItemEntity(helper.getLevel(), 0, 0, 0, new ItemStack(Items.STICK));
        assertPush(helper, Direction.DOWN, ChannelDirection.NORTH, item, new Vec3(0, 0, -0.015));
        assertPush(helper, Direction.WEST, ChannelDirection.NORTH, item, new Vec3(0, 0.045, 0));
        helper.succeed();
    }

    private static void assertPush(GameTestHelper helper, Direction side, ChannelDirection direction, Entity entity, Vec3 push) {
        BlockState state = channel(side, direction);
        BlockPos pos = helper.absolutePos(POS);
        entity.setPos(Vec3.atCenterOf(pos).subtract(side.getStepX() * -0.2D, 0.2D, side.getStepZ() * -0.2D));
        entity.setDeltaMovement(Vec3.ZERO);
        state.entityInside(helper.getLevel(), pos, entity, InsideBlockEffectApplier.NOOP, true);
        helper.assertTrue(entity.getDeltaMovement().distanceTo(push) < 1.0E-9,
                side + " " + direction + " must push " + entity.getType() + " by " + push + ", got " + entity.getDeltaMovement());
    }

    /**
     * The server leaves a remote player's speed alone, because their own client predicts the push and
     * sends the position back. It still ends their fall.
     */
    @GameTest(template = "empty")
    public static void serverDoesNotPushARemotePlayer(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "channel-test"));
        player.fallDistance = 20;
        assertPush(helper, Direction.WEST, ChannelDirection.NORTH, player, Vec3.ZERO);
        helper.assertTrue(player.fallDistance == 0, "the slime must end a player's fall on the server too");
        helper.succeed();
    }

    /** A dropped item and a pig ride a floor channel into a wall channel and come out on top. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void itemAndMobAreCarriedAlongAndUpAWall(GameTestHelper helper) {
        for (int x : new int[] {2, 6}) {
            for (int z = 3; z <= 6; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 2, z), channel(Direction.DOWN, ChannelDirection.NORTH));
            }
            for (int y = 2; y <= 3; y++) {
                helper.setBlock(new BlockPos(x, y, 2), Blocks.STONE);
                BlockPos wall = new BlockPos(x, y, 3);
                helper.setBlock(wall, Block.updateFromNeighbourShapes(channel(Direction.NORTH, ChannelDirection.NORTH),
                        helper.getLevel(), helper.absolutePos(wall)));
            }
            helper.assertBlockProperty(new BlockPos(x, 2, 3), SlimeChannelBlock.CONNECTED, Connection.OUTER);
        }
        ItemEntity item = helper.spawnItem(Items.STICK, 2.5F, 2.2F, 6.5F);
        item.setDeltaMovement(Vec3.ZERO);
        Mob pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(6, 2, 6));
        helper.succeedWhen(() -> {
            for (Entity rider : List.of(item, pig)) {
                Vec3 at = helper.relativeVec(rider.position());
                helper.assertTrue(at.y > 3.4 && at.z < 4, rider.getType() + " must be at the top of the wall, is at " + at);
            }
        });
    }

    // ------------------------------------------------------------------------------- water-like

    /** 1.12 water: a falling pig slows to a crawl in a stopped channel and lands unhurt out of a running one. */
    @GameTest(template = "empty")
    public static void slowsAndEndsAFall(GameTestHelper helper) {
        BlockState wall = channel(Direction.NORTH, ChannelDirection.WEST);
        for (int y = 1; y <= 4; y++) {
            helper.getLevel().setBlock(helper.absolutePos(new BlockPos(4, y, 4)), wall, 2 | 16);
        }
        Pig pig = quietPig(helper);
        Vec3 top = helper.absoluteVec(new Vec3(4.5, 4.5, 4.45));
        pig.snapTo(top.x, top.y, top.z, 0, 0);
        pig.setDeltaMovement(0, -1.5, 0);
        pig.fallDistance = 20;
        for (int i = 0; i < 5; i++) {
            tick(pig);
        }
        helper.assertTrue(pig.getDeltaMovement().y > -0.1, "the slime must break the fall, still at " + pig.getDeltaMovement());
        helper.assertTrue(pig.fallDistance == 0 && pig.isInWater(), "a pig in the slime must count as in water");
        helper.succeed();
    }

    /**
     * Holding jump swims up. On the ground it must not leap: 1.12 swims whenever its water flag is set.
     */
    @GameTest(template = "empty")
    public static void jumpSwimsUp(GameTestHelper helper) {
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(new BlockPos(4, y, 4), channel(Direction.NORTH, ChannelDirection.EAST));
            helper.setBlock(new BlockPos(5, y, 4), Blocks.STONE); // keeps the player from drifting out
        }
        helper.setBlock(new BlockPos(4, 0, 4), Blocks.STONE);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 start = helper.absoluteVec(new Vec3(4.5, 1, 4.4));
        player.snapTo(start.x, start.y, start.z, 0, 0);
        double fastest = 0;
        for (int i = 0; i < 20; i++) {
            player.setJumping(true);
            tick(player);
            fastest = Math.max(fastest, player.getDeltaMovement().y);
        }
        helper.assertTrue(player.getY() > start.y + 0.4, "holding jump must swim up, got to " + (player.getY() - start.y));
        helper.assertTrue(fastest < 0.2, "and must not leap, reached " + fastest);
        helper.succeed();
    }

    /** A mob the flow holds against a wall stays there. Water today would hop it out and over. */
    @GameTest(template = "empty")
    public static void theFlowDoesNotLiftAMobOverAWall(GameTestHelper helper) {
        BlockPos floor = new BlockPos(4, 1, 4);
        helper.setBlock(floor.below(), Blocks.STONE);
        helper.setBlock(floor.east(), Blocks.STONE);
        helper.setBlock(floor, channel(Direction.DOWN, ChannelDirection.EAST));
        Pig pig = quietPig(helper);
        Vec3 start = helper.absoluteVec(new Vec3(4.4, 1, 4.5));
        pig.snapTo(start.x, start.y, start.z, 0, 0);
        double highest = 0;
        for (int i = 0; i < 40; i++) {
            tick(pig);
            highest = Math.max(highest, pig.getY() - start.y);
        }
        helper.assertTrue(pig.horizontalCollision, "the flow must hold the pig against the wall, it is at "
                + helper.relativeVec(pig.position()));
        helper.assertTrue(highest < 0.3, "and must not lift it, it rose " + highest);
        helper.succeed();
    }

    /** An item past its time stays while it is in the slime and goes once it is out. */
    @GameTest(template = "empty")
    public static void itemsInTheSlimeDoNotDespawn(GameTestHelper helper) {
        BlockPos floor = new BlockPos(3, 1, 3);
        helper.setBlock(floor.below(), Blocks.STONE);
        helper.setBlock(floor, channel(Direction.DOWN, ChannelDirection.NORTH).setValue(SlimeChannelBlock.POWERED, true));
        helper.setBlock(floor.above(), Blocks.REDSTONE_BLOCK);
        helper.setBlock(floor.east(3).below(), Blocks.STONE);
        ItemEntity kept = helper.spawnItem(Items.STICK, 3.5F, 1.1F, 3.5F);
        ItemEntity lost = helper.spawnItem(Items.STICK, 6.5F, 1.1F, 3.5F);
        for (ItemEntity item : List.of(kept, lost)) {
            item.setDeltaMovement(Vec3.ZERO);
            item.lifespan = 10;
        }
        ItemEntity untakeable = helper.spawnItem(Items.STICK, 3.5F, 1.1F, 3.5F);
        untakeable.setDeltaMovement(Vec3.ZERO);
        untakeable.setNeverPickUp();
        untakeable.lifespan = 10;
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(lost.isRemoved(), "an item on plain ground must despawn, or this test proves nothing");
            helper.assertFalse(kept.isRemoved(), "an item in a slime channel must not despawn");
            helper.assertTrue(untakeable.isRemoved(), "a drop nobody can pick up must despawn in a slime channel too");
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------------------- corners, power

    /** The two corner shapes, whichever channel is placed first, and none on a diagonal or a miss. */
    @GameTest(template = "empty")
    public static void channelsJoinAroundCorners(GameTestHelper helper) {
        BlockState floor = channel(Direction.DOWN, ChannelDirection.NORTH);
        helper.setBlock(POS, floor);
        helper.assertBlockProperty(POS, SlimeChannelBlock.CONNECTED, Connection.NONE);

        // A channel down the wall behind pours into this one, whatever its colour.
        helper.setBlock(POS.above(), colour(SlimeColour.PINK, Direction.SOUTH, ChannelDirection.SOUTH));
        helper.assertBlockProperty(POS, SlimeChannelBlock.CONNECTED, Connection.OUTER);
        helper.setBlock(POS.above(), channel(Direction.NORTH, ChannelDirection.SOUTH));
        helper.assertBlockProperty(POS, SlimeChannelBlock.CONNECTED, Connection.NONE);
        helper.setBlock(POS.above(), Blocks.AIR);

        // A channel on the wall ahead takes over from this one below.
        helper.setBlock(POS.below(), channel(Direction.NORTH, ChannelDirection.SOUTH));
        helper.assertBlockProperty(POS, SlimeChannelBlock.CONNECTED, Connection.INNER);
        helper.assertBlockProperty(POS.below(), SlimeChannelBlock.CONNECTED, Connection.NONE);
        helper.assertTrue(helper.getBlockState(POS).getShape(helper.getLevel(), helper.absolutePos(POS)).bounds().getZsize() == 0.5,
                "an inner corner must be a quarter block");
        helper.setBlock(POS, channel(Direction.DOWN, ChannelDirection.NORTHEAST));
        helper.assertBlockProperty(POS, SlimeChannelBlock.CONNECTED, Connection.NONE);

        // Placing the corner itself last gives the same shape.
        helper.setBlock(POS, Blocks.AIR);
        helper.setBlock(POS.below(), Blocks.STONE);
        helper.setBlock(POS.above(), channel(Direction.SOUTH, ChannelDirection.SOUTH));
        BlockState placed = placeAt(helper, helper.makeMockPlayer(GameType.SURVIVAL), POS.below(), Direction.UP, new Vec3(0.5, 1, 0.1));
        helper.assertTrue(placed.getValue(SlimeChannelBlock.CONNECTED) == Connection.OUTER, "placed as " + placed);
        helper.succeed();
    }

    /** The quarter an outer corner adds pulls towards the floor it stands on. */
    @GameTest(template = "empty")
    public static void outerCornerPushesTowardsItsSide(GameTestHelper helper) {
        BlockState outer = channel(Direction.DOWN, ChannelDirection.NORTH).setValue(SlimeChannelBlock.CONNECTED, Connection.OUTER);
        BlockPos pos = helper.absolutePos(POS);
        ItemEntity item = new ItemEntity(helper.getLevel(), 0, 0, 0, new ItemStack(Items.STICK));
        item.setPos(Vec3.atBottomCenterOf(pos).add(0, 0.6, 0.3));
        item.setDeltaMovement(Vec3.ZERO);
        outer.entityInside(helper.getLevel(), pos, item, InsideBlockEffectApplier.NOOP, true);
        helper.assertTrue(item.getDeltaMovement().distanceTo(new Vec3(0, -0.015, 0)) < 1.0E-9,
                "got " + item.getDeltaMovement());
        item.setPos(Vec3.atBottomCenterOf(pos).add(0, 0.6, -0.3));
        item.setDeltaMovement(Vec3.ZERO);
        outer.entityInside(helper.getLevel(), pos, item, InsideBlockEffectApplier.NOOP, true);
        helper.assertTrue(item.getDeltaMovement().equals(Vec3.ZERO), "the empty quarter must not push");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aSignalStopsTheFlowAndLosingItStartsItAgain(GameTestHelper helper) {
        helper.setBlock(POS, channel(Direction.DOWN, ChannelDirection.EAST));
        helper.setBlock(POS.north(), Blocks.REDSTONE_BLOCK);
        helper.assertBlockProperty(POS, SlimeChannelBlock.POWERED, true);
        Pig pig = quietPig(helper);
        BlockPos pos = helper.absolutePos(POS);
        pig.setPos(Vec3.atBottomCenterOf(pos));
        pig.setDeltaMovement(Vec3.ZERO);
        helper.getBlockState(POS).entityInside(helper.getLevel(), pos, pig, InsideBlockEffectApplier.NOOP, true);
        helper.assertTrue(pig.getDeltaMovement().equals(Vec3.ZERO), "a channel with a signal must not push");
        helper.assertTrue(SlimeChannelMovement.isInChannel(pig), "but it must still act like water");

        helper.setBlock(POS.north(), Blocks.AIR);
        helper.assertBlockProperty(POS, SlimeChannelBlock.POWERED, false);
        helper.getBlockState(POS).entityInside(helper.getLevel(), pos, pig, InsideBlockEffectApplier.NOOP, true);
        helper.assertTrue(pig.getDeltaMovement().x > 0, "without the signal it must push again");
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- placement

    /** Upstream's click rules: the edge or corner clicked, the way you look in the middle, sneaking reverses. */
    @GameTest(template = "empty")
    public static void placementFollowsTheClickAndTheLook(GameTestHelper helper) {
        ChannelDirection[][] cells = {
                {ChannelDirection.NORTHWEST, ChannelDirection.NORTH, ChannelDirection.NORTHEAST},
                {ChannelDirection.WEST, null, ChannelDirection.EAST},
                {ChannelDirection.SOUTHWEST, ChannelDirection.SOUTH, ChannelDirection.SOUTHEAST}};
        for (Direction side : Direction.values()) {
            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 3; column++) {
                    double u = 0.15 + column * 0.35;
                    double v = 0.15 + row * 0.35;
                    Vec3 hit = switch (side) {
                        case DOWN, UP -> new Vec3(u, 0, v);
                        case NORTH -> new Vec3(u, 1 - v, 0);
                        case SOUTH -> new Vec3(1 - u, 1 - v, 1);
                        case WEST -> new Vec3(0, 1 - v, 1 - u);
                        case EAST -> new Vec3(1, 1 - v, u);
                    };
                    // The middle: looking straight at a wall means up, looking north on a floor means north.
                    float yRot = side.getAxis() == Direction.Axis.Y ? 180 : side.toYRot();
                    ChannelDirection expected = cells[row][column] == null ? ChannelDirection.NORTH : cells[row][column];
                    ChannelDirection got = SlimeChannelBlock.placementDirection(side, hit, yRot, false);
                    helper.assertTrue(got == expected, side + " cell " + row + "," + column + ": " + got + ", not " + expected);
                    helper.assertTrue(SlimeChannelBlock.placementDirection(side, hit, yRot, true) == expected.getOpposite(),
                            "sneaking must turn it around");
                }
            }
        }

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, Blocks.STONE);
        for (Direction face : Direction.values()) {
            BlockState placed = placeAt(helper, player, POS, face, Vec3.atCenterOf(BlockPos.ZERO).relative(face, 0.5));
            helper.assertTrue(placed.getValue(SlimeChannelBlock.SIDE) == face.getOpposite(),
                    "clicking the " + face + " face must lay the slime against it");
        }
        // Turning a structure turns the flow with it.
        for (Direction side : Direction.values()) {
            for (ChannelDirection direction : ChannelDirection.values()) {
                BlockState turned = channel(side, direction).rotate(Rotation.CLOCKWISE_90);
                List<Direction> flows = turned.getValue(SlimeChannelBlock.DIRECTION).getFlows(turned.getValue(SlimeChannelBlock.SIDE));
                helper.assertTrue(flows.containsAll(direction.getFlows(side).stream().map(Rotation.CLOCKWISE_90::rotate).toList()),
                        side + " " + direction + " turned the wrong way");
            }
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- crafting

    /** One congealed slime smelts into three channels of its colour, unless the gadgets are off. */
    @GameTest(template = "empty")
    public static void congealedSlimeSmeltsIntoThreeChannels(GameTestHelper helper) {
        for (SlimeColour colour : SlimeColour.values()) {
            ItemStack made = smelt(helper, colour);
            helper.assertTrue(made.is(ForgeweaveItems.slimeChannels().get(colour).get()) && made.getCount() == 3,
                    colour + " congealed slime must smelt into 3 channels, got " + made);
        }
        ForgeweaveConfig.GADGETS.set(false);
        try {
            helper.assertTrue(smelt(helper, SlimeColour.BLUE).isEmpty(), "with the gadgets off it must not smelt");
            helper.assertValueEqual(hiddenSmelting(helper).size(), 6,
                    "smelting recipes hidden from the viewers");
        } finally {
            ForgeweaveConfig.GADGETS.set(true);
        }
        helper.assertTrue(hiddenSmelting(helper).isEmpty(),
                "and must hide nothing with them on");
        helper.succeed();
    }

    private static List<RecipeHolder<SmeltingRecipe>> hiddenSmelting(GameTestHelper helper) {
        return RecipeViewerContent.disabledSmelting(helper.getLevel().recipeAccess().recipeMap().byType(RecipeType.SMELTING));
    }

    private static ItemStack smelt(GameTestHelper helper, SlimeColour colour) {
        SingleRecipeInput input = new SingleRecipeInput(new ItemStack(ForgeweaveBlocks.slimeFamily(colour).congealed().get()));
        return helper.getLevel().recipeAccess().getRecipeFor(RecipeType.SMELTING, input, helper.getLevel())
                .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    // ------------------------------------------------------------------------------- helpers

    private static BlockState channel(Direction side, ChannelDirection direction) {
        return colour(SlimeColour.GREEN, side, direction);
    }

    private static BlockState colour(SlimeColour colour, Direction side, ChannelDirection direction) {
        return ForgeweaveBlocks.slimeChannels().get(colour).get().defaultBlockState()
                .setValue(SlimeChannelBlock.SIDE, side).setValue(SlimeChannelBlock.DIRECTION, direction);
    }

    /** Places a channel on {@code face} of {@code against}, clicking {@code hit} within that block. */
    private static BlockState placeAt(GameTestHelper helper, Player player, BlockPos against, Direction face, Vec3 hit) {
        if (helper.getBlockState(against).isAir()) {
            helper.setBlock(against, Blocks.STONE);
        }
        ItemStack stack = new ItemStack(ForgeweaveItems.slimeChannels().get(SlimeColour.GREEN).get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos abs = helper.absolutePos(against);
        InteractionResult result = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atLowerCornerOf(abs).add(hit), face, abs, false)));
        helper.assertTrue(result.consumesAction(), "placing a channel on " + face + " must succeed, got " + result);
        return helper.getBlockState(against.relative(face));
    }
}
