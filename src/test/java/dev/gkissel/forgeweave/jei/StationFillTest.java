package dev.gkissel.forgeweave.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What the fill buttons of JEI and EMI check before they clear the Tool Station's slots. */
class StationFillTest {
    private static final ItemStack NONE = ItemStack.EMPTY;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void whatTheStationHoldsHasToFitInTheInventory() {
        List<ItemStack> loaded = List.of(stack(Items.DIAMOND, 3), stack(Items.EMERALD, 1), NONE, NONE, NONE);
        List<ItemStack> wanted = List.of(stack(Items.REDSTONE, 50), NONE, NONE, NONE, NONE);

        assertFalse(StationFill.hasRoom(fullExcept(stack(Items.REDSTONE, 64)), loaded, wanted), "no slot is free");
        assertFalse(StationFill.hasRoom(fullExcept(stack(Items.REDSTONE, 64), NONE), loaded, wanted), "one slot for two items");
        assertTrue(StationFill.hasRoom(fullExcept(stack(Items.REDSTONE, 64), NONE, NONE), loaded, wanted));
        assertTrue(StationFill.hasRoom(fullExcept(stack(Items.REDSTONE, 64), stack(Items.DIAMOND, 61), NONE), loaded, wanted),
                "the diamonds go on the stack there is");
        assertFalse(StationFill.hasRoom(fullExcept(stack(Items.REDSTONE, 64), stack(Items.DIAMOND, 62), NONE), loaded, wanted));
        assertTrue(StationFill.hasRoom(fullExcept(stack(Items.REDSTONE, 50), NONE), loaded, wanted),
                "the redstone goes into the station and leaves its slot free");
    }

    @Test
    void loadingTheSameAgainWorksWithAFullInventory() {
        List<ItemStack> loaded = List.of(stack(Items.REDSTONE, 50), NONE, NONE, NONE, NONE);

        assertTrue(StationFill.hasRoom(fullExcept(), loaded, List.of(stack(Items.REDSTONE, 50))));
        assertTrue(StationFill.hasRoom(fullExcept(stack(Items.REDSTONE, 64)), loaded, List.of(stack(Items.REDSTONE, 50))));
        assertTrue(StationFill.hasRoom(fullExcept(), List.of(NONE, NONE), List.of(stack(Items.REDSTONE, 50))), "nothing to put back");
    }

    /** EMI does not count what is loaded once another item is in the way, and then loads from nothing. */
    @Test
    void anotherItemInTheStationDoesNotStopTheFill() {
        List<ItemStack> haste = List.of(stack(Items.REDSTONE, 50), NONE);

        assertEquals(1, StationFill.roomForMore(haste, List.of(NONE, NONE)));
        assertEquals(0, StationFill.roomForMore(haste, List.of(stack(Items.REDSTONE, 50), NONE)), "a second 50 is over a stack");
        assertEquals(1, StationFill.roomForMore(haste, List.of(stack(Items.REDSTONE, 50), stack(Items.DIAMOND, 1))));
        assertEquals(1, StationFill.roomForMore(haste, List.of(stack(Items.DIAMOND, 1), NONE)));
        assertEquals(3, StationFill.roomForMore(List.of(stack(Items.POINTED_DRIPSTONE, 16)), List.of(stack(Items.POINTED_DRIPSTONE, 20))));
    }

    /** A player's 36 slots, full of cobblestone apart from {@code first}. */
    private static List<ItemStack> fullExcept(ItemStack... first) {
        List<ItemStack> slots = new ArrayList<>(Collections.nCopies(36, stack(Items.COBBLESTONE, 64)));
        for (int i = 0; i < first.length; i++) {
            slots.set(i, first[i]);
        }
        return slots;
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }
}
