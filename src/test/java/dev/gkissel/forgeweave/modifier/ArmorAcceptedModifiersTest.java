package dev.gkissel.forgeweave.modifier;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ForgeweaveItems;

/** Which of Forgeweave's own modifiers the Tool Station puts on a worn armor piece, all of them named. */
class ArmorAcceptedModifiersTest {

    private static final Set<String> EVERY_PIECE = Set.of("diamond", "emerald", "netherite", "reinforced", "mending_moss",
            "soulbound", "extra_slot", "knowledge_of_the_ages", "melee_protection", "fire_protection",
            "blast_protection", "projectile_protection", "magic_protection", "knockback_resistance", "thorns",
            "socketed", "surgebound", "rayward", "plated", "toughened", "vital", "gilded");

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** A modifier added later lands here until someone decides whether it does anything on worn armor. */
    @Test
    void armorTakesTheModifiersThatDoSomethingOnIt() {
        assertAccepted(with("goggles", "deep_breath", "guarded_gaze", "night_vision"),
                ForgeweaveItems.ARMOR_HELMET, ForgeweaveItems.ARMOR_HEAVY_HELMET);
        assertAccepted(with("elytra_flight", "creative_flight", "buoyant", "deft", "hushed", "double_jump", "slow_glide"),
                ForgeweaveItems.ARMOR_CHESTPLATE, ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE);
        assertAccepted(with("swift", "springy"), ForgeweaveItems.ARMOR_LEGGINGS, ForgeweaveItems.ARMOR_HEAVY_LEGGINGS);
        assertAccepted(with("high_step", "soft_landing", "tidewalker", "water_walking"),
                ForgeweaveItems.ARMOR_BOOTS, ForgeweaveItems.ARMOR_HEAVY_BOOTS);
    }

    @SafeVarargs
    private static void assertAccepted(Set<String> expected, Supplier<? extends Item>... pieces) {
        for (Supplier<? extends Item> piece : pieces) {
            assertEquals(expected, accepted(new ItemStack(piece.get())), piece.get().toString());
        }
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
