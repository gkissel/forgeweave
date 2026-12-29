package dev.gkissel.forgeweave.trait;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.material.ShippedMaterials;

/**
 * A shield gives the traits a material gives worn armor. So when a material without an armor list gets one,
 * its shields change too, and a trait that works only in the blocking hand goes missing. {@code traits.shield}
 * is for those.
 */
class ShieldTraitScopeTest {

    /** What got an armor list on 2026-12-29. Their shields gave the general traits until then. */
    private static final List<String> NEW_ARMOR_LISTS = List.of("flint", "basalt", "livingrock", "netherrack", "firewood",
            "magmaslime", "prismarine", "endstone", "slime", "blueslime", "sponge", "graphite", "star_shard", "experience",
            "elementarium_vanadium", "elementarium_chromium", "elementarium_molybdenum", "elementarium_hafnium",
            "elementarium_tantalum");

    private static HolderLookup.Provider registries;
    /** The ones in data files too. */
    private static Map<ResourceLocation, Trait> traits;

    @BeforeAll
    static void loadShippedMaterials() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = ShippedMaterials.registries();
        traits = TraitReachabilityTest.allTraits();
    }

    private static Material material(String name) {
        return MaterialDisplay.lookup(registries, id(name)).orElseThrow();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("forgeweave", path);
    }

    /** A shield hits and mines nothing, so of the tool traits only those that answer a blow on the holder count. */
    private static boolean worksOnAShield(ResourceLocation id) {
        Trait trait = traits.get(id);
        assertNotNull(trait, id + " has no implementation");
        if (TraitSides.of(id, trait).contains(TraitSides.Side.ARMOR)) {
            return true;
        }
        List<CombatSeam> seams = new ArrayList<>();
        trait.combatSeams(seams::add);
        return seams.stream().anyMatch(seam -> TraitSides.overridden(seam, CombatSeam.class).contains("incomingHit"));
    }

    @Test
    void noShieldLostATraitToANewArmorList() {
        List<String> lost = new ArrayList<>();
        int kept = 0;
        for (String name : NEW_ARMOR_LISTS) {
            Material.Traits now = material(name).traits();
            assertFalse(now.armor().isEmpty(), name + " has no armor list, so it doesn't belong here");
            for (ResourceLocation before : now.general()) {
                if (worksOnAShield(before)) {
                    kept++;
                    if (!now.forShield().contains(before)) {
                        lost.add(name + " lost " + before.getPath());
                    }
                }
            }
        }
        assertEquals(List.of(), lost, "name the trait in traits.shield, or in traits.armor if it works worn too");
        assertEquals(3, kept, "magma slime's Flammable and both slimes' Ecological");
    }

    @Test
    void aShieldListIsForShieldsOnly() {
        Material.Traits magma = material("magmaslime").traits();
        assertEquals(List.of(id("flammable"), id("fire_protection")), magma.forShield());
        assertEquals(List.of(id("fire_protection")), magma.forPart(PartItem.Kind.PLATING), "worn, Flammable does nothing");
        assertEquals(magma.armor(), magma.forPart(PartItem.Kind.MAILLE));
        assertEquals(List.of(id("flammable")), magma.forPart(PartItem.Kind.HANDLE));

        Material.Traits cobalt = material("cobalt").traits();
        assertEquals(cobalt.armor(), cobalt.forShield(), "without a list a shield gives the armor traits");
        Material.Traits stone = material("stone").traits();
        assertEquals(stone.general(), stone.forShield(), "and the general ones when there is no armor list either");
    }

    /** The list survives the trip to the client, and a material without one writes none. */
    @Test
    void theListIsWrittenOnlyWhereThereIsOne() {
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE,
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        Set<String> written = new TreeSet<>();
        registries.lookupOrThrow(Material.REGISTRY).listElements().forEach(holder -> {
            var json = Material.CODEC.encodeStart(ops, holder.value()).getOrThrow();
            if (json.getAsJsonObject().getAsJsonObject("traits").has("shield")) {
                written.add(holder.key().location().getPath());
            }
            assertEquals(holder.value().traits(), Material.CODEC.parse(ops, json).getOrThrow().traits());
        });
        assertEquals(Set.of("magmaslime"), written);
    }
}
