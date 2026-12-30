package dev.gkissel.forgeweave.tool;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Where an assembled tool's layer art lives, and in what order the layers stack. One place, because
 * three unrelated callers have to agree on it: {@code ForgeweaveItemModelProvider} writes the item
 * model, {@code ForgeweaveItemColors} tints layer <i>n</i> with the material of the part that layer
 * shows, and {@code ToolStationScreen} blits the same files by hand for its oversized preview and
 * its sidebar icons.
 *
 * <p>There is exactly one layer per part slot, and a layer's name comes from the <em>role</em> of the
 * slot it draws -- {@code handle}, {@code head}, {@code binding} for
 * {@link ToolConstants.Role#HANDLE}/{@code HEAD}/{@code EXTRA}, {@code limb}/{@code string} for
 * the bows' {@code LIMB}/{@code BOWSTRING} (M3.5 issue #394: {@code shortbow.tcon.json} is
 * layer0 = limb_top, layer1 = limb_bottom, layer2 = bowstring, so {@code limb}, {@code limb2},
 * {@code string} in that order, string on top), and {@code body} for the crossbow's
 * {@code CROSSBOW_BODY} ({@code crossbow.tcon.json}'s layer0).
 *
 * <p>M3.5 #395 moved {@code LIMB} ahead of {@code EXTRA} in {@link #LAYER_ORDER}, which no
 * pre-existing tool can notice (none has a limb): upstream's {@code longbow.tcon.json} draws its
 * grip <em>over</em> both limbs (layer0/1 = limbs, layer2 = grip, layer3 = bowstring) and its
 * {@code crossbow.tcon.json} draws body, limb, binding, bowstring.
 *
 * <p>The layers stack in {@link #LAYER_ORDER}: every handle first, then every head, then the extra
 * part. That is upstream 1.12's own order ({@code models/item/tools/*.tcon.json}: layer0 = handle,
 * layer1 = head, layer2 = the extra part) and it is a <em>drawing</em> order -- the handle has to be
 * painted behind the head whatever slot it happens to occupy. So it is deliberately not the tool's
 * own part order, which several M3 tools do not share: the vein hammer's parts arrive head, handle,
 * binding, head (issue #157), and drawing them in that order would put its haft over its head.
 * {@link #layerSlots} is the mapping between the two, and every caller that has to line a layer up
 * with the part it shows goes through it.
 *
 * <p>A role that appears more than once gets a numeric suffix from the second occurrence on:
 * {@code head}, {@code head2}, {@code head3}. Upstream does the same thing under different names --
 * its battleaxe is {@code handle/backhead/fronthead/binding} and its hammer {@code handle/head/
 * frontplate/backplate} -- and a name derived from the slot's position could not express either,
 * since the second head of a battleaxe and the binding of a broadsword both sit at slot index 2.
 *
 * <p>A tool with no extra part -- battlesign, frying pan, dagger (issue #155) -- simply has no
 * {@code binding} layer, exactly as upstream's own two-layer {@code battlesign.tcon.json}/{@code
 * frypan.tcon.json} do.
 */
public final class ToolArt {

    /**
     * Individual {@code <tool>_<layer>} files whose art is freshly authored rather than ported from
     * a clone, and so live under {@code textures/tools/} instead of {@code textures/derived/tools/}
     * (CLAUDE.md keeps the two trees apart so M9 can empty the derived one).
     *
     * <p>Issue #375 made this per *layer* rather than per tool. It used to hold {@code "katana"},
     * the whole tool, because #279 authored all three of the katana's layers from scratch. The
     * maintainer decision on #375 then re-sourced the katana's blade from Spartan Weaponry
     * (Apache-2.0 -- {@code licenses/APACHE-2.0-SpartanWeaponry.txt},
     * {@code scripts/derive_spartan_blade_art.py}), so {@code katana_head} became derived while the
     * two layers below stayed authored: Spartan Weaponry splits its art by render role rather than
     * by tool part, so it has no guard or grip layer to port -- its tsuba is three pixels of a
     * fused body layer and its grip is fixed-colour art that never gets tinted. Those two keep
     * {@code scripts/generate_katana_art.py} and carry no NOTICE.md row.
     *
     * <p>The heavy armor set is authored throughout ({@code scripts/generate_heavy_armor_art.py}),
     * so {@link #layer} routes it by {@link ToolConstants#isHeavy} rather than listing 12 files here.
     */
    private static final Set<String> ORIGINAL_ART = Set.of("katana_binding", "katana_handle",
            // #1261, scripts/generate_glaive_art.py
            "glaive_head", "glaive_handle", "glaive_binding",
            "spear_handle", "spear_head", "spear_binding",
            // #1261: the shield is Forgeweave's own shape, drawn for it.
            "shield_handle", "shield_head", "shield_binding",
            // #1261, scripts/generate_halberd_art.py
            "halberd_handle", "halberd_head", "halberd_head2", "halberd_binding",
            // #1499, scripts/generate_kunai_art.py
            "kunai_head", "kunai_binding",
            // #1499, scripts/generate_francisca_art.py
            "francisca_handle", "francisca_head",
            // #1326, scripts/generate_trident_art.py
            "trident_handle", "trident_head", "trident_head2", "trident_head3");

    /**
     * Back-to-front drawing order of the roles; see the class javadoc. The arrow's three (#653)
     * follow upstream's {@code arrow.tcon.json}: layer0 shaft, layer1 head, layer2 fletching --
     * SHAFT before every head role, FLETCHING last on top. Armor (#679, D18): MAILLE behind PLATING,
     * the 1.20 clone's {@code plate_<piece>.json} layer order (maille layer0, plating layer1).
     */
    private static final List<ToolConstants.Role> LAYER_ORDER =
            List.of(ToolConstants.Role.MAILLE, ToolConstants.Role.PLATING,
                    ToolConstants.Role.SHAFT, ToolConstants.Role.HANDLE, ToolConstants.Role.HEAD,
                    ToolConstants.Role.ARROW_HEAD, ToolConstants.Role.SHURIKEN_BLADE,
                    ToolConstants.Role.CROSSBOW_BODY, ToolConstants.Role.LIMB, ToolConstants.Role.EXTRA,
                    ToolConstants.Role.BOWSTRING, ToolConstants.Role.FLETCHING);

    /**
     * The layer name each part role draws under; see the class javadoc. A shuriken blade draws as a
     * {@code head} layer (issue #448): upstream's {@code shuriken.tcon.json} is layer0..layer3, one
     * blade each, in slot order -- so the four come out {@code head}..{@code head4}, and the only
     * tool with both roles would have to exist upstream first for the shared name to collide.
     */
    private static final Map<ToolConstants.Role, String> ROLE_LAYERS = new EnumMap<>(Map.ofEntries(
            Map.entry(ToolConstants.Role.HANDLE, "handle"),
            Map.entry(ToolConstants.Role.HEAD, "head"),
            Map.entry(ToolConstants.Role.EXTRA, "binding"),
            Map.entry(ToolConstants.Role.LIMB, "limb"),
            Map.entry(ToolConstants.Role.BOWSTRING, "string"),
            Map.entry(ToolConstants.Role.CROSSBOW_BODY, "body"),
            Map.entry(ToolConstants.Role.SHURIKEN_BLADE, "head"),
            // #653, arrow.tcon.json's own texture names: shaft, head, fletching.
            Map.entry(ToolConstants.Role.ARROW_HEAD, "head"),
            Map.entry(ToolConstants.Role.SHAFT, "shaft"),
            Map.entry(ToolConstants.Role.FLETCHING, "fletching"),
            // #679: the 1.20 clone's own layer names for plate armor.
            Map.entry(ToolConstants.Role.PLATING, "plating"),
            Map.entry(ToolConstants.Role.MAILLE, "maille")));

    /**
     * The part slot each model layer draws, in layer order -- the one place the art's back-to-front
     * order and the tool's own part order are reconciled. {@code layerSlots(parts).get(n)} is the
     * index into {@link ToolConstants.Entry#parts()} (and so into {@code ToolMaterials#parts()}) of
     * the part that {@code layer<n>} shows, which is what tints it.
     */
    public static List<Integer> layerSlots(List<ToolConstants.PartSlot> parts) {
        List<Integer> slots = new ArrayList<>(parts.size());
        boolean armor = parts.stream().anyMatch(part -> part.role() == ToolConstants.Role.PLATING);
        List<ToolConstants.Role> order = armor
                ? List.of(ToolConstants.Role.MAILLE, ToolConstants.Role.PLATING, ToolConstants.Role.EXTRA) : LAYER_ORDER;
        for (ToolConstants.Role role : order) {
            for (int i = 0; i < parts.size(); i++) {
                if (parts.get(i).role() == role) {
                    slots.add(i);
                }
            }
        }
        return List.copyOf(slots);
    }

    /**
     * One layer name per model layer, in {@link #layerSlots} order -- what {@link #layer} takes as
     * its second argument, and the list whose size is the tool's model layer count.
     */
    public static List<String> layers(List<ToolConstants.PartSlot> parts) {
        Map<ToolConstants.Role, Integer> seen = new EnumMap<>(ToolConstants.Role.class);
        boolean armor = parts.stream().anyMatch(part -> part.role() == ToolConstants.Role.PLATING);
        List<String> names = new ArrayList<>(parts.size());
        for (int slot : layerSlots(parts)) {
            ToolConstants.Role role = parts.get(slot).role();
            int occurrence = seen.merge(role, 1, Integer::sum);
            // An armor piece's extra part is its large plate, not a binding.
            String name = armor && role == ToolConstants.Role.EXTRA ? "plate" : ROLE_LAYERS.get(role);
            names.add(occurrence == 1 ? name : name + occurrence);
        }
        return List.copyOf(names);
    }

    /**
     * The texture path (no {@code .png}, no namespace) of one layer of one tool.
     *
     * @param tool the tool item's registry path, e.g. {@code "broadsword"}
     * @param layer one of the names {@link #layers} produced for that tool
     */
    public static String layer(String tool, String layer) {
        String file = tool + "_" + layer;
        return (ToolConstants.isHeavy(tool) || ORIGINAL_ART.contains(file) ? "tools/" : "derived/tools/") + file;
    }

    /**
     * The full texture id of one layer, which is what a caller blitting the file by hand needs
     * (issue #1066). Forgeweave's own tools keep every path they had: the two-tree split
     * {@link #layer} makes between authored and ported art is Forgeweave's own bookkeeping and means
     * nothing outside it.
     *
     * <p>A tool registered from another mod carries a namespaced id, and its layers resolve by
     * convention instead: {@code <namespace>:item/<tool>_<layer>}, with {@code _broken} appended for
     * the damaged variant. So an addon ships its art at predictable paths and needs no entry in any
     * table here.
     */
    public static ResourceLocation layerTexture(String tool, String layer) {
        int colon = tool.indexOf(':');
        if (colon < 0) {
            return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, layer(tool, layer));
        }
        return ResourceLocation.fromNamespaceAndPath(tool.substring(0, colon),
                CONVENTION_PREFIX + tool.substring(colon + 1) + "_" + layer);
    }

    /** Where a registered tool's layers live inside its own namespace; see {@link #layerTexture}. */
    private static final String CONVENTION_PREFIX = "item/";

    /**
     * The one layer each tool swaps for broken art once its {@code BROKEN} component is set (issue
     * #284) -- upstream 1.12's own choice, tool for tool. Its {@code models/item/tools/*.tcon.json}
     * declare a {@code broken<N>} texture beside their {@code layer<N>} keys and {@code
     * BakedToolModel#getOverrides} swaps exactly that one layer on {@code ToolHelper#isBroken}; every
     * upstream tool names its head/blade layer there except the hammer, which names its handle. The
     * five tools with no 1.12 counterpart -- dagger, katana, scimitar (#159/#198), vein hammer (#157)
     * and war mace (#161) -- follow that dominant rule and break their head.
     *
     * <p>Deliberately keyed by layer <em>name</em> rather than index: upstream's {@code broken1} is
     * its battleaxe's backhead, its scythe's head and its pickaxe's head, but Forgeweave's scythe
     * draws its second handle (upstream's "accessory") at layer1, so only the name survives the
     * re-ordering {@link #layerSlots} does.
     */
    private static final Map<String, String> BROKEN_LAYERS = Map.ofEntries(
            Map.entry("battleaxe", "head"),
            Map.entry("battlesign", "head"),
            Map.entry("broadsword", "head"),
            Map.entry("cleaver", "head"),
            Map.entry("dagger", "head"),
            Map.entry("excavator", "head"),
            Map.entry("frying_pan", "head"),
            Map.entry("glaive", "head"),
            Map.entry("hammer", "handle"),
            Map.entry("hatchet", "head"),
            Map.entry("kama", "head"),
            Map.entry("katana", "head"),
            Map.entry("longsword", "head"),
            Map.entry("lumberaxe", "head"),
            Map.entry("mattock", "head"),
            Map.entry("pickaxe", "head"),
            Map.entry("rapier", "head"),
            Map.entry("scimitar", "head"),
            Map.entry("scythe", "head"),
            Map.entry("crossbow", "string"),
            Map.entry("longbow", "string"),
            Map.entry("shortbow", "string"),
            Map.entry("shovel", "head"),
            Map.entry("shield", "head"), // #1261
            Map.entry("spear", "head"),
            Map.entry("trident", "head"),
            Map.entry("vein_hammer", "head"),
            Map.entry("warmace", "head"),
            Map.entry("halberd", "head"),
            // #448: upstream's shuriken.tcon.json declares no broken<N> key -- a spent shuriken
            // renders intact and only its tooltip says Empty -- but Forgeweave's own #284 invariant
            // is that Broken shows on the model, so the first blade follows the dominant break-the-
            // head rule with the same chip() treatment the other five art-less tools take
            // (scripts/derive_broken_art.py). Recorded as a deviation in the #448 PR.
            Map.entry("shuriken", "head"),
            Map.entry("kunai", "head"), // #1499
            Map.entry("francisca", "head"), // #1499
            // #653: the one upstream tool that breaks a layer other than its head or string --
            // arrow.tcon.json's broken0 is the shaft (items/arrow/shaft_broken.png).
            Map.entry("arrow", "shaft"),
            // #679: the 1.20 clone's plate_<piece>.json breaks its plating layer (plating_broken.png
            // beside plating.png; the maille has broken art only for its _metal palette variant).
            Map.entry("helmet", "plating"),
            Map.entry("chestplate", "plating"),
            Map.entry("leggings", "plating"),
            Map.entry("boots", "plating"));

    /**
     * The layer name {@code tool} draws broken art for, or {@code null} if it has none; see
     * {@link #BROKEN_LAYERS}.
     *
     * <p>A tool registered from another mod (issue #1066) is not in that table and never will be, so
     * it falls back to the rule the table itself overwhelmingly follows: a tool breaks its head. A
     * registered tool with no head layer -- an all-limb shape, say -- draws no broken art, the same
     * answer an unlisted built-in gets.
     */
    public static String brokenLayer(String tool) {
        String listed = BROKEN_LAYERS.get(tool);
        if (listed == null && ToolConstants.isHeavy(tool)) {
            return ROLE_LAYERS.get(ToolConstants.Role.PLATING);
        }
        if (listed == null && tool.indexOf(':') >= 0) {
            return ROLE_LAYERS.get(ToolConstants.Role.HEAD);
        }
        return listed;
    }

    /** The texture path of a layer's broken variant -- {@link #layer} with a {@code _broken} suffix. */
    public static String brokenLayerTexture(String tool, String layer) {
        return layer(tool, layer) + "_broken";
    }

    /**
     * How many pull stages a drawn bow has (M3.5 issue #400). Upstream 1.12 gives every bow exactly
     * three: {@code models/item/tools/<bow>.tcon.json} carries three {@code overrides} entries keyed
     * on the vanilla {@code pulling}/{@code pull} item properties, each re-pointing a subset of the
     * model's {@code layer<N>} textures.
     */
    public static final int DRAW_STAGES = 3;

    /**
     * The {@code pull} value each stage's model override tests, read straight off upstream's
     * {@code overrides} blocks. The shortbow's and longbow's first override carries no {@code pull}
     * key at all, which vanilla's "every predicate at or above its threshold" rule reads as the
     * {@code 0} here; the crossbow spells its own {@code 0} out.
     *
     * <p>The crossbow's are its own: it cranks to {@code 0.5} before its limb bends and only counts
     * as fully drawn at {@code 0.999} -- upstream's own threshold, not {@code 1}, so a float that
     * lands a hair under full still reads as full.
     */
    private static final Map<String, float[]> DRAW_THRESHOLDS = Map.of(
            "shortbow", new float[] {0.0f, 0.65f, 0.9f},
            "longbow", new float[] {0.0f, 0.65f, 0.9f},
            "crossbow", new float[] {0.0f, 0.5f, 0.999f});

    /** The stage whose art a loaded crossbow draws; see {@link #hasLoadedState}. */
    public static final int LOADED_STAGE = 3;

    /**
     * {@code tool}'s three {@code pull} thresholds in stage order, or {@code null} if it is not a bow
     * and never renders a draw. A copy: the array is this class's own state.
     */
    @Nullable
    public static float[] drawThresholds(String tool) {
        float[] thresholds = DRAW_THRESHOLDS.get(tool);
        return thresholds == null ? null : thresholds.clone();
    }

    /**
     * The stage {@code tool} draws at draw progress {@code pull} -- 1 to {@link #DRAW_STAGES}, or 0
     * for a tool with no draw art. The last threshold the progress clears wins, which is how vanilla
     * resolves the {@code overrides} list this mirrors, and is why a bow at progress 0 is already at
     * stage 1 (its first threshold is 0; a bow that is not being drawn never gets here, because its
     * {@code pulling} predicate is 0).
     *
     * <p>Its runtime caller is {@code ModifierOverlayModels}, which has to pick the matching staged
     * modifier overlay for whatever stage the model resolved to -- upstream's {@code modifier_suffix}.
     */
    public static int drawStage(String tool, float pull) {
        float[] thresholds = DRAW_THRESHOLDS.get(tool);
        if (thresholds == null) {
            return 0;
        }
        int stage = 0;
        for (int i = 0; i < thresholds.length; i++) {
            if (pull >= thresholds[i]) {
                stage = i + 1;
            }
        }
        return stage;
    }

    /**
     * The texture path one layer draws at pull stage {@code stage} -- {@link #layer} with a
     * {@code _draw<stage>} suffix where upstream re-points that layer, and the plain undrawn layer
     * where it does not.
     *
     * <p>Upstream's rule, uniform across all three bows: the <b>string</b> layer has art from stage 1
     * (it starts moving the instant you draw) and the <b>limb</b> layers only from stage 2 (they do
     * not visibly bend until the draw is well along). Every other layer -- the longbow's grip, the
     * crossbow's body and binding -- keeps its undrawn art at every stage. See
     * {@code scripts/derive_bow_draw_art.py} for the per-file table this was read off.
     */
    public static String drawLayer(String tool, String layer, int stage) {
        boolean staged = layer.startsWith("string") || (layer.startsWith("limb") && stage >= 2);
        return staged ? layer(tool, layer) + "_draw" + stage : layer(tool, layer);
    }

    /**
     * Whether {@code tool} renders a loaded state -- the crossbow alone, upstream's
     * {@code {"loaded": 1}} override ({@code CrossBow#PROPERTY_IS_LOADED}). It points at the
     * {@link #LOADED_STAGE} textures rather than at art of its own: a loaded crossbow is a crossbow
     * held at full crank.
     */
    public static boolean hasLoadedState(String tool) {
        return ToolConstants.CROSSBOW.id().equals(tool);
    }

    /**
     * Where a bow holds its nocked ammo at each <em>drawn</em> pull stage (1 to {@link #DRAW_STAGES},
     * so stage {@code n} is index {@code n - 1}): the {@code x} of {@code ammoPosition.pos}, {@code y}
     * being its negation and {@code z} {@link #BOW_AMMO_LIFT} throughout. Whole pixels
     * ({@code 1/16 = 0.0625}, upstream's own rounding), and they shrink as the draw progresses
     * because the arrow travels back with the string it rides.
     */
    private static final float[] BOW_AMMO_X = {-0.1880f, -0.1255f, -0.0630f};

    /** How far out of the bow's own plane the arrow sits, so the two do not z-fight. */
    private static final float BOW_AMMO_LIFT = 0.01f;

    /** {@code shortbow.tcon.json}/{@code longbow.tcon.json}'s root {@code rot}, shared by every stage. */
    private static final float[] BOW_AMMO_ROTATION = {0.0f, 180.0f, 0.0f};

    /** {@code crossbow.tcon.json}'s {@code {"loaded":1}} override: a bolt laid across the stock. */
    private static final float[] CROSSBOW_LOADED_AMMO = {0.0625f, -0.0625f, 0.0625f, 0.0f, 0.0f, 90.0f};

    /**
     * Where {@code tool}'s nocked ammo is drawn at pull stage {@code stage} (T52, issue #483):
     * {@code {x, y, z, rotX, rotY, rotZ}} -- offsets in block units, rotations in degrees, about the
     * item's own centre -- or {@code null} where that state draws no ammo at all. Upstream's
     * {@code ammoPosition} blocks, an override's combined with the model root's
     * ({@code AmmoPosition#combine}, which fills a missing entry from the root).
     *
     * <p>A bow carries one at each of its three <em>drawn</em> stages and none at stage 0, which is
     * "this holder is not drawing this bow" ({@code ForgeweaveItemProperties#pulling} 0). The
     * crossbow carries one only when loaded -- its three cranking overrides have no
     * {@code ammoPosition} key, so upstream bakes them as plain tool models, and its empty root
     * block never renders because {@code CrossBow#getAmmoToRender} is empty unless the flag is set.
     *
     * <p><b>Deviation from 1.12</b>, on the maintainer's call in playtest issue #600: upstream's bow
     * model roots carry an {@code ammoPosition} of their own -- the full-draw offset -- and
     * {@code BowCore#getAmmoToRender} is the found ammo whenever the bow is not Broken, so a 1.12
     * bow held by a player with arrows shows a nocked one before the draw starts, and in the
     * inventory icon. Playtest alpha.3 read that as a bug ("the nocked arrow renders at ALL times");
     * here the arrow appears only once the draw does.
     */
    @Nullable
    public static float[] ammoPosition(String tool, int stage) {
        if (hasLoadedState(tool)) {
            return stage == LOADED_STAGE ? CROSSBOW_LOADED_AMMO.clone() : null;
        }
        if (!DRAW_THRESHOLDS.containsKey(tool) || stage < 1 || stage > DRAW_STAGES) {
            return null;
        }
        float x = BOW_AMMO_X[stage - 1];
        return new float[] {x, -x, BOW_AMMO_LIFT,
                BOW_AMMO_ROTATION[0], BOW_AMMO_ROTATION[1], BOW_AMMO_ROTATION[2]};
    }

    /**
     * How many pixels of shaft a tool shows in hand beyond what its 16x16 icon has room for (issue
     * #1261), 0 for every tool but the glaive and the halberd. The held model repeats the handle layer this
     * far down the sprite's diagonal. The number must be even: a shaft's lit core alternates every other
     * pixel.
     */
    public static int heldShaftPixels(String tool) {
        return ToolConstants.GLAIVE.id().equals(tool) || ToolConstants.HALBERD.id().equals(tool) ? 8 : 0;
    }

    private ToolArt() {}
}
