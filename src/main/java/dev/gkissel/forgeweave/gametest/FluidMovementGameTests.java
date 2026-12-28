package dev.gkissel.forgeweave.gametest;

import java.util.function.Consumer;
import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

/**
 * Players, mobs and dropped items move in our fluids as they do in water. NeoForge sees to that on this
 * version. On Fabric the game alone would move players and mobs as in lava and let items sink, and mixins
 * of the Fabric module do it.
 *
 * <p>Each scene plays once in the fluid and once in water and compares every step. All of it happens in one
 * tick of the world, so no fluid gets to spread. The player is a mock one that runs the game's own movement.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class FluidMovementGameTests {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int SHALLOW = 1;
    private static final int DEEP = 3;
    private static final int STEPS = 20;
    /** Long enough to climb out of three blocks of water. */
    private static final int CLIMB_STEPS = 80;
    private static final double SAME = 1.0E-6;

    private static final Consumer<LivingEntity> STAND = entity -> {};
    private static final Consumer<LivingEntity> WALK = entity -> {
        if (entity instanceof Mob mob) {
            mob.getMoveControl().strafe(1, 0);
        } else {
            entity.zza = 1;
        }
    };
    private static final Consumer<LivingEntity> SWIM_UP = entity -> {
        if (entity instanceof Mob mob) {
            mob.getJumpControl().jump();
        } else {
            entity.setJumping(true);
        }
    };

    @GameTest(template = "empty")
    public static void aMobMovesInMoltenIronAsInWater(GameTestHelper helper) {
        movesAsInWater(helper, ForgeweaveFluids.IRON, FluidMovementGameTests::pig);
    }

    @GameTest(template = "empty")
    public static void aMobMovesInBloodAsInWater(GameTestHelper helper) {
        movesAsInWater(helper, ForgeweaveFluids.BLOOD, FluidMovementGameTests::pig);
    }

    @GameTest(template = "empty")
    public static void aPlayerMovesInMoltenIronAsInWater(GameTestHelper helper) {
        movesAsInWater(helper, ForgeweaveFluids.IRON, FluidMovementGameTests::player);
    }

    @GameTest(template = "empty")
    public static void aPlayerMovesInBloodAsInWater(GameTestHelper helper) {
        movesAsInWater(helper, ForgeweaveFluids.BLOOD, FluidMovementGameTests::player);
    }

    @GameTest(template = "empty")
    public static void aMobClimbsOut(GameTestHelper helper) {
        climbsOut(helper, FluidMovementGameTests::pig);
    }

    @GameTest(template = "empty")
    public static void aPlayerClimbsOut(GameTestHelper helper) {
        climbsOut(helper, FluidMovementGameTests::player);
    }

    /** Never broken, and here so that it stays that way. */
    @GameTest(template = "empty")
    public static void aDroppedItemFloatsUpAsInWater(GameTestHelper helper) {
        for (ForgeweaveFluids.MoltenMetal fluid : new ForgeweaveFluids.MoltenMetal[] {ForgeweaveFluids.IRON, ForgeweaveFluids.BLOOD}) {
            Vec3 ours = floated(helper, fluid.block().get());
            Vec3 water = floated(helper, Blocks.WATER);
            helper.assertTrue(water.y > 0.05, "an item must float up in water, moved " + water);
            helper.assertTrue(ours.distanceTo(water) < SAME, "in " + fluid.name() + " an item moved " + ours + ", in water " + water);
        }
        helper.succeed();
    }

    /** A swimmer that leaves water for one of our fluids is counted in both for a moment. */
    @GameTest(template = "empty")
    public static void aPlayerSwimsFromWaterIntoMoltenIron(GameTestHelper helper) {
        pool(helper, Blocks.WATER, DEEP, false);
        for (int x = 0; x < 3; x++) {
            for (int y = 1; y <= DEEP; y++) {
                set(helper, new BlockPos(x, y, 1), ForgeweaveFluids.IRON.block().get().defaultBlockState());
                set(helper, new BlockPos(x, y, 2), ForgeweaveFluids.IRON.block().get().defaultBlockState());
            }
        }
        LivingEntity player = player(helper);
        place(player, helper.absoluteVec(new Vec3(1.5, 2, 0.5)));
        double start = player.getZ();
        for (int step = 0; step < CLIMB_STEPS && player.getZ() < start + 2; step++) {
            step(player, WALK);
        }
        double crossed = player.getZ() - start;
        player.discard();
        helper.assertTrue(crossed >= 2, "the player must swim two blocks, from the water through the iron, got " + crossed);
        helper.succeed();
    }

    /** Every fluid Forgeweave adds, since each could be given a type of its own. */
    @GameTest(template = "empty")
    public static void noFluidHoldsAPlayer(GameTestHelper helper) {
        for (ForgeweaveFluids.MoltenMetal fluid : ForgeweaveFluids.all()) {
            pool(helper, fluid.block().get(), DEEP, false);
            LivingEntity player = player(helper);
            Vec3 from = helper.absoluteVec(new Vec3(1.5, 2, 1));
            place(player, from);
            for (int step = 0; step < STEPS / 2; step++) {
                step(player, WALK);
            }
            Vec3 moved = player.position().subtract(from);
            player.discard();
            helper.assertTrue(moved.z > 0.3 && moved.y < -0.05, "a player must walk and sink in " + fluid.name() + ", moved " + moved);
        }
        helper.succeed();
    }

    private static void movesAsInWater(GameTestHelper helper, ForgeweaveFluids.MoltenMetal fluid, Function<GameTestHelper, LivingEntity> who) {
        for (int depth : new int[] {SHALLOW, DEEP}) {
            String where = " in " + depth + " deep " + fluid.name();
            compare(helper, fluid, depth, who, STAND, "standing still" + where);
            Vec3 walked = compare(helper, fluid, depth, who, WALK, "walking" + where)[STEPS - 1];
            helper.assertTrue(walked.z > 0.5, "walking" + where + " must get somewhere, moved " + walked);
            // A swimmer that has reached the surface bobs there, so the highest step counts.
            double highest = 0;
            for (Vec3 step : compare(helper, fluid, depth, who, SWIM_UP, "swimming up" + where)) {
                highest = Math.max(highest, step.y);
            }
            helper.assertTrue(highest > 0.5, "swimming up" + where + " must get somewhere, got " + highest + " high");
        }
        helper.succeed();
    }

    /** Plays the same steps in the fluid and in water, and returns every step in the fluid. */
    private static Vec3[] compare(GameTestHelper helper, ForgeweaveFluids.MoltenMetal fluid, int depth,
            Function<GameTestHelper, LivingEntity> who, Consumer<LivingEntity> keys, String what) {
        Vec3 from = helper.absoluteVec(new Vec3(1.5, depth == SHALLOW ? 1 : 2, 0.7));
        Vec3[] water = path(helper, Blocks.WATER, depth, who, keys, from);
        Vec3[] ours = path(helper, fluid.block().get(), depth, who, keys, from);
        for (int step = 0; step < STEPS; step++) {
            helper.assertTrue(ours[step].distanceTo(water[step]) < SAME,
                    what + ", step " + step + ": moved " + ours[step] + ", in water " + water[step]);
        }
        return ours;
    }

    private static Vec3[] path(GameTestHelper helper, Block fluid, int depth, Function<GameTestHelper, LivingEntity> who,
            Consumer<LivingEntity> keys, Vec3 from) {
        pool(helper, fluid, depth, false);
        LivingEntity entity = who.apply(helper);
        place(entity, from);
        Vec3[] path = new Vec3[STEPS];
        for (int step = 0; step < STEPS; step++) {
            step(entity, keys);
            path[step] = entity.position().subtract(from);
        }
        entity.discard();
        return path;
    }

    private static void climbsOut(GameTestHelper helper, Function<GameTestHelper, LivingEntity> who) {
        for (ForgeweaveFluids.MoltenMetal fluid : new ForgeweaveFluids.MoltenMetal[] {ForgeweaveFluids.IRON, ForgeweaveFluids.BLOOD}) {
            for (int depth : new int[] {SHALLOW, DEEP}) {
                pool(helper, fluid.block().get(), depth, true);
                LivingEntity entity = who.apply(helper);
                place(entity, helper.absoluteVec(new Vec3(1.5, 1, 1)));
                Vec3 rim = helper.absoluteVec(new Vec3(1.5, depth + 1, 2));
                boolean out = false;
                for (int step = 0; step < CLIMB_STEPS && !out; step++) {
                    step(entity, WALK.andThen(SWIM_UP));
                    out = entity.getY() >= rim.y - SAME && entity.getZ() > rim.z;
                }
                Vec3 at = entity.position().subtract(rim);
                entity.discard();
                helper.assertTrue(out, "must climb out of " + depth + " deep " + fluid.name() + ", ended up " + at + " from the rim");
            }
        }
        helper.succeed();
    }

    private static Vec3 floated(GameTestHelper helper, Block fluid) {
        pool(helper, fluid, DEEP, false);
        ItemEntity item = new ItemEntity(helper.getLevel(), 0, 0, 0, new ItemStack(Items.NETHERITE_INGOT), 0, 0, 0);
        Vec3 from = helper.absoluteVec(new Vec3(1.5, 1.5, 1.5));
        place(item, from);
        for (int step = 0; step < STEPS; step++) {
            item.tick();
        }
        Vec3 moved = item.position().subtract(from);
        item.discard();
        return moved;
    }

    private static LivingEntity pig(GameTestHelper helper) {
        return helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(1, 4, 1));
    }

    private static LivingEntity player(GameTestHelper helper) {
        return helper.makeMockPlayer(GameType.SURVIVAL);
    }

    /** One tick with {@code keys} held. Molten metal burns, which is not what is tested here. */
    private static void step(LivingEntity entity, Consumer<LivingEntity> keys) {
        keys.accept(entity);
        entity.tick();
        entity.setHealth(entity.getMaxHealth());
    }

    /** Puts it there at rest, once it has noticed the fluid. */
    private static void place(Entity entity, Vec3 at) {
        entity.setYRot(0);
        entity.setYHeadRot(0);
        entity.setPos(at);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.tick();
        entity.setPos(at);
        entity.setDeltaMovement(Vec3.ZERO);
    }

    /** Three by three blocks of {@code fluid} on stone. With a rim, the far row is stone up to the surface. */
    private static void pool(GameTestHelper helper, Block fluid, int depth, boolean rim) {
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                for (int y = 0; y <= DEEP + 2; y++) {
                    set(helper, new BlockPos(x, y, z), y == 0 ? Blocks.STONE.defaultBlockState()
                            : y > depth ? Blocks.AIR.defaultBlockState()
                            : rim && z == 2 ? Blocks.STONE.defaultBlockState() : fluid.defaultBlockState());
                }
            }
        }
    }

    private static void set(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.getLevel().setBlock(helper.absolutePos(pos), state, FLAGS);
    }

    private FluidMovementGameTests() {}
}
