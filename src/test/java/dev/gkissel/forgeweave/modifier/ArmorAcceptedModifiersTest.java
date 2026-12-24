package dev.gkissel.forgeweave.modifier;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ForgeweaveItems;

/** Which of Forgeweave's own modifiers the Tool Station puts on a worn armor piece, all of them named. */
class ArmorAcceptedModifiersTest {

    private static final Set<String> EVERY_PIECE = Set.of("diamond", "emerald", "netherite", "reinforced", "mending_moss",
            "soulbound", "extra_slot", "knowledge_of_the_ages", "melee_protection", "fire_protection",
            "blast_protection", "projectile_protection", "magic_protection", "knockback_resistance", "thorns",
            "socketed", "surgebound", "rayward");

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** A modifier added later lands here until someone decides whether it does anything on worn armor. */
    @Test
    void armorTakesTheModifiersThatDoSomethingOnIt() {
        assertEquals(with("goggles"), accepted(new ItemStack(ForgeweaveItems.ARMOR_HELMET.get())));
        assertEquals(with("elytra_flight", "creative_flight"), accepted(new ItemStack(ForgeweaveItems.ARMOR_CHESTPLATE.get())));
        assertEquals(with(), accepted(new ItemStack(ForgeweaveItems.ARMOR_BOOTS.get())));
    }

    private static Set<String> with(String... slotOnly) {
        Set<String> names = new TreeSet<>(EVERY_PIECE);
        names.addAll(Set.of(slotOnly));
        return names;
    }

    private static Set<String> accepted(ItemStack piece) {
        return ForgeweaveModifiers.ids().stream()
                .filter(id -> ModifierApplication.acceptsToolShape(null, ForgeweaveModifiers.get(id), piece))
                .map(ResourceLocation::getPath)
                .collect(Collectors.toCollection(TreeSet::new));
    }
}
