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

/** Issue #1261: which of Forgeweave's own modifiers the Tool Station puts on a shield, all of them named. */
class ShieldModifiersTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /**
     * A modifier added later lands here until someone decides whether it does anything on an item that
     * neither swings nor digs. The embossments and fortifications are generated per material and go
     * through their own recipes.
     */
    @Test
    void aShieldTakesTheModifiersThatDoSomethingOnIt() {
        ItemStack shield = new ItemStack(ForgeweaveItems.TOOL_SHIELD.get());
        Set<String> accepted = ForgeweaveModifiers.ids().stream()
                .filter(id -> ModifierApplication.acceptsToolShape(null, ForgeweaveModifiers.get(id), shield))
                .map(ResourceLocation::getPath)
                .collect(Collectors.toCollection(TreeSet::new));

        assertEquals(new TreeSet<>(Set.of(
                "diamond", "emerald", "netherite", "reinforced", "mending_moss", "soulbound", "extra_slot",
                "melee_protection", "fire_protection", "blast_protection", "projectile_protection", "magic_protection",
                "thorns", "surgebound")), accepted);
    }
}
