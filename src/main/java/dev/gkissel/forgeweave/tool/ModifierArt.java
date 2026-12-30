package dev.gkissel.forgeweave.tool;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.modifier.Fortification;

/**
 * Which modifiers render as an overlay layer on an assembled tool, and where that art lives
 * (issue #257) -- the modifier-side sibling of {@link ToolArt}. One place for the same reason
 * {@code ToolArt} is: the client renderer ({@code ModifierOverlayModels}) resolves these paths per
 * stack, and {@code ModifierArtTest} walks the same set against the files on disk so a future
 * modifier cannot point at art that was never derived.
 *
 * <p>Upstream 1.12 ships one overlay texture per tool per modifier ({@code
 * items/<tool>/mod_<modifier>.png}, declared in {@code models/item/modifiers/*.json}); the derived
 * copies live at {@code textures/derived/tools/mods/<tool>_<modifier>.png}
 * (scripts/derive_modifier_overlays.py, NOTICE.md).
 *
 * <p>{@link #OVERLAY_MODIFIERS} is exactly the Forgeweave modifiers with an upstream overlay. Every
 * other modifier an item takes has a <b>mark</b>: a few original pixels in a spot of their own, drawn
 * by {@code scripts/generate_modifier_marks.py} to {@code textures/tools/mods/} for the item and, for
 * armor, to {@code textures/models/armor/mods/} for the worn piece. Only the per-material embossments
 * draw nothing: they add a material's traits and have no look of their own upstream either.
 */
public final class ModifierArt {

    /**
     * The family sentinel {@link #overlay} normalizes every generated {@code fortification.<material>}
     * id down to (T70, issue #501) -- upstream ships one overlay file per tool for the whole
     * {@code ModFortify} family, tinted per material at render time
     * ({@code ModifierOverlayModels}'s fortification tint index), not one file per material. Distinct
     * from {@link Fortification#RECIPE_ID}, which happens to share this same {@code
     * forgeweave:fortification} value but is never a stored modifier id -- the two are read for
     * unrelated purposes and neither depends on the other's identity.
     */
    private static final ResourceLocation FORTIFICATION = id("fortification");

    /** The modifiers whose application draws an overlay layer; see the class javadoc. */
    public static final Set<ResourceLocation> OVERLAY_MODIFIERS = Set.of(
            id("haste"), id("sharpness"), id("diamond"), id("emerald"), id("reinforced"),
            id("silky"), id("luck"), id("mending_moss"), id("soulbound"), id("smite"),
            id("bane_of_arthropods"), id("fiery"), id("necrotic"), id("knockback"),
            id("beheading"), id("shulking"), id("webbed"), id("glowing"),
            id("blasting"), id("fins"), FORTIFICATION);

    /**
     * The texture path (no {@code .png}, no namespace) of {@code modifier}'s overlay on {@code
     * tool}, or {@code null} if that modifier draws nothing -- same contract as
     * {@link ToolArt#layer}.
     *
     * @param tool the tool item's registry path, e.g. {@code "broadsword"}
     */
    @Nullable
    public static String overlay(String tool, ResourceLocation modifier) {
        // Every forgeweave:fortification.<material> id shares one overlay file per tool; see
        // {@link #FORTIFICATION}.
        ResourceLocation family = Fortification.isFortification(modifier) ? FORTIFICATION : modifier;
        if (hasMark(tool, family)) {
            return MARKS + tool + "_" + family.getPath();
        }
        // Upstream 1.12 has no armor and no such shield, so all their art is marks.
        if (WORN_PIECES.contains(tool) || ToolConstants.SHIELD.id().equals(tool)) {
            return null;
        }
        if (!OVERLAY_MODIFIERS.contains(family) || NO_UPSTREAM_ART.contains(tool + "_" + family.getPath())) {
            return null;
        }
        // #1261: the spear's overlays are drawn for it (scripts/generate_spear_art.py). It has no donor
        // tool, so there is nothing derived about them and they sit with its layers.
        // The trident's (#1326) come from scripts/generate_trident_art.py, the kunai's and
        // the francisca's (#1499) from generate_kunai_art.py and generate_francisca_art.py.
        boolean ownArt = tool.equals(ToolConstants.SPEAR.id()) || tool.equals(ToolConstants.TRIDENT.id())
                || tool.equals(ToolConstants.KUNAI.id()) || tool.equals(ToolConstants.FRANCISCA.id());
        String directory = ownArt ? MARKS : "derived/tools/mods/";
        return directory + tool + "_" + family.getPath();
    }

    /**
     * {@code <tool>_<modifier>} pairs that draw no overlay on purpose. Luck refuses launchers (M3.5
     * #394, {@code ModLuck.java:35}), so {@code items/shortbow/} has no {@code mod_luck.png} to
     * derive -- nor does {@code items/longbow/} (#395); upstream's {@code items/crossbow/} does ship
     * one, inconsistently, and it is derived like any other.
     *
     * <p>Blasting (parity audit T24) is {@code ModifierAspect.harvestOnly}, and upstream ships
     * {@code mod_blasting.png} in exactly its nine {@code Category.HARVEST} tool folders. Every
     * Forgeweave tool outside that category is listed here: the twelve melee shapes and the three
     * bows have no art to derive, and the warmace -- whose donor is the hammer, which does have it --
     * is {@code Category.MELEE}, so the station never lets blasting onto one in the first place.
     * Mirrored by {@code scripts/derive_modifier_overlays.py}.
     *
     * <p>Fortification (parity audit T70, issue #501) is {@code ModifierAspect.harvestOnly} too, so
     * the same fourteen non-harvest tools are listed again below. Mattock is the one addition:
     * unlike blasting, upstream's {@code items/mattock/} folder ships every other harvest-only
     * modifier's overlay but genuinely has no {@code mod_fortified.png} -- an upstream art gap, not a
     * Forgeweave omission, verified against the pinned commit. The mattock's fortification and the
     * two projectiles' haste are applicable all the same, so those three draw a mark instead.
     */
    private static final Set<String> NO_UPSTREAM_ART = Set.of(
            "shortbow_luck", "longbow_luck",
            // #1261: the glaive is Category.MELEE and not a projectile.
            "glaive_fins", "glaive_blasting", "glaive_fortification",
            // #653: the arrow, like the shuriken, ships no mod_haste.png upstream (haste refuses
            // NO_MELEE tools anyway -- ModHaste#canApplyCustom); blasting/fortification below, it is
            // Category.RANGED, not HARVEST.
            "arrow_haste", "arrow_blasting", "arrow_fortification",
            // #653: fins is ModifierAspect.projectileOnly, so upstream ships mod_fins.png in exactly
            // its three projectile folders (arrow, bolt, shuriken) and nowhere else -- every
            // non-projectile Forgeweave tool is listed here, mirroring the blasting/fortification
            // pattern.
            "pickaxe_fins", "shovel_fins", "hatchet_fins", "mattock_fins", "kama_fins",
            "hammer_fins", "excavator_fins", "lumberaxe_fins", "scythe_fins", "vein_hammer_fins",
            "broadsword_fins", "longsword_fins", "rapier_fins", "battlesign_fins", "frying_pan_fins",
            "battleaxe_fins", "cleaver_fins", "dagger_fins", "scimitar_fins", "katana_fins",
            "warmace_fins", "spear_fins",
            // #1261: a melee weapon, so blasting, fins and fortification never reach it.
            "halberd_blasting", "halberd_fins", "halberd_fortification",
            "trident_blasting", "trident_fins", "trident_fortification",
            "shortbow_fins", "longbow_fins", "crossbow_fins",
            // #448: items/shuriken/ ships every other applicable overlay but no mod_haste.png at the
            // pinned commit -- an upstream art absence, mirrored not patched. Blasting/fortification
            // below: the shuriken is Category.RANGED, not HARVEST, like the three bows.
            "shuriken_haste", "shuriken_blasting", "shuriken_fortification",
            // #1499: these two take what the shuriken takes.
            "kunai_haste", "kunai_blasting", "kunai_fortification",
            "francisca_haste", "francisca_blasting", "francisca_fortification",
            "broadsword_blasting", "longsword_blasting", "rapier_blasting", "battlesign_blasting",
            "frying_pan_blasting", "battleaxe_blasting", "cleaver_blasting", "dagger_blasting",
            "scimitar_blasting", "katana_blasting", "warmace_blasting", "spear_blasting",
            "shortbow_blasting", "longbow_blasting", "crossbow_blasting",
            "broadsword_fortification", "longsword_fortification", "rapier_fortification",
            "battlesign_fortification", "frying_pan_fortification", "battleaxe_fortification",
            "cleaver_fortification", "dagger_fortification", "scimitar_fortification",
            "katana_fortification", "warmace_fortification", "spear_fortification",
            "shortbow_fortification", "longbow_fortification", "crossbow_fortification",
            "mattock_fortification");

    /**
     * As {@link #overlay(String, ResourceLocation)}, for a bow rendered at pull stage {@code stage}
     * (M3.5 issue #400); {@code stage} 0 is "not being drawn" and is the plain overlay.
     *
     * <p>Upstream's mechanism: each pull override in {@code <bow>.tcon.json} carries a
     * {@code modifier_suffix} of {@code 1}/{@code 2}/{@code 3}, and {@code ToolModelLoader} uses it
     * to look up the {@code <tool><N>} texture key in every {@code models/item/modifiers/*.json} --
     * filling the base map in first and letting the staged keys overwrite it. So a modifier with no
     * art for a stage keeps its undrawn overlay there, which is what the {@link #STAGED_OVERLAYS}
     * miss below does.
     */
    @Nullable
    public static String overlay(String tool, ResourceLocation modifier, int stage) {
        String base = overlay(tool, modifier);
        if (base == null || stage < 1) {
            return base;
        }
        String suffix = "_draw" + stage;
        return STAGED_OVERLAYS.contains(tool + "_" + modifier.getPath() + suffix) ? base + suffix : base;
    }

    /**
     * The {@code <tool>_<modifier>_draw<stage>} files upstream actually ships staged art for, read
     * off {@code items/<bow>/mod_*_<N>.png} at the pinned commit. Only the three bow folders have
     * any, and none of them has a full set -- the shortbow's sharpness bends only at stage 3, the
     * crossbow's emerald only at stage 2, and haste is the one modifier with all three stages on all
     * three bows. Mirrored by {@code scripts/derive_modifier_overlays.py}; {@code ModifierArtTest}
     * pins this set to the files on disk in both directions.
     */
    private static final Set<String> STAGED_OVERLAYS = Set.of(
            "shortbow_bane_of_arthropods_draw2", "shortbow_bane_of_arthropods_draw3",
            "shortbow_fiery_draw2", "shortbow_fiery_draw3",
            "shortbow_haste_draw1", "shortbow_haste_draw2", "shortbow_haste_draw3",
            "shortbow_sharpness_draw3", "shortbow_shulking_draw3",
            "shortbow_silky_draw2", "shortbow_silky_draw3",
            "shortbow_webbed_draw2", "shortbow_webbed_draw3",
            "shortbow_glowing_draw1", "shortbow_glowing_draw2", "shortbow_glowing_draw3",
            "longbow_bane_of_arthropods_draw2", "longbow_bane_of_arthropods_draw3",
            "longbow_fiery_draw2", "longbow_fiery_draw3",
            "longbow_haste_draw1", "longbow_haste_draw2", "longbow_haste_draw3",
            "longbow_sharpness_draw2", "longbow_sharpness_draw3",
            "longbow_shulking_draw2", "longbow_shulking_draw3",
            "longbow_silky_draw2", "longbow_silky_draw3",
            "longbow_webbed_draw2", "longbow_webbed_draw3",
            "longbow_glowing_draw1", "longbow_glowing_draw2", "longbow_glowing_draw3",
            "crossbow_emerald_draw2",
            "crossbow_fiery_draw2", "crossbow_fiery_draw3",
            "crossbow_haste_draw1", "crossbow_haste_draw2", "crossbow_haste_draw3",
            "crossbow_sharpness_draw2", "crossbow_sharpness_draw3");

    /** Where original overlays live: every mark, and all of the spear's and the trident's art. */
    private static final String MARKS = "tools/mods/";
    /** The armor pieces, light and heavy, by their item id. */
    private static final Set<String> WORN_PIECES = Set.of("helmet", "chestplate", "leggings", "boots",
            "heavy_helmet", "heavy_chestplate", "heavy_leggings", "heavy_boots");

    // What takes a mark, by the kind of item. ModifierMarksTest compares these with what the Tool
    // Station accepts, so a modifier added without art fails there.
    private static final Set<ResourceLocation> TOOL_MARKS = ids("knowledge_of_the_ages", "searing", "magnetic_pull",
            "aquadynamic", "resonant", "far_reach", "extra_slot", "surgebound", "netherite", "socketed");
    private static final Set<ResourceLocation> PROTECTION_MARKS = ids("melee_protection", "fire_protection",
            "blast_protection", "projectile_protection", "magic_protection");
    private static final Set<ResourceLocation> ARMOR_MARKS = ids("diamond", "emerald", "netherite", "reinforced",
            "mending_moss", "soulbound", "extra_slot", "knowledge_of_the_ages", "knockback_resistance", "thorns",
            "socketed", "surgebound", "rayward", "plated", "toughened", "vital", "gilded");
    private static final Set<ResourceLocation> SHIELD_MARKS = ids("diamond", "emerald", "netherite", "reinforced",
            "mending_moss", "soulbound", "extra_slot", "thorns", "surgebound");
    /** The marks only some items take, by item id; armor pieces share the light piece's row. */
    private static final Map<String, Set<ResourceLocation>> OWN_MARKS = Map.ofEntries(
            Map.entry("helmet", ids("deep_breath", "guarded_gaze", "night_vision", "goggles")),
            Map.entry("chestplate", ids("elytra_flight", "creative_flight", "buoyant", "deft", "hushed", "double_jump", "slow_glide")),
            Map.entry("leggings", ids("swift", "springy")),
            Map.entry("boots", ids("high_step", "soft_landing", "tidewalker", "water_walking")),
            Map.entry("warmace", ids("wind_burst")),
            Map.entry("trident", ids("loyalty", "impaling", "channeling", "riptide")),
            Map.entry("arrow", ids("haste")),
            Map.entry("shuriken", ids("haste")),
            Map.entry("kunai", ids("haste")),
            Map.entry("francisca", ids("haste")),
            Map.entry("vein_hammer", ids("veinmine")),
            Map.entry("mattock", ids("veinmine", "harvest_width", "harvest_height", "fortification")),
            Map.entry("pickaxe", ids("veinmine", "harvest_width", "harvest_height")),
            Map.entry("shovel", ids("veinmine", "harvest_width", "harvest_height")),
            Map.entry("hatchet", ids("veinmine", "harvest_width", "harvest_height")),
            Map.entry("kama", ids("veinmine", "harvest_width", "harvest_height")),
            Map.entry("hammer", ids("veinmine", "harvest_width", "harvest_height")),
            Map.entry("excavator", ids("veinmine", "harvest_width", "harvest_height")),
            Map.entry("lumberaxe", ids("veinmine", "harvest_width", "harvest_height")),
            Map.entry("scythe", ids("veinmine", "harvest_width", "harvest_height")));
    /** The marked items that take no protection: the digging tools and the ranged ones. */
    private static final Set<String> NO_PROTECTION = Set.of("pickaxe", "shovel", "hatchet", "mattock", "kama",
            "hammer", "excavator", "lumberaxe", "scythe", "vein_hammer", "shortbow", "longbow", "crossbow",
            "arrow", "shuriken", "kunai", "francisca");

    /**
     * How many sprites a mark has where it changes with the level. Level 1 is the plain file and level
     * n is {@code _n}; a level past the last sprite keeps the last one.
     */
    private static final Map<ResourceLocation, Integer> LEVEL_SPRITES = Map.of(id("knowledge_of_the_ages"), 3);

    /**
     * Whether {@code modifier} draws one of Forgeweave's own marks on {@code tool}. Marks are drawn
     * over the upstream overlays, which are large and would cover them.
     */
    public static boolean hasMark(String tool, ResourceLocation modifier) {
        ResourceLocation family = Fortification.isFortification(modifier) ? FORTIFICATION : modifier;
        String shape = WORN_PIECES.contains(tool) && ToolConstants.isHeavy(tool)
                ? tool.substring(ToolConstants.HEAVY_PREFIX.length()) : tool;
        if (OWN_MARKS.getOrDefault(shape, Set.of()).contains(family)) {
            return true;
        }
        if (PROTECTION_MARKS.contains(family)) {
            return !NO_PROTECTION.contains(tool);
        }
        return (WORN_PIECES.contains(tool) ? ARMOR_MARKS
                : tool.equals(ToolConstants.SHIELD.id()) ? SHIELD_MARKS : TOOL_MARKS).contains(family);
    }

    /** How many level sprites {@code modifier} has; 1 for a mark that looks the same at every level. */
    public static int levelSprites(ResourceLocation modifier) {
        return LEVEL_SPRITES.getOrDefault(modifier, 1);
    }

    /** {@link #overlay(String, ResourceLocation, int)} at the level a player sees. */
    @Nullable
    public static String overlay(String tool, ResourceLocation modifier, int stage, int displayLevel) {
        String base = overlay(tool, modifier, stage);
        return base == null ? null : base + levelSuffix(modifier, displayLevel);
    }

    /**
     * The sheet that holds {@code modifier}'s mark on a worn {@code piece}, from {@code textures/} on
     * and without {@code .png}; {@code null} if it has none. One sheet per piece, because parts of the
     * heavy model share texture space between the helmet and the chestplate.
     */
    @Nullable
    public static String wornMark(String piece, ResourceLocation modifier, int displayLevel) {
        return WORN_PIECES.contains(piece) && hasMark(piece, modifier)
                ? "models/armor/mods/" + piece + "_" + modifier.getPath() + levelSuffix(modifier, displayLevel) : null;
    }

    private static String levelSuffix(ResourceLocation modifier, int displayLevel) {
        int level = Math.min(displayLevel, levelSprites(modifier));
        return level <= 1 ? "" : "_" + level;
    }

    private static Set<ResourceLocation> ids(String... paths) {
        return Arrays.stream(paths).map(ModifierArt::id).collect(Collectors.toUnmodifiableSet());
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private ModifierArt() {}
}
