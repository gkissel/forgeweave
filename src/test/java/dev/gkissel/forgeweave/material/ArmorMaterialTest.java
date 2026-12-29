package dev.gkissel.forgeweave.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

import dev.gkissel.forgeweave.item.PartItem;

/**
 * The PLATING and MAILLE material blocks (issue #676, M4-1; SCOPE.md D10/D11/D14/D17): codec shape,
 * the per-piece values derived from the 1.20 clone's {@code tconstruct:plating_*} stat rows, the
 * three interpolated metals, and the ARMOR-scoped trait list.
 */
class ArmorMaterialTest {

    /**
     * D10: the 15 clone-derived plating materials plus ardite, netherite and nahuatl, plus M6's
     * Track A preset batches and issue #843's (closes #180) three plating materials from the
     * 1.20-branch material gap: seared stone, queen's slime, hepatizon.
     */
    private static final Set<String> PLATING = Stream.of(
            Stream.of("iron", "copper", "cobalt", "manyullyn", "knightslime",
                    "pig_iron", "steel", "bronze", "lead", "silver", "electrum", "amethyst_bronze", "rose_gold",
                    "obsidian", "ancient", "ardite", "netherite", "nahuatl"),
            // #833 M6 Track A batch 1: every material but graphite gets plating, matching the four
            // existing compat metals' precedent; graphite is a soft, brittle mineral with no plausible
            // armor use and is left off both this set and MAILLE below.
            Stream.of("tin", "aluminium", "nickel", "constantan", "invar", "platinum", "titanium",
                    "tungsten", "iridium", "uranium"),
            // Issue #834 (M6 preset batch 2): every Mekanism/AE2/Occultism preset ships a full
            // plating + maille block, same as the original four compat metals did.
            Stream.of("osmium", "refined_obsidian", "refined_glowstone", "hdpe", "fluorite",
                    "certus_quartz", "fluix", "sky_stone", "iesnium", "dragonyst"),
            // #835 M6 Track A batch 3: all eight Ender IO alloys are proper metal ingots, so they get
            // plating like the batch 1 roster above.
            Stream.of("redstone_alloy", "energetic_alloy", "pulsating_alloy", "conductive_alloy",
                    "vibrant_alloy", "soularium", "dark_steel", "end_steel"),
            // #836 M6 Track A batch 4: the Draconic Evolution pair, same full plating + maille shape.
            Stream.of("draconium", "draconium_awakened"),
            // issue #843 (closes #180): the 1.20-branch material gap's three plating materials.
            Stream.of("seared_stone", "queens_slime", "hepatizon"),
            // #837 M6 Track A batch 5: every gem/crystal tier material ships a full plating + maille
            // block, same as the earlier preset batches' precedent (JC3 has no bearing on armor).
            Stream.of("black_quartz", "restonia_crystal", "palis_crystal", "diamatine_crystal",
                    "void_crystal", "emeradic_crystal", "enori_crystal", "uraninite", "psimetal",
                    "psigem", "ivory_psimetal", "ebony_psimetal", "pink_slime", "cyanite", "blutonium",
                    "ludicrite"),
            // #841 M6 Track B: every one of the (now 29, issue #884 (1) retired cinderstone --
            // basalt replaces it as a Part-Builder-only material with no plating/maille block at all)
            // self-contained materials ships a full plating + maille block, same shape as the Track A
            // preset batches and the original metal roster.
            Stream.of("fulmenite", "duskspar", "voltcinder", "murkiron", "hardcinder",
                    "nightshale", "warspar", "hollowstone", "resonite", "starfall_stone", "voidglass",
                    "ironbrand", "quakestone", "shardline", "embercast", "riftalloy", "tideiron",
                    "cinderforge", "dreadalloy", "sunsteel", "hollowsteel", "truesteel", "stormalloy",
                    "glowveil", "daybrass", "faultsteel", "skipalloy", "mendalloy", "mendstone"),
            // #872 M6 recovery batch: same full plating + maille shape as every other Track A preset.
            Stream.of("dark_matter", "red_matter", "crystal_matrix", "cosmic_neutronium", "infinity",
                    "wyvern", "chaotic", "quartz_enriched_iron", "silicon", "energised_steel"),
            // #873 (M6 epic #824's JC3 reversal): the three PlusTiC-inspiration alloys ship full
            // plating + maille like every other metal, and the two new vanilla-gem materials get a
            // lighter gem-tier plating block (certus_quartz/fluorite precedent above already does the
            // same for a non-metal gem).
            Stream.of("alumite", "osgloglas", "osmiridium", "diamond", "emerald", "amethyst"),
            // #946 M8: the Draconic Evolution fusion metals ship full plating + maille, same shape
            // as every other metal. #965 added duskweld under the three.
            Stream.of("duskweld", "emberweld", "starweld", "voidweld"),
            // #993 M8 (D-M8-13): atomic matter alloy ships full plating + maille the same way.
            Stream.of("atomic_matter_alloy"),
            // #953: the awakened core ships the same plating + maille block as the wyvern and chaotic
            // cores it sits between. Being Part Builder only changes where the part is made, not
            // which parts the material has stats for. #965 added the draconium core the same way.
            Stream.of("awakened", "draconium_core"),
            // #996 (D-M8-17): Powah's four remaining crystals, same full plating + maille shape as
            // #837's own gem/crystal-tier roster above (diamatine_crystal, uraninite, ...).
            Stream.of("blazing_crystal", "niotic_crystal", "spirited_crystal", "nitro_crystal"),
            // #1031 (D-M8-21): Just Dire Things' four tool tiers, same full plating + maille shape.
            Stream.of("ferricore", "blazegold", "celestigem", "eclipsealloy"),
            // #1058 (D-M8-24): Silent Gear, PneumaticCraft: Repressurized, Forbidden and Arcanus,
            // The Aether and L_Ender's Cataclysm, same full plating + maille shape as every other
            // Track A preset batch.
            Stream.of("crimson_steel", "azure_silver", "azure_electrum", "blaze_gold", "tyrian_steel",
                    "compressed_iron", "deorum", "zanite", "gravitite", "ambrosium", "ignitium", "cursium"),
            // #997 (D-M8-18): Occultism's spirit attuned gem, same full plating + maille shape as the
            // rest of the gem/crystal-tier roster above.
            Stream.of("spirit_attuned_gem"),
            // #998 (D-M8-19): Allthemodium's three metals and three alloys, same full plating +
            // maille shape as every other Track A preset batch. Elementarium's generated presets are
            // tool-only (no plating/maille block, see generate_elementarium_materials.py) and are
            // deliberately absent from both sets below.
            Stream.of("allthemodium", "vibranium", "unobtainium", "unobtainium_allthemodium_alloy",
                    "unobtainium_vibranium_alloy", "vibranium_allthemodium_alloy"),
            // #999 (D-M8-20): Mystical Agriculture's own metals, full plating + maille like every
            // other Track A metal. Armour matters more than usual here -- the augment seam covers
            // armour as well as tools, so essence gear has to be buildable in the first place.
            Stream.of("inferium", "prudentium", "tertium", "imperium", "supremium",
                    "awakened_supremium", "prosperity", "soulium", "insanium"),
            // #1059 (D-M8-25): Twilight Forest's four melting tiers plus four Part Builder-only
            // materials, and Ice and Fire's four melting tiers plus six Part Builder-only materials,
            // same full plating + maille shape as every other Track A preset batch.
            Stream.of("ironwood", "steeleaf", "knightmetal", "fiery",
                    "naga_scale", "arctic_fur", "alpha_yeti_fur", "carminite",
                    "dragon_bone", "dragonsteel_fire", "dragonsteel_ice", "dragonsteel_lightning",
                    "deathworm_chitin_yellow", "deathworm_chitin_white", "deathworm_chitin_red",
                    "troll_leather_mountain", "troll_leather_forest", "troll_leather_frost"),
            // #1069 (D-M8-26): Actually Additions' six empowered crystals, same full plating +
            // maille shape as #837's own plain-crystal roster above.
            Stream.of("empowered_restonia_crystal", "empowered_palis_crystal", "empowered_diamatine_crystal",
                    "empowered_void_crystal", "empowered_emeradic_crystal", "empowered_enori_crystal"),
            Stream.of("zinc", "brass", "andesite_alloy", "rose_quartz"),
            Stream.of("infused_alloy", "reinforced_alloy", "atomic_alloy", "hellforged"),
            // #857: Botania's three metals and three gems. Plating durability and armor for the
            // metals follow Botania's own armor sets; the woods, livingrock and mana string build
            // no armor, like wood, stone and string.
            Stream.of("manasteel", "elementium", "terrasteel", "mana_diamond", "mana_pearl", "dragonstone"),
            // #1485: L_Ender's Cataclysm, Born in Chaos and Caverns & Chasms.
            Stream.of("ancient_metal", "black_steel", "witherite", "lacrima", "koboleton_bone", "dark_metal",
                    "monster_skin", "spiny_shell", "necromium", "sanguine"),
            // Thaumaturge's thaumium and void metal.
            Stream.of("thaumium", "void_metal"),
            // #1331: Super Cool Calculator's three metals. Its star shard builds no armor.
            Stream.of("stellar_steel", "stellar_neutronium", "stellar_dark_matter"),
            // #1482: Excessive Utilities and Extra Utilities: Reutilized.
            Stream.of("enchanted_metal", "demon_metal", "unstable", "evil_infused_iron", "bedrockium", "moon_stone"),
            // #1485: leather, with vanilla leather armor's points.
            Stream.of("leather"))
            .flatMap(java.util.function.Function.identity())
            .collect(java.util.stream.Collectors.toSet());

    /**
     * D11: every plating material plus the five maille-only ones, plus #843's necrotic bone
     * (upstream gives it SHIELD_CORE not PLATING, same shape as bone), plus #1485's membrane and wool.
     */
    private static final Set<String> MAILLE = Stream.concat(PLATING.stream(),
            Stream.of("vine", "chorus", "bone", "cactus", "slimevine_blue", "necrotic_bone",
                    "phantom_membrane", "wool"))
            .collect(java.util.stream.Collectors.toSet());

    private static RegistryOps<JsonElement> ops;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ops = RegistryOps.create(JsonOps.INSTANCE, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
    }

    private static Material shipped(String name) {
        String path = "/data/forgeweave/forgeweave/material/" + name + ".json";
        try (InputStream in = ArmorMaterialTest.class.getResourceAsStream(path)) {
            assertTrue(in != null, "missing shipped material JSON: " + path);
            JsonElement json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return Material.CODEC.parse(ops, json).getOrThrow();
        } catch (Exception e) {
            throw new AssertionError("could not read " + path, e);
        }
    }

    static Stream<String> shippedMaterials() throws Exception {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.exists(dir.resolve("settings.gradle"))) {
            dir = dir.getParent();
        }
        assertTrue(dir != null, "could not locate project root (no settings.gradle found)");
        try (Stream<Path> files = Files.list(dir.resolve("src/main/resources/data/forgeweave/forgeweave/material"))) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5)).sorted().toList().stream();
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("forgeweave", path);
    }

    private static Material armorMaterial(Optional<Material.Plating> plating, boolean maille, Material.Traits traits) {
        return new Material(
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                TagKey.create(Registries.BLOCK, ResourceLocation.withDefaultNamespace("incorrect_for_stone_tool")),
                traits,
                List.of(new Material.CraftingItem(Ingredient.of(Items.IRON_INGOT), 144)),
                Ingredient.of(Items.IRON_INGOT),
                TextColor.parseColor("#D8D8D8").getOrThrow(),
                Optional.empty(),
                Optional.empty(),
                false,
                Material.DEFAULT_ENCHANTABILITY,
                Optional.empty(),
                Optional.empty(),
                plating,
                maille);
    }

    @Test
    void platingMailleAndArmorTraitsRoundTripThroughTheCodec() {
        Material.Plating plating = new Material.Plating(
                new Material.PlatingPiece(330, 2.0f, 1.0f, 0.05f),
                new Material.PlatingPiece(480, 7.0f, 1.0f, 0.05f),
                new Material.PlatingPiece(450, 5.0f, 1.0f, 0.05f),
                new Material.PlatingPiece(390, 2.0f, 1.0f, 0.05f));
        Material.Traits traits = new Material.Traits(List.of(id("lightweight")), List.of(), List.of(), List.of(),
                List.of(id("melee_protection")));
        Material material = armorMaterial(Optional.of(plating), true, traits);

        JsonElement encoded = Material.CODEC.encodeStart(ops, material).getOrThrow();
        Material decoded = Material.CODEC.parse(ops, encoded).getOrThrow();

        assertEquals(Optional.of(plating), decoded.plating());
        assertTrue(decoded.maille());
        assertEquals(List.of(id("melee_protection")), decoded.traits().armor());
    }

    /** {@code toughness} and {@code knockback_resistance} default to 0, so iron's rows stay terse. */
    @Test
    void toughnessAndKnockbackResistanceDefaultToZero() {
        JsonObject piece = JsonParser.parseString("{\"durability\": 240, \"armor\": 5.0}").getAsJsonObject();

        Material.PlatingPiece decoded = Material.PlatingPiece.CODEC.parse(JsonOps.INSTANCE, piece).getOrThrow();

        assertEquals(new Material.PlatingPiece(240, 5.0f, 0.0f, 0.0f), decoded);
    }

    /** Absent blocks cost the registry-sync payload nothing (the budget {@code MaterialSyncSizeTest} guards). */
    @Test
    void absentBlocksAreOmittedFromTheEncodedMaterial() {
        JsonObject encoded = Material.CODEC
                .encodeStart(ops, armorMaterial(Optional.empty(), false, Material.Traits.general(id("lightweight"))))
                .getOrThrow().getAsJsonObject();

        assertFalse(encoded.has("plating"), "absent plating block must not be encoded");
        assertFalse(encoded.has("maille"), "a non-maille material must not encode the marker");
        assertFalse(encoded.getAsJsonObject("traits").has("armor"), "an empty armor scope must not be encoded");
    }

    /** D10/D11 for every shipped material: exactly the listed ones answer PLATING / MAILLE. */
    @ParameterizedTest
    @MethodSource("shippedMaterials")
    void hasStatsForPlatingAndMailleMatchesTheRoster(String name) {
        Material material = shipped(name);

        assertEquals(PLATING.contains(name), material.hasStatsFor(PartItem.Kind.PLATING), name + " plating");
        assertEquals(MAILLE.contains(name), material.hasStatsFor(PartItem.Kind.MAILLE), name + " maille");
    }

    /**
     * Spot checks against the clone's generated stats at the pinned commit
     * ({@code tinkering/materials/stats/<m>.json}, {@code tconstruct:plating_<piece>}), plus the three
     * interpolated metals whose numbers the PR body proposes. Durability is still the clone's. The
     * armor and toughness of every row but netherite's went up in the armor buff, which
     * {@link ArmorProgressionTest} holds to an order.
     */
    @ParameterizedTest
    @CsvSource({
            "iron,165,2.0,0.0,0.0,240,6.0,0.0,0.0,225,5.0,0.0,0.0,195,2.0,0.0,0.0",
            "cobalt,330,3.0,2.0,0.05,480,8.0,2.0,0.05,450,6.0,2.0,0.05,390,3.0,2.0,0.05",
            "manyullyn,385,3.0,3.0,0.05,560,8.0,3.0,0.05,525,6.0,3.0,0.05,455,3.0,3.0,0.05",
            "obsidian,121,3.0,1.0,0.15,176,7.0,1.0,0.15,165,6.0,1.0,0.15,143,2.0,1.0,0.15",
            "ardite,363,3.0,2.0,0.05,528,8.0,2.0,0.05,495,6.0,2.0,0.05,429,3.0,2.0,0.05",
            "netherite,407,3.0,3.0,0.1,592,8.0,3.0,0.1,555,6.0,3.0,0.1,481,3.0,3.0,0.1",
            "diamond,363,3.0,2.0,0.0,528,8.0,2.0,0.0,495,6.0,2.0,0.0,429,3.0,2.0,0.0",
            "mana_diamond,396,3.0,2.0,0.0,576,8.0,2.0,0.0,540,6.0,2.0,0.0,468,3.0,2.0,0.0",
            "nahuatl,151,3.0,1.0,0.1,220,7.0,1.0,0.1,206,6.0,1.0,0.1,179,2.0,1.0,0.1",
            // Checklist line 86: truesteel's chestplate keeps its head's proportion, 1107 (it was 646).
            "truesteel,761,3.0,4.5,0.1,1107,10.0,4.5,0.1,1039,7.0,4.5,0.1,900,3.0,4.5,0.1",
    })
    void shippedPlatingMatchesTheReviewedNumbers(String name,
            int hd, float ha, float ht, float hk,
            int cd, float ca, float ct, float ck,
            int ld, float la, float lt, float lk,
            int bd, float ba, float bt, float bk) {
        Material.Plating plating = shipped(name).plating().orElseThrow();

        assertEquals(new Material.PlatingPiece(hd, ha, ht, hk), plating.helmet(), name + " helmet");
        assertEquals(new Material.PlatingPiece(cd, ca, ct, ck), plating.chestplate(), name + " chestplate");
        assertEquals(new Material.PlatingPiece(ld, la, lt, lk), plating.leggings(), name + " leggings");
        assertEquals(new Material.PlatingPiece(bd, ba, bt, bk), plating.boots(), name + " boots");
    }

    /**
     * D17: the ARMOR-scoped list replaces the general one on plating and maille parts only, and
     * materials without a clone ARMOR row fall back to their general traits.
     */
    @ParameterizedTest
    @CsvSource({
            "iron,projectile_protection", "copper,depth_protection", "obsidian,blast_protection",
            "cobalt,melee_protection", "manyullyn,warded", "amethyst_bronze,crystalstrike",
            "silver,consecrated", "knightslime,overshield|overslime", "bone,piercing_guard", "cactus,thorns",
            "chorus,enderclearance|overslime_friend", "slimevine_blue,skyfall|vinewarden",
            // Checklist line 79: faultsteel plating carries backlash.
            "faultsteel,backlash",
    })
    void armorScopedTraitsApplyToPlatingAndMailleOnly(String name, String traits) {
        Material material = shipped(name);
        // #728: knightslime carries the clone's overshield + overslime pair, chorus overslime_friend.
        // Issue #876 M6 dedupe batch: slimevine_blue moved off the shared overslime_friend to its own
        // vinewarden id (chorus keeps overslime_friend).
        List<ResourceLocation> expected = Arrays.stream(traits.split("\\|")).map(ArmorMaterialTest::id).toList();

        assertEquals(expected, material.traits().forPart(PartItem.Kind.PLATING), name + " plating");
        assertEquals(expected, material.traits().forPart(PartItem.Kind.MAILLE), name + " maille");
        assertEquals(material.traits().general(), material.traits().forPart(PartItem.Kind.HANDLE),
                name + " handle keeps the general list");
        assertTrue(material.traits().all().containsAll(expected), name + " all()");
    }

    /**
     * Steel used to stand here. Issue #1093 gave it an {@code armor} row ({@code melee_protection},
     * the worn side of its bleeding edge), so the fallback is pinned on {@code ancient} instead: its
     * {@code vintage} runs on both halves, so it needed no companion and keeps a bare general list.
     */
    @Test
    void materialsWithoutAnArmorRowFallBackToGeneral() {
        Material ancient = shipped("ancient");

        assertTrue(ancient.traits().armor().isEmpty());
        assertEquals(ancient.traits().general(), ancient.traits().forPart(PartItem.Kind.PLATING));
        assertEquals(ancient.traits().general(), ancient.traits().forPart(PartItem.Kind.MAILLE));
    }
}
