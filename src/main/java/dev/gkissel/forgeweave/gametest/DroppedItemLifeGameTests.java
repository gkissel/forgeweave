package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.entity.IndestructibleItemEntity;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/** The age of dropped parts, which the Fabric build has to count as NeoForge does. Vanilla has no field for a drop's lifetime. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class DroppedItemLifeGameTests {
    private static final BlockPos DROP = new BlockPos(3, 2, 3);

    /** A drop that is only there to be seen is gone a moment later. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aDropForShowIsGoneAtOnce(GameTestHelper helper) {
        drop(helper).makeFakeItem();
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(drops(helper).isEmpty(), "still there: " + drops(helper));
            helper.succeed();
        });
    }

    /** What is left of a drop's time is saved with it. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aLimitedLifeSurvivesASave(GameTestHelper helper) {
        ItemEntity vanilla = drop(helper);
        vanilla.setNeverPickUp();
        vanilla.lifespan = 300;
        whenSwapped(helper, () -> {
            CompoundTag tag = save(helper, drops(helper).getFirst());
            helper.assertValueEqual(tag.getIntOr("Lifespan", 0), 300, "saved lifespan");
            IndestructibleItemEntity reloaded = load(helper, tag);
            for (int tick = 0; tick < 310; tick++) {
                reloaded.tick();
            }
            helper.assertTrue(reloaded.isRemoved(), "outlived its time, saved as " + tag);
            helper.succeed();
        });
    }

    /** Two like parts join into one stack, but not once they have lain there for longer than vanilla's five minutes. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void youngDropsMerge(GameTestHelper helper) {
        merges(helper, 100, 1);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void oldDropsStayApart(GameTestHelper helper) {
        merges(helper, 7000, 2);
    }

    private static void merges(GameTestHelper helper, int age, int expected) {
        drop(helper);
        whenSwapped(helper, () -> {
            CompoundTag tag = save(helper, drops(helper).getFirst());
            drops(helper).getFirst().discard();
            tag.putShort("Age", (short) age);
            tag.remove("UUID");
            helper.getLevel().addFreshEntity(load(helper, tag));
            helper.getLevel().addFreshEntity(load(helper, tag));
            helper.runAfterDelay(100, () -> {
                helper.assertValueEqual(drops(helper).size(), expected, "stacks on the ground");
                helper.assertValueEqual(drops(helper).stream().mapToInt(drop -> drop.getItem().getCount()).sum(), 2, "parts");
                helper.succeed();
            });
        });
    }

    private static ItemEntity drop(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(DROP);
        ItemEntity entity = new ItemEntity(helper.getLevel(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                new ItemStack(ForgeweaveItems.PART_PICKAXE_HEAD.get()), 0, 0, 0);
        helper.getLevel().addFreshEntity(entity);
        return entity;
    }

    private static List<IndestructibleItemEntity> drops(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(IndestructibleItemEntity.class, new AABB(helper.absolutePos(DROP)).inflate(4));
    }

    private static void whenSwapped(GameTestHelper helper, Runnable body) {
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(drops(helper).isEmpty(), "waiting for the replacement"))
                .thenExecute(body);
    }

    private static CompoundTag save(GameTestHelper helper, IndestructibleItemEntity drop) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        helper.assertTrue(drop.save(output), "a dropped part must be saved");
        return output.buildResult();
    }

    private static IndestructibleItemEntity load(GameTestHelper helper, CompoundTag tag) {
        ServerLevel level = helper.getLevel();
        return (IndestructibleItemEntity) EntityType.loadEntityRecursive(tag, level,
                new EntitySpawnRequest(EntitySpawnReason.LOAD, false), entity -> entity);
    }
}
