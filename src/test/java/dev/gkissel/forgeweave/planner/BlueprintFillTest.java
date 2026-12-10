package dev.gkissel.forgeweave.planner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Predicate;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Issue #1240's one-click assembly plan, with vanilla items standing in for parts: what is carried
 * goes to the slot that wants it, and a missing part is reported without planning any move.
 */
class BlueprintFillTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void carriedPartsGoToTheSlotsThatWantThem() {
        List<ItemStack> inventory = List.of(ItemStack.EMPTY, stack(Items.STICK, 1), stack(Items.IRON_INGOT, 1),
                stack(Items.STRING, 1));

        BlueprintFill fill = BlueprintFill.plan(wants(Items.IRON_INGOT, Items.STRING, Items.STICK),
                List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY), inventory);

        assertTrue(fill.complete());
        assertEquals(List.of(new BlueprintFill.Move(2, 0), new BlueprintFill.Move(3, 1), new BlueprintFill.Move(1, 2)),
                fill.moves());
        assertEquals(List.of(), fill.clear());
    }

    @Test
    void aMissingPartIsReportedAndNothingIsPlannedForIt() {
        List<ItemStack> inventory = List.of(stack(Items.IRON_INGOT, 1), stack(Items.STICK, 1));

        BlueprintFill fill = BlueprintFill.plan(wants(Items.IRON_INGOT, Items.STRING, Items.STICK),
                List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY), inventory);

        assertFalse(fill.complete());
        assertEquals(List.of(1), fill.missing());
    }

    @Test
    void aPartAlreadyInPlaceStaysAndAWrongOneIsHandedBack() {
        List<ItemStack> station = List.of(stack(Items.IRON_INGOT, 1), stack(Items.DIRT, 1));

        BlueprintFill fill = BlueprintFill.plan(wants(Items.IRON_INGOT, Items.STICK), station,
                List.of(stack(Items.STICK, 1)));

        assertTrue(fill.complete());
        assertEquals(List.of(new BlueprintFill.Move(0, 1)), fill.moves());
        assertEquals(List.of(1), fill.clear());
    }

    @Test
    void oneStackCoversSeveralSlotsOnlyAsFarAsItsCountGoes() {
        List<Predicate<ItemStack>> fourBlades = wants(Items.FLINT, Items.FLINT, Items.FLINT, Items.FLINT);
        List<ItemStack> empty = List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);

        assertTrue(BlueprintFill.plan(fourBlades, empty, List.of(stack(Items.FLINT, 4))).complete());
        assertEquals(List.of(3), BlueprintFill.plan(fourBlades, empty, List.of(stack(Items.FLINT, 3))).missing());
    }

    private static List<Predicate<ItemStack>> wants(Item... items) {
        return java.util.Arrays.stream(items).<Predicate<ItemStack>>map(item -> stack -> stack.is(item)).toList();
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }
}
