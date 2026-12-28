package dev.gkissel.forgeweave.gametest.hook;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.gametest.GameTest;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

/**
 * What a molten metal and blood do to what is in them, with the game's own two fluids for comparison. Up to
 * 26.3 the game knows no fluids but water and lava, so NeoForge and the Fabric build each carry the rest
 * themselves. The numbers were read off NeoForge, and both loaders have to reach them.
 *
 * <p>How a mob walks and swims in our fluids is left out. On NeoForge 26.3.0.99 and 26.3.0.119 nothing alive
 * can move in any mod's fluid. The Fabric build has a test of its own for that.
 */
@GameTestHolder("forgeweave")
@PrefixGameTestTemplate(false)
public class FluidPhysicsGameTests {

    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final Vec3 MIDDLE = new Vec3(1.5, 2.0, 1.5);

    @GameTest(template = "empty")
    public static void moltenIron(GameTestHelper helper) {
        scenes(helper, ForgeweaveFluids.IRON.block().get(), """
                slows a fall fall 4.0000
                breath and fire on fire air 300
                item 0.0000 0.0259 0.0000 speed 0.0000 0.0045 0.0000 fall 0.0000
                arrow 0.7960 -0.0500 0.0000 speed 0.3920 -0.0995 0.0000 fall 0.0000 on fire
                orb 0.0000 -0.6094 0.0000 speed 0.0000 -0.1678 0.0000 fall 0.2886 on fire
                boat 0.0000 -0.8400 0.0000 speed 0.0000 -0.2400 0.0000 fall 0.4019 on fire
                player swimming false in water false in lava false
                path LAVA
                blast resistance 1.0
                item in a flow 0.0914 0.0102 0.0000 speed 0.0274 0.0028 0.0000 fall 0.0000
                path beside FIRE_IN_NEIGHBOR""");
    }

    @GameTest(template = "empty")
    public static void blood(GameTestHelper helper) {
        scenes(helper, ForgeweaveFluids.BLOOD.block().get(), """
                slows a fall fall 4.0000
                breath and fire on fire air 296
                item 0.0000 0.0259 0.0000 speed 0.0000 0.0045 0.0000 fall 0.0000
                arrow 0.7960 -0.0500 0.0000 speed 0.3920 -0.0995 0.0000 fall 0.0000
                orb 0.0000 -0.6094 0.0000 speed 0.0000 -0.1678 0.0000 fall 0.2886
                boat 0.0000 -0.8400 0.0000 speed 0.0000 -0.2400 0.0000 fall 0.4019
                player swimming true in water false in lava false
                path WATER
                blast resistance 1.0
                item in a flow 0.4768 0.0102 0.0000 speed 0.1536 0.0028 0.0000 fall 0.0000
                path beside WATER_BORDER""");
    }

    @GameTest(template = "empty")
    public static void water(GameTestHelper helper) {
        scenes(helper, Blocks.WATER, """
                slows a fall fall 0.0000
                breath and fire air 296
                item 0.0000 0.0259 0.0000 speed 0.0000 0.0045 0.0000 fall 0.0000
                arrow 0.6400 -0.0500 0.0000 speed 0.1440 -0.0800 0.0000 fall 0.0000
                orb 0.0000 0.0102 0.0000 speed 0.0000 0.0028 0.0000 fall 0.0000
                boat 0.0000 -0.4175 0.0000 speed 0.0000 -0.0971 0.0000 fall 0.0971
                player swimming true in water true in lava false
                path WATER
                blast resistance 100.0
                item in a flow 0.4768 0.0102 0.0000 speed 0.1536 0.0028 0.0000 fall 0.0000
                path beside WATER_BORDER""");
    }

    @GameTest(template = "empty")
    public static void lava(GameTestHelper helper) {
        scenes(helper, Blocks.LAVA, """
                slows a fall fall 4.0000
                breath and fire on fire air 300
                item 0.0000 0.0259 0.0000 speed 0.0000 0.0045 0.0000 fall 0.0000
                arrow 0.7960 -0.0500 0.0000 speed 0.3920 -0.0995 0.0000 fall 0.0000 on fire
                boat 0.0000 -0.8400 0.0000 speed 0.0000 -0.2400 0.0000 fall 0.4019 on fire
                player swimming false in water false in lava true
                path LAVA
                blast resistance 100.0
                item in a flow 0.0823 0.0102 0.0000 speed 0.0242 0.0028 0.0000 fall 0.0000
                path beside FIRE_IN_NEIGHBOR""");
    }

    /** Everything happens inside one game tick, so the fluid itself never gets to spread. */
    private static void scenes(GameTestHelper helper, Block fluid, String expected) {
        List<String> got = new ArrayList<>();
        BlockState source = fluid.defaultBlockState();
        fill(helper, source, 4);

        got.add("slows a fall " + pig(helper, pig -> pig.fallDistance = 8, 1).replaceAll(".*(fall \\S+).*", "$1"));
        got.add("breath and fire " + pig(helper, pig -> pig.setRemainingFireTicks(90), 3).replaceAll(".*fall \\S+ ", ""));
        got.add("item " + moved(helper, new ItemEntity(helper.getLevel(), 0, 0, 0, new ItemStack(Items.NETHERITE_INGOT), 0, 0, 0), item -> {}, 10));
        got.add("arrow " + moved(helper, new Arrow(EntityTypes.ARROW, helper.getLevel()), arrow -> arrow.setDeltaMovement(0.4, 0, 0), 2));
        if (fluid != Blocks.LAVA) { // where it hops about at random
            got.add("orb " + moved(helper, new ExperienceOrb(helper.getLevel(), 0, 0, 0, 1), orb -> {}, 6));
        }
        got.add("boat " + moved(helper, EntityTypes.OAK_BOAT.create(helper.getLevel(), net.minecraft.world.entity.EntitySpawnReason.COMMAND), boat -> {}, 6));

        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(helper.absoluteVec(MIDDLE));
        player.setSprinting(true);
        player.doTick(); // the server's half of a player leaves out what the client does for it
        player.setSprinting(true);
        player.doTick();
        got.add("player swimming " + player.isSwimming() + " in water " + player.isInWater() + " in lava " + player.isInLava());
        player.level().getServer().getPlayerList().remove(player);

        Mob walker = helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(1, 3, 1));
        got.add("path " + WalkNodeEvaluator.getPathTypeStatic(walker, helper.absolutePos(new BlockPos(1, 2, 1))));
        walker.discard();
        got.add("blast resistance " + source.getFluidState().getExplosionResistance());

        // A flow to the east, shallow at the far end.
        fill(helper, Blocks.AIR.defaultBlockState(), 4);
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, 2, z)),
                        source.setValue(LiquidBlock.LEVEL, x * 2), FLAGS);
                helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, 1, z)), Blocks.STONE.defaultBlockState(), FLAGS);
            }
        }
        got.add("item in a flow " + moved(helper, new ItemEntity(helper.getLevel(), 0, 0, 0, new ItemStack(Items.NETHERITE_INGOT), 0, 0, 0), item -> {}, 6));
        got.add("path beside " + pathBeside(helper));
        fill(helper, Blocks.AIR.defaultBlockState(), 4);

        String all = String.join("\n", got);
        helper.assertTrue(all.equals(expected.strip()), "\ngot\n" + all + "\nwant\n" + expected.strip());
        helper.succeed();
    }

    /** What a walker thinks of dry ground next to the fluid. */
    private static String pathBeside(GameTestHelper helper) {
        helper.getLevel().setBlock(helper.absolutePos(new BlockPos(1, 2, 0)), Blocks.AIR.defaultBlockState(), FLAGS);
        Mob walker = helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(1, 3, 1));
        String type = String.valueOf(WalkNodeEvaluator.getPathTypeStatic(walker, helper.absolutePos(new BlockPos(1, 2, 0))));
        walker.discard();
        return type;
    }

    public static void fill(GameTestHelper helper, BlockState state, int height) {
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                for (int y = 1; y <= height; y++) {
                    helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, y, z)), state, FLAGS);
                }
            }
        }
    }

    public static String pig(GameTestHelper helper, Consumer<Mob> start, int ticks) {
        return pig(helper, start, pig -> {}, ticks);
    }

    public static String pig(GameTestHelper helper, Consumer<Mob> start, Consumer<Mob> eachTick, int ticks) {
        Mob pig = EntityTypes.PIG.create(helper.getLevel(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        pig.goalSelector.removeAllGoals(goal -> true);
        return moved(helper, pig, start, eachTick, ticks);
    }

    private static <E extends Entity> String moved(GameTestHelper helper, E entity, Consumer<E> start, int ticks) {
        return moved(helper, entity, start, unchanged -> {}, ticks);
    }

    private static <E extends Entity> String moved(GameTestHelper helper, E entity, Consumer<E> start, Consumer<E> eachTick, int ticks) {
        Vec3 from = helper.absoluteVec(MIDDLE);
        entity.setYRot(0);
        entity.setYHeadRot(0);
        entity.setPos(from);
        entity.setOldPosAndRot();
        entity.setDeltaMovement(Vec3.ZERO);
        entity.tick(); // the first tick of an entity counts for less
        entity.setPos(from);
        entity.setDeltaMovement(Vec3.ZERO);
        start.accept(entity);
        for (int tick = 0; tick < ticks; tick++) {
            eachTick.accept(entity);
            entity.tick();
        }
        Vec3 way = entity.position().subtract(from);
        String told = at(way) + " speed " + at(entity.getDeltaMovement()) + " fall " + at(entity.fallDistance)
                + (entity.isOnFire() ? " on fire" : "")
                + (entity instanceof LivingEntity living ? " air " + living.getAirSupply() : "");
        entity.discard();
        return told;
    }

    private static String at(Vec3 vec) {
        return at(vec.x) + " " + at(vec.y) + " " + at(vec.z);
    }

    private static String at(double value) {
        String text = String.format(Locale.ROOT, "%.4f", value);
        return text.equals("-0.0000") ? "0.0000" : text;
    }

    private FluidPhysicsGameTests() {}
}
