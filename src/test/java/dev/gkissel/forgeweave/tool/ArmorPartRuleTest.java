package dev.gkissel.forgeweave.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.ShippedMaterials;

/**
 * Issue #1481's rule for armor made of more than one material: the maille has toughness and knockback
 * resistance, the large plate has the extra 40% of armor, and a part worse than the plating takes away
 * a quarter of the difference. Also what armor from before the rule keeps.
 */
class ArmorPartRuleTest {

    private static final float EPSILON = 1.0e-5F;
    private static HolderLookup.Provider registries;
    private static List<Holder.Reference<Material>> all;

    @BeforeAll
    static void loadShippedMaterials() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = ShippedMaterials.registries();
        all = registries.lookupOrThrow(Material.REGISTRY).listElements().toList();
    }

    private static Material material(String name) {
        return registries.lookupOrThrow(Material.REGISTRY).getOrThrow(ResourceKey.create(Material.REGISTRY,
                ResourceLocation.fromNamespaceAndPath("forgeweave", name))).value();
    }

    private static List<Material> materials(String... names) {
        return Arrays.stream(names).map(ArmorPartRuleTest::material).toList();
    }

    private static ArmorStats build(ToolConstants.Entry entry, List<Material> parts) {
        return ArmorStats.of(entry, parts).orElseThrow();
    }

    /** What the plating alone gave every piece before the rule. */
    private static ArmorStats platingAlone(ToolConstants.Entry entry, Material plating) {
        Material.PlatingPiece piece = ArmorStats.pieceOrNothing(entry, plating);
        return new ArmorStats(ToolConstants.isHeavy(entry.id()) ? piece.armor() * 1.4F : piece.armor(),
                piece.toughness(), piece.knockbackResistance(), piece.durability());
    }

    /** Armor, toughness and knockback resistance of a whole set, as the issue's document gives them. */
    private static void assertSet(float armor, float toughness, float knockbackResistance, String... names) {
        float[] sum = new float[3];
        for (ToolConstants.Entry entry : names.length == 3 ? ToolConstants.HEAVY_ARMOR : ToolConstants.ARMOR) {
            ArmorStats stats = build(entry, materials(names));
            sum[0] += stats.armor();
            sum[1] += stats.toughness();
            sum[2] += stats.knockbackResistance();
        }
        String set = String.join(" + ", names);
        assertEquals(armor, sum[0], 1.0e-3F, set + ": armor");
        assertEquals(toughness, sum[1], 1.0e-3F, set + ": toughness");
        assertEquals(knockbackResistance, sum[2], 1.0e-3F, set + ": knockback resistance");
    }

    @Test
    void aBetterPartCountsInFullAndAWorseOneTakesAQuarterOfTheDifference() {
        assertEquals(3.0F, ArmorStats.weigh(0.0F, 3.0F));
        assertEquals(3.0F, ArmorStats.weigh(3.0F, 3.0F));
        assertEquals(2.25F, ArmorStats.weigh(3.0F, 0.0F));
        assertEquals(2.75F, ArmorStats.weigh(3.0F, 2.0F));
    }

    @Test
    void theMailleDecidesToughnessAndKnockbackResistance() {
        assertSet(20.0F, 9.0F, 0.3F, "netherite", "copper");
        assertSet(10.0F, 12.0F, 0.4F, "copper", "netherite");
        assertSet(15.0F, 8.0F, 0.2F, "iron", "cobalt");
        assertSet(20.0F, 8.0F, 0.15F, "cobalt", "steel");
        // Cactus makes no plating, so it has neither number.
        assertSet(20.0F, 9.0F, 0.15F, "manyullyn", "cactus");
    }

    @Test
    void theLargePlateDecidesTheExtraArmorOfAHeavyPiece() {
        assertSet(27.0F, 12.0F, 0.4F, "netherite", "netherite", "copper");
        assertSet(18.0F, 0.0F, 0.0F, "copper", "copper", "netherite");
        assertSet(26.0F, 12.0F, 0.2F, "manyullyn", "manyullyn", "wood");
        assertSet(27.0F, 9.0F, 0.3F, "netherite", "copper", "copper");
    }

    @Test
    void thePlatingAloneDecidesDurability() {
        for (ToolConstants.Entry entry : ToolConstants.HEAVY_ARMOR) {
            assertEquals(ArmorStats.pieceOrNothing(entry, material("copper")).durability(),
                    build(entry, materials("copper", "netherite", "netherite")).durability(), entry.id());
        }
    }

    /** The promise of the rule: nothing changes, to the last bit, for a set of one material. */
    @Test
    void aSetOfOneMaterialIsWhatItHasAlwaysBeen() {
        int checked = 0;
        for (Holder.Reference<Material> holder : all) {
            Material material = holder.value();
            if (material.plating().isEmpty()) {
                continue;
            }
            for (ToolConstants.Entry entry : pieces()) {
                List<Material> parts = entry.parts().stream().map(slot -> material).toList();
                String what = holder.key().location().getPath() + " " + entry.id();
                ArmorStats old = platingAlone(entry, material);
                assertEquals(old.keeping(ArmorStats.Kept.NOTHING), build(entry, parts), what);
                assertEquals(ArmorStats.Kept.NOTHING, ArmorStats.keptFromBefore(entry, parts), what);
                checked++;
            }
        }
        assertTrue(checked > 190 * 8, "non-vacuity: " + checked);
    }

    /** Every mix the mod can build, on the largest light and heavy piece: the kept bonus covers every loss and only that. */
    @Test
    void noOldPieceLosesAndNoneKeepsMoreThanItLost() {
        List<String> wrong = new ArrayList<>();
        int losing = 0;
        List<Material> mailles = all.stream().map(Holder.Reference::value).filter(Material::maille).toList();
        List<Material> plates = List.of(material("wood"), material("copper"), material("cobalt"), material("truesteel"));
        for (Holder.Reference<Material> plating : all) {
            if (plating.value().plating().isEmpty()) {
                continue;
            }
            for (Material maille : mailles) {
                for (Material plate : plates) {
                    for (ToolConstants.Entry entry : List.of(ToolConstants.CHESTPLATE, ToolConstants.HEAVY_CHESTPLATE)) {
                        List<Material> parts = entry.parts().size() == 2 ? List.of(plating.value(), maille)
                                : List.of(plating.value(), maille, plate);
                        ArmorStats old = platingAlone(entry, plating.value());
                        ArmorStats now = build(entry, parts);
                        ArmorStats kept = now.keeping(ArmorStats.keptFromBefore(entry, parts));
                        losing += kept.kept().orElseThrow().equals(ArmorStats.Kept.NOTHING) ? 0 : 1;
                        if (differs(kept.armor(), Math.max(old.armor(), now.armor()))
                                || differs(kept.toughness(), Math.max(old.toughness(), now.toughness()))
                                || differs(kept.knockbackResistance(), Math.max(old.knockbackResistance(), now.knockbackResistance()))
                                || kept.durability() != old.durability()) {
                            wrong.add(plating.key().location().getPath() + " " + entry.id() + ": " + old + " -> " + kept);
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), wrong.stream().limit(10).toList());
        assertTrue(losing > 1000, "non-vacuity: only " + losing + " pieces keep a bonus");
    }

    private static boolean differs(float a, float b) {
        return Math.abs(a - b) > EPSILON;
    }

    private static List<ToolConstants.Entry> pieces() {
        List<ToolConstants.Entry> pieces = new ArrayList<>(ToolConstants.ARMOR);
        pieces.addAll(ToolConstants.HEAVY_ARMOR);
        return pieces;
    }

    /** What tells an old piece from a new one has to survive a save and the trip to the client. */
    @Test
    void theKeptBonusSurvivesSavingAndSyncing() {
        ArmorStats plain = build(ToolConstants.CHESTPLATE, materials("netherite", "copper"));
        ArmorStats kept = plain.keeping(ArmorStats.keptFromBefore(ToolConstants.CHESTPLATE, materials("netherite", "copper")));
        ArmorStats old = new ArmorStats(8.0F, 3.0F, 0.1F, 592);
        assertEquals(0.75F, kept.kept().orElseThrow().toughness(), EPSILON);
        for (ArmorStats stats : List.of(plain, kept, old)) {
            assertEquals(stats, ArmorStats.CODEC.parse(JsonOps.INSTANCE,
                    ArmorStats.CODEC.encodeStart(JsonOps.INSTANCE, stats).getOrThrow()).getOrThrow());
            ByteBuf buffer = Unpooled.buffer();
            ArmorStats.STREAM_CODEC.encode(buffer, stats);
            assertEquals(stats, ArmorStats.STREAM_CODEC.decode(buffer));
        }
        assertEquals(Optional.empty(), ArmorStats.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{\"armor\":8.0,\"toughness\":3.0,\"knockback_resistance\":0.1,\"durability\":592}")).getOrThrow().kept(),
                "a save from before the rule has no kept block");
        assertEquals(Optional.of(ArmorStats.Kept.NOTHING), plain.kept(), "a new piece says it keeps nothing");
    }
}
