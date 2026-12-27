package dev.gkissel.forgeweave.trait;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.api.trait.Trait;

/** The screens ask {@link TraitSides} about every trait they show, so it reads the hooks of a trait once. */
class TraitSidesTest {

    /** Counts the reads: {@link TraitSides#byHooks} calls {@link #combatSeams} each time it runs. */
    private static final class Counted implements Trait {
        private int reads;

        @Override
        public void combatSeams(Consumer<CombatSeam> out) {
            reads++;
        }

        @Override
        public boolean grantsSilkTouch() {
            return true;
        }
    }

    @Test
    void theHooksOfATraitAreReadOncePerInstance() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("example", "counted");
        Counted first = new Counted();
        for (int i = 0; i < 3; i++) {
            assertEquals(TraitSides.TOOL, TraitSides.of(id, first));
        }
        assertEquals(1, first.reads);

        // A datapack reload puts a new instance under the same id.
        Counted reloaded = new Counted();
        assertEquals(TraitSides.TOOL, TraitSides.of(id, reloaded));
        assertEquals(1, reloaded.reads);
    }
}
