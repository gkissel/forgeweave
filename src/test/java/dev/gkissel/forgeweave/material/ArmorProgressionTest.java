package dev.gkissel.forgeweave.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;

import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The armor ladder, pinned as an order instead of as numbers: a full set is worth at least vanilla's
 * set of its stage, and Forgeweave's own sets never beat vanilla's set of the next one. A set's worth
 * is the share of a blow it lets through, averaged over blows of 5, 10, 20 and 40 under vanilla's
 * formula. Traits and modifiers come on top and are left out on purpose.
 */
class ArmorProgressionTest {

    private static final float[] BLOWS = {5.0F, 10.0F, 20.0F, 40.0F};
    private static final float EPSILON = 1.0e-4F;
    /** Vanilla's cap on the armor attribute. */
    private static final float ARMOR_CAP = 30.0F;

    /**
     * What a player has before the first cow: planks, bamboo, paper, and a sponge that soaks up more than it
     * stops. They stay under vanilla leather, and so under every metal that has to be cast.
     */
    private static final Set<String> BEFORE_LEATHER =
            Set.of("wood", "bamboo", "paper", "sponge", "livingwood", "dreamwood", "magical_wood");
    /**
     * Own materials on the diamond or netherite rung that a player reaches before diamonds: a gem off
     * the Part Builder, obsidian, or a smeltery load of copper and amethyst. They have to beat iron and
     * stay behind diamond. Endstone comes later, but it is dug up by the stack and costs nothing.
     */
    private static final Set<String> BEFORE_DIAMOND =
            Set.of("amethyst", "emerald", "nahuatl", "amethyst_bronze", "obsidian", "endstone");
    /**
     * Iron rung, but behind iron: the brick the first smeltery is built from, and a bone that wither
     * skeletons drop.
     */
    private static final Set<String> BEFORE_IRON = Set.of("seared_stone", "necrotic_bone");

    /** The two deepest alloys, and the atomic alloy, which has to keep up with Mekanism's own late armor. */
    private static final Set<String> PAST_THE_CAP = Set.of("hollowsteel", "truesteel", "atomic_matter_alloy");

    private static Map<String, Material> own;
    private static Map<String, Material> compat;

    private record Worn(float armor, float toughness) {

        /**
         * {@code CombatRules#getDamageAfterAbsorb} written out: Apothic Attributes is on the test classpath
         * and replaces that method with a formula of its own.
         */
        float taken() {
            float capped = Math.min(ARMOR_CAP, armor);
            float sum = 0.0F;
            for (float blow : BLOWS) {
                sum += 1.0F - Math.clamp(capped - blow / (2.0F + toughness / 4.0F), capped * 0.2F, 20.0F) / 25.0F;
            }
            return sum / BLOWS.length;
        }
    }

    @BeforeAll
    static void loadShippedMaterials() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        RegistryOps<JsonElement> ops =
                RegistryOps.create(JsonOps.INSTANCE, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        Path root = Path.of("").toAbsolutePath();
        while (!Files.exists(root.resolve("settings.gradle"))) {
            root = root.getParent();
        }
        own = new TreeMap<>();
        compat = new TreeMap<>();
        try (Stream<Path> files = Files.list(root.resolve("src/main/resources/data/forgeweave/forgeweave/material"))) {
            for (Path file : files.toList()) {
                JsonElement json = JsonParser.parseString(Files.readString(file));
                Material material = Material.CODEC.parse(ops, json).getOrThrow();
                if (material.plating().isPresent()) {
                    boolean conditional = json.getAsJsonObject().has("neoforge:conditions");
                    (conditional ? compat : own).put(file.getFileName().toString().replace(".json", ""), material);
                }
            }
        }
        assertTrue(own.size() > 40 && compat.size() > 100, "non-vacuity: " + own.size() + " and " + compat.size());
    }

    private static Worn set(Material material, List<ToolConstants.Entry> pieces) {
        return mix(pieces, material, material, material);
    }

    /** A set of {@code parts}, in slot order. A light piece has no use for the third. */
    private static Worn mix(List<ToolConstants.Entry> pieces, Material... parts) {
        float armor = 0.0F;
        float toughness = 0.0F;
        for (ToolConstants.Entry piece : pieces) {
            ArmorStats stats = ArmorStats.of(piece, List.of(parts).subList(0, piece.parts().size())).orElseThrow();
            armor += stats.armor();
            toughness += stats.toughness();
        }
        return new Worn(armor, toughness);
    }

    private static Worn light(Material material) {
        return set(material, ToolConstants.ARMOR);
    }

    private static Worn vanilla(Holder<ArmorMaterial> material) {
        int armor = Stream.of(ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS)
                .mapToInt(type -> material.value().getDefense(type)).sum();
        return new Worn(armor, material.value().toughness() * 4);
    }

    private static int rung(Material material) {
        return ForgeweaveModifiers.tierIndexOf(material.incorrectForTool());
    }

    /**
     * The vanilla set a material has to match, or null for one below them all. Rungs: wooden, stone, iron,
     * diamond, netherite, then Forgeweave's three.
     */
    private static Holder<ArmorMaterial> floor(String name, Material material, boolean shipsAlone) {
        if (BEFORE_LEATHER.contains(name)) {
            return null;
        }
        if (BEFORE_IRON.contains(name)) {
            return ArmorMaterials.CHAIN;
        }
        if (BEFORE_DIAMOND.contains(name)) {
            return ArmorMaterials.IRON;
        }
        return switch (rung(material)) {
            case 0, 1 -> ArmorMaterials.LEATHER;
            case 2 -> ArmorMaterials.IRON;
            // A partner mod's diamond-rung gem can cost redstone or coal, so it only has to beat iron.
            case 3 -> shipsAlone ? ArmorMaterials.DIAMOND : ArmorMaterials.IRON;
            // Cobalt's rung is mined with a diamond tool, before the netherite upgrade.
            case 4 -> name.equals("netherite") ? ArmorMaterials.NETHERITE : ArmorMaterials.DIAMOND;
            default -> ArmorMaterials.NETHERITE;
        };
    }

    @Test
    void everySetIsWorthAtLeastVanillasSetOfItsStage() {
        List<String> weak = new ArrayList<>();
        own.forEach((name, material) -> check(weak, name, material, floor(name, material, true)));
        compat.forEach((name, material) -> check(weak, name, material, floor(name, material, false)));
        assertEquals(List.of(), weak);
    }

    private static void check(List<String> weak, String name, Material material, Holder<ArmorMaterial> floor) {
        if (floor != null && light(material).taken() > vanilla(floor).taken() + EPSILON) {
            weak.add(name + " lets " + light(material).taken() + " through, vanilla's set " + vanilla(floor).taken());
        }
    }

    /** Vanilla's set of the stage after {@code name}'s, or null past netherite. */
    private static Holder<ArmorMaterial> nextStage(String name, Material material) {
        if (BEFORE_LEATHER.contains(name)) {
            return ArmorMaterials.LEATHER;
        }
        if (BEFORE_IRON.contains(name)) {
            return ArmorMaterials.IRON;
        }
        if (BEFORE_DIAMOND.contains(name)) {
            return ArmorMaterials.DIAMOND;
        }
        return switch (rung(material)) {
            case 0, 1 -> ArmorMaterials.IRON;
            case 2 -> ArmorMaterials.DIAMOND;
            case 3, 4 -> ArmorMaterials.NETHERITE;
            default -> null;
        };
    }

    @Test
    void noOwnSetBeatsVanillasSetOfTheNextStage() {
        List<String> skips = new ArrayList<>();
        own.forEach((name, material) -> {
            Holder<ArmorMaterial> next = nextStage(name, material);
            if (next != null && light(material).taken() < vanilla(next).taken() - EPSILON) {
                skips.add(name);
            }
        });
        assertEquals(List.of(), skips);
    }

    /** Wood is for whoever has nothing else: leather and every cast metal, mods' included, protect more. */
    @Test
    void whatComesBeforeLeatherStaysUnderLeatherAndEveryCastMetal() {
        Map<String, Material> all = new TreeMap<>(own);
        all.putAll(compat);
        List<String> tooGood = new ArrayList<>();
        for (String name : BEFORE_LEATHER) {
            float taken = light(all.get(name)).taken();
            if (taken <= vanilla(ArmorMaterials.LEATHER).taken() + EPSILON) {
                tooGood.add(name + " and vanilla leather");
            }
            all.forEach((metal, material) -> {
                if (material.castOnly() && taken <= light(material).taken() + EPSILON) {
                    tooGood.add(name + " and " + metal);
                }
            });
        }
        assertEquals(List.of(), tooGood);
    }

    /** Issue #1481 gave the maille and the large plate numbers of their own, and mixing must not skip a stage either. */
    @Test
    void noMixOfOneStageBeatsVanillasSetOfTheNext() {
        List<String> skips = new ArrayList<>();
        int[] mixes = {0};
        own.forEach((plating, material) -> own.forEach((maille, other) -> {
            Holder<ArmorMaterial> next = nextStage(plating, material);
            if (next == null || next != nextStage(maille, other)) {
                return;
            }
            mixes[0]++;
            if (mix(ToolConstants.ARMOR, material, other).taken() < vanilla(next).taken() - EPSILON) {
                skips.add(plating + " + " + maille);
            }
        }));
        assertEquals(List.of(), skips);
        assertTrue(mixes[0] > 200, "non-vacuity: " + mixes[0]);
    }

    /** Only a set with one of the deepest alloys in it goes past vanilla's armor cap, mixed or not. */
    @Test
    void noHeavyMixWastesArmorWithoutADeepAlloy() {
        List<String> past = new ArrayList<>();
        own.forEach((plating, material) -> own.forEach((plate, other) -> {
            if (!PAST_THE_CAP.contains(plating) && !PAST_THE_CAP.contains(plate)
                    && mix(ToolConstants.HEAVY_ARMOR, material, material, other).armor() > ARMOR_CAP + EPSILON) {
                past.add(plating + " + " + plate);
            }
        }));
        assertEquals(List.of(), past);
    }

    /** Past netherite the mod climbs its own rungs, and the two deepest alloys end the climb. */
    @Test
    void theOwnLadderKeepsClimbingPastNetherite() {
        List<List<String>> steps = List.of(List.of("cobalt"), List.of("netherite", "hardcinder"),
                List.of("hollowstone", "mendstone", "warspar"), List.of("resonite", "glowveil", "stormalloy"),
                List.of("sunsteel"), List.of("hollowsteel", "truesteel"));
        for (int i = 1; i < steps.size(); i++) {
            for (String lower : steps.get(i - 1)) {
                for (String higher : steps.get(i)) {
                    assertTrue(light(own.get(higher)).taken() < light(own.get(lower)).taken() - EPSILON,
                            higher + " must beat " + lower);
                }
            }
        }
    }

    /**
     * The heavy set buys armor with speed. Only the deepest alloys go past vanilla's cap of 30, where
     * {@code combat.ArmorOverflow} takes over, and an iron heavy set still loses to a light diamond one.
     */
    @Test
    void heavyPaysWithoutWastingArmorOrSkippingAStage() {
        own.forEach((name, material) -> {
            Worn heavy = set(material, ToolConstants.HEAVY_ARMOR);
            assertEquals(PAST_THE_CAP.contains(name), heavy.armor() > ARMOR_CAP + EPSILON,
                    name + " heavy has " + heavy.armor() + " armor");
            assertTrue(heavy.taken() < light(material).taken(), name + " heavy must protect more than light");
        });
        assertTrue(set(own.get("iron"), ToolConstants.HEAVY_ARMOR).taken() > vanilla(ArmorMaterials.DIAMOND).taken(),
                "a heavy iron set must not replace diamond");
    }

    /** One slow piece must not be a better bargain than another, or the best set is always a mix. */
    @Test
    void everyHeavyPieceBuysTheSameArmorPerPointOfSpeed() {
        Material diamondGrade = own.get("steel");
        for (int i = 0; i < ToolConstants.HEAVY_ARMOR.size(); i++) {
            ToolConstants.Entry piece = ToolConstants.ARMOR.get(i);
            ArmorItem.Type type = ArmorItem.Type.valueOf(piece.id().toUpperCase(Locale.ROOT));
            float gained = set(diamondGrade, List.of(ToolConstants.HEAVY_ARMOR.get(i))).armor()
                    - set(diamondGrade, List.of(piece)).armor();
            assertEquals(0.4F, gained / (-100.0F * ToolConstants.heavyArmorSpeed(type)), 1.0e-3F, piece.id());
        }
    }
}
