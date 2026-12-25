package dev.gkissel.forgeweave.caster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The Caster's queue and its batch size (issue #986), away from any world. */
class CasterInputTest {
    /** Any item will do as a cast here; the rack is what checks that. */
    private static final CastTarget GEAR = new CastTarget(Items.CLOCK, false);

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static CasterInput input() {
        return new CasterInput(() -> {});
    }

    private static ItemStack iron(int count) {
        return new ItemStack(Items.RAW_IRON, count);
    }

    @Test
    void aBatchFillsTheSlotsAndNoMore() {
        assertEquals(60, CasterBatch.size(576, 90, 0, 216, 144), "raw iron at 1.5x: 60 make 90 ingots");
        assertEquals(59, CasterBatch.size(576, 90, 72, 216, 144), "half an ingot left over stands in for part of one");
        assertEquals(5, CasterBatch.size(5, 90, 0, 216, 144), "no more than there is");
        assertEquals(90, CasterBatch.size(576, 90, 0, 16, 1296), "no more items than slots, however little they give");
        assertEquals(1, CasterBatch.size(3, 9, 500, 432, 16), "always at least one");
        assertEquals(1, CasterBatch.size(64, 576, Integer.MAX_VALUE, 1, 1), "even with more fluid than the casts take");
    }

    @Test
    void stacksRunInOrderOfArrivalAndOtherTargetsStayApart() {
        CasterInput input = input();
        input.insert(5, iron(10), GEAR, false);
        input.insert(2, iron(20), CastTarget.DEFAULT, false);
        input.insert(0, new ItemStack(Items.RAW_GOLD, 5), CastTarget.DEFAULT, false);
        assertEquals(List.of(5, 2, 0), input.queue());
        assertEquals(0, input.insert(5, iron(10), CastTarget.DEFAULT, false), "a default stack can't join an order");
        assertEquals(10, input.available(5));
        assertEquals(20, input.available(2));
    }

    /** A hopper refilling the first stack forever must not keep the order behind it waiting. */
    @Test
    void aStackThatKeepsBeingRefilledGoesToTheBack() {
        CasterInput input = input();
        input.insert(0, iron(64), CastTarget.DEFAULT, false);
        input.insert(1, iron(9), GEAR, false);
        for (int batch = 0; batch < 7; batch++) {
            assertEquals(0, input.queue().getFirst(), "what came first is still owed its turn");
            input.take(0, 9);
            input.insert(0, iron(9), CastTarget.DEFAULT, false);
        }
        input.take(0, 9);
        assertEquals(1, input.queue().getFirst(), "64 later the order goes first");
    }

    /** Vanilla slots grow a stack in place and report it afterwards. */
    @Test
    void aStackPutInByHandGetsTheDefaultTarget() {
        CasterInput input = input();
        input.insert(0, iron(1), GEAR, false);
        input.setItem(0, new ItemStack(Items.RAW_GOLD, 3));
        assertEquals(CastTarget.DEFAULT, input.target(0));
        input.setItem(0, ItemStack.EMPTY);
        input.insert(0, iron(2), GEAR, false);
        input.removeItem(0, 1);
        assertEquals(GEAR, input.target(0), "taking half of an order leaves it an order");
        assertEquals(1, input.available(0));
    }

    @Test
    void anOrderGoesInWholeOrNotAtAll() {
        CasterInput input = input();
        for (int slot = 0; slot < CasterInput.SLOTS - 1; slot++) {
            input.insert(slot, new ItemStack(Items.RAW_COPPER, 64), CastTarget.DEFAULT, false);
        }
        assertFalse(input.insertAll(List.of(iron(40), iron(40)), GEAR, false));
        assertEquals(0, input.countItem(Items.RAW_IRON));
        assertTrue(input.insertAll(List.of(iron(40), iron(24)), GEAR, true));
        assertEquals(0, input.countItem(Items.RAW_IRON), "simulated");
        assertTrue(input.insertAll(List.of(iron(40), iron(24)), GEAR, false));
        assertEquals(64, input.available(CasterInput.SLOTS - 1), "both lots share the last slot");
    }

    @Test
    void everythingSurvivesASave() {
        CasterInput input = input();
        input.insert(4, iron(10), GEAR, false);
        input.insert(1, iron(20), CastTarget.BASIN, false);
        CasterInput loaded = input();
        loaded.load(saved(input::save));
        assertEquals(List.of(4, 1), loaded.queue());
        assertEquals(GEAR, loaded.target(4));
        assertEquals(CastTarget.BASIN, loaded.target(1));

        CasterBatch batch = new CasterBatch(iron(1), 576, GEAR, true);
        batch.advance(123);
        CasterBatch again = CasterBatch.load(saved(batch::save));
        assertNotNull(again);
        assertEquals(576, again.count(), "more than a stack may hold");
        assertEquals(123, again.progress());
        assertTrue(again.isOrder());
        assertFalse(again.isMolten());
        batch.melt(9);
        batch.poured(9);
        assertTrue(CasterBatch.load(saved(batch::save)).isMolten());
    }

    @Test
    void theRackFindsACastWhereverItLies() {
        CastRack rack = new CastRack(() -> {});
        assertNull(rack.find(CastTarget.DEFAULT), "an empty slot can't cast");
        assertFalse(rack.setDefault(3), "or be marked");
        assertNotNull(rack.find(CastTarget.BASIN), "the basin is always there");
        rack.setItem(6, new ItemStack(Items.CLOCK));
        assertEquals(6, rack.find(GEAR).index());
        assertTrue(rack.setDefault(6));
        assertEquals(GEAR, rack.find(CastTarget.DEFAULT).target());
    }

    @Test
    void aTargetReadsBackFromItsName() {
        for (CastTarget target : List.of(CastTarget.DEFAULT, CastTarget.BASIN, GEAR)) {
            assertEquals(target, CastTarget.parse(target.key()));
        }
        assertEquals(CastTarget.DEFAULT, CastTarget.parse("some_mod:cast_that_is_gone"));
        assertEquals(CastTarget.DEFAULT, CastTarget.parse(""));
    }

    /** What {@code save} writes, ready to be read back. */
    private static ValueInput saved(Consumer<ValueOutput> save) {
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        save.accept(output);
        return TagValueInput.create(ProblemReporter.DISCARDING, registries, output.buildResult());
    }
}
