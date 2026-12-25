package dev.gkissel.forgeweave.caster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The Alloy Caster's arithmetic (issue #986) and the save format of its orders, away from any world. */
class AlloyPlanTest {
    private static final int INGOT = 144;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Manyullyn's 2 and 2 for 2, into ingots. */
    private static AlloyPlan.Mix even(int one, int other, int alloy) {
        return new AlloyPlan.Mix(List.of(2, 2), 2, INGOT, List.of(one, other), alloy);
    }

    private static AlloyPlan.Supply supply(int fluid, int count, int perItem) {
        return new AlloyPlan.Supply(fluid, count, perItem);
    }

    @Test
    void itTakesAsManyCastsAsTheSlotsAllow() {
        AlloyPlan plan = AlloyPlan.of(even(0, 0, 0), List.of(supply(0, 64, 216), supply(1, 64, 216)), 90);
        assertEquals(List.of(45, 45), plan.items(), "ninety raw metals fill ninety slots");
        assertEquals(67, plan.casts());
        assertEquals(List.of(2, 2), AlloyPlan.of(even(0, 0, 0), List.of(supply(0, 2, 216), supply(1, 64, 216)), 90).items(),
                "no more of the one than there is of the other");
    }

    @Test
    void whatTheTanksHoldIsNotMeltedAgain() {
        assertEquals(List.of(0, 1), AlloyPlan.of(even(INGOT, 0, 0), List.of(supply(0, 5, INGOT), supply(1, 1, INGOT)), 9).items());
        AlloyPlan full = AlloyPlan.of(even(9 * INGOT, 9 * INGOT, 0), List.of(supply(0, 5, INGOT)), 9);
        assertEquals(0, full.total(), "the tanks have nine casts' worth");
        assertEquals(9, full.casts());
    }

    @Test
    void itNamesTheMetalThatIsMissing() {
        assertEquals(1, AlloyPlan.of(even(0, 0, 0), List.of(supply(0, 64, INGOT)), 9).lacking());
        assertEquals(0, AlloyPlan.of(even(0, INGOT, 0), List.of(), 9).lacking());
        assertEquals(1, AlloyPlan.of(even(0, 0, 0), List.of(supply(0, 64, INGOT)), Integer.MAX_VALUE / 2).lacking(), "for any slots");
        assertEquals(1, AlloyPlan.lacking(even(0, 0, 0), List.of(supply(0, 64, INGOT))));
        assertEquals(-1, AlloyPlan.lacking(even(0, 0, 0), List.of(supply(0, 1, INGOT), supply(1, 1, INGOT))));
    }

    @Test
    void aCastThatTakesMoreItemsThanSlotsIsMeltedInParts() {
        AlloyPlan.Mix block = new AlloyPlan.Mix(List.of(2, 2), 2, 9 * INGOT, List.of(0, 0), 0);
        AlloyPlan first = AlloyPlan.of(block, List.of(supply(0, 9, INGOT), supply(1, 9, INGOT)), 9);
        assertEquals(0, first.casts());
        assertEquals(-1, first.lacking());
        assertEquals(9, first.total(), "nine of the eighteen now");
    }

    /** Whatever the numbers, a plan's items cover its casts and one fewer of any kind would not. */
    @Test
    void aPlanNeverMeltsTooLittleOrTooMuch() {
        Random random = new Random(986);
        int[] perItem = {16, 40, 90, 144, 216, 250, 288, 360, 1296};
        for (int round = 0; round < 5000; round++) {
            List<Integer> ratio = List.of(1 + random.nextInt(250), 1 + random.nextInt(250), 1 + random.nextInt(250));
            List<Integer> held = List.of(random.nextInt(600), random.nextInt(600), random.nextInt(600));
            AlloyPlan.Mix mix = new AlloyPlan.Mix(ratio, 1 + random.nextInt(300), 16 << random.nextInt(7), held, random.nextInt(200));
            List<AlloyPlan.Supply> supplies = List.of(supply(0, random.nextInt(65), perItem[random.nextInt(perItem.length)]),
                    supply(1, random.nextInt(65), perItem[random.nextInt(perItem.length)]),
                    supply(2, random.nextInt(65), perItem[random.nextInt(perItem.length)]));
            int slots = 1 + random.nextInt(90);
            AlloyPlan plan = AlloyPlan.of(mix, supplies, slots);
            if (plan.lacking() >= 0 || plan.casts() == 0) {
                continue;
            }
            assertTrue(plan.total() <= slots && plan.casts() <= slots, plan + " in " + slots + " slots");
            assertTrue(casts(mix, supplies, plan.items(), -1) >= plan.casts(), plan + " is too little for " + mix);
            for (int kind = 0; kind < 3; kind++) {
                assertTrue(plan.items().get(kind) == 0 || casts(mix, supplies, plan.items(), kind) < plan.casts(),
                        plan + " melts too much of " + kind + " for " + mix);
            }
        }
    }

    /** The casts {@code items} are enough for, with one item less of the kind numbered {@code without}. */
    private static int casts(AlloyPlan.Mix mix, List<AlloyPlan.Supply> supplies, List<Integer> items, int without) {
        List<Integer> then = IntStream.range(0, 3)
                .mapToObj(kind -> mix.held().get(kind) + supplies.get(kind).perItem() * (items.get(kind) - (kind == without ? 1 : 0))).toList();
        return new AlloyPlan.Mix(mix.ratio(), mix.result(), mix.perCast(), then, mix.heldAlloy()).casts(Integer.MAX_VALUE);
    }

    @Test
    void anOrdersTargetReadsBackWithItsAlloy() {
        Identifier manyullyn = Identifier.fromNamespaceAndPath("forgeweave", "manyullyn");
        for (CastTarget target : List.of(new CastTarget(Items.CLOCK, false), CastTarget.BASIN, CastTarget.DEFAULT)) {
            CastTarget order = target.withAlloy(manyullyn);
            assertEquals(order, CastTarget.parse(order.key()));
            assertEquals(target, CastTarget.parse(target.key()));
        }
        assertEquals("minecraft:clock@forgeweave:manyullyn", new CastTarget(Items.CLOCK, false).withAlloy(manyullyn).key());
    }

    @Test
    void aBatchOfTwoMetalsSurvivesASave() {
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        CasterBatch batch = new CasterBatch(List.of(new CasterBatch.Part(new ItemStack(Items.RAW_GOLD), 200),
                new CasterBatch.Part(new ItemStack(Items.RAW_COPPER), 100)), CastTarget.BASIN, true);
        batch.advance(30);
        CasterBatch loaded = CasterBatch.load(TagValueInput.create(ProblemReporter.DISCARDING, registries, save(batch, registries)));
        assertEquals(List.of(200, 100), loaded.parts().stream().map(CasterBatch.Part::count).toList());
        assertTrue(loaded.parts().getLast().item().is(Items.RAW_COPPER));
        assertEquals(30, loaded.progress());
        assertEquals(CastTarget.BASIN, loaded.askedFor());
        assertTrue(!save(batch, registries).keySet().isEmpty()
                && !save(new CasterBatch(new ItemStack(Items.RAW_GOLD), 1, CastTarget.DEFAULT, false), registries).contains("more"),
                "a seared Caster's batch is saved as before");
    }

    private static CompoundTag save(CasterBatch batch, RegistryAccess registries) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        batch.save(output);
        return output.buildResult();
    }
}
