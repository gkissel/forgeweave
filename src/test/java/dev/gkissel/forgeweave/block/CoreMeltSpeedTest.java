package dev.gkissel.forgeweave.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.material.Fluids;

import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.jei.MeltingDisplay;

/** #986: the shipped {@code coreMeltSpeed} list and the line both recipe viewers read it into. */
class CoreMeltSpeedTest {

    @Test
    void eachTierHasItsShippedSpeed() {
        assertEquals(List.of(1.0D, 1.25D, 1.5D, 2.0D),
                Arrays.stream(SmelteryCore.values()).map(SmelteryCore::meltSpeed).toList());
    }

    @Test
    void theOreTooltipQuotesTheConfiguredSpeeds() {
        TranslatableContents note = (TranslatableContents) display(true).coreSpeedNote().orElseThrow().getContents();
        assertEquals(List.of("1", "1.25", "1.5", "2"), Arrays.asList(note.getArgs()));
        assertTrue(display(false).coreSpeedNote().isEmpty(), "a recipe with no yield line gets no speed line");
    }

    private static MeltingDisplay display(boolean ore) {
        return new MeltingDisplay(List.of(), Fluids.LAVA, 144, 1000, ore, false, List.of());
    }
}
