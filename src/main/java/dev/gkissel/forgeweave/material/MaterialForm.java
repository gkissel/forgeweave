package dev.gkissel.forgeweave.material;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The eight item forms issue #992 (M8-8, docs/SCOPE.md D-M8-6) adds on top of the ingot, nugget and
 * storage block every Forgeweave metal already had. One row per form, and every consumer walks this
 * enum instead of naming forms by hand: registration ({@code ForgeweaveItems}), models
 * ({@code ForgeweaveItemModelProvider}), lang ({@code ForgeweaveLanguageProvider}), {@code c:} tags
 * ({@code ForgeweaveItemTagsProvider}), crafting recipes ({@code ForgeweaveRecipeProvider}), the
 * creative tab, the sprite script ({@code scripts/generate_material_forms.py}) and the dust melting
 * rows that script writes.
 *
 * <p>{@link #tagFamily()} is the {@code c:} parent every form joins, spelled the way NeoForge's own
 * convention tags are ({@code c:dusts/<material>} under {@code c:dusts}). {@link #meltAmount()} is
 * the smeltery value in mB, and never more than the form's cheapest recipe charges: a gear takes four
 * ingots, a wire three nuggets, and a plate one ingot in a press. The three dust amounts follow the
 * existing per-form ladder: a dust melts as its ingot, a small dust as a third of one, a tiny dust as a
 * nugget. D-M8-6 first kept the plate family out of the smeltery. The follow-up to issue #1250 opened
 * it, through {@link dev.gkissel.forgeweave.recipe.MeltingForms} rather than melting rows.
 *
 * <p>Issue #994 (M8-10) adds three more, {@link #ORE_CHAIN}: the clump, dirty dust and shard a
 * Mekanism ore chain passes an ore through. They go to the 13 ores that are metal.
 */
public enum MaterialForm {
    DUST("dust", "dusts", "%s Dust", 144, MaterialFormFamily.DUSTS),
    SMALL_DUST("small_dust", "small_dusts", "Small %s Dust", 48, MaterialFormFamily.SMALL_DUSTS),
    TINY_DUST("tiny_dust", "tiny_dusts", "Tiny %s Dust", 16, MaterialFormFamily.SMALL_DUSTS),
    PLATE("plate", "plates", "%s Plate", 144, MaterialFormFamily.PLATES),
    DOUBLE_PLATE("double_plate", "double_plates", "%s Double Plate", 576, MaterialFormFamily.PLATES),
    ROD("rod", "rods", "%s Rod", 144, MaterialFormFamily.RODS),
    GEAR("gear", "gears", "%s Gear", 576, MaterialFormFamily.GEARS),
    WIRE("wire", "wires", "%s Wire", 48, MaterialFormFamily.WIRES),
    CLUMP("clump", "clumps", "%s Clump", 144, MaterialFormFamily.ORE_PROCESSING),
    DIRTY_DUST("dirty_dust", "dirty_dusts", "Dirty %s Dust", 144, MaterialFormFamily.ORE_PROCESSING),
    SHARD("shard", "shards", "%s Shard", 144, MaterialFormFamily.ORE_PROCESSING);

    /** The three dusts, the only forms a gem-type material gets (D-M8-6: brimspar and fulmenite). */
    public static final List<MaterialForm> DUSTS = List.of(DUST, SMALL_DUST, TINY_DUST);

    /** The five forms D-M8-6 makes for other mods' machines. Forgeweave crafts nothing from them; they only melt back. */
    public static final List<MaterialForm> PLATE_FAMILY = List.of(PLATE, DOUBLE_PLATE, ROD, GEAR, WIRE);

    /** Every form, dusts first -- what a material with an ingot gets in full. */
    public static final List<MaterialForm> ALL = List.of(DUST, SMALL_DUST, TINY_DUST, PLATE, DOUBLE_PLATE,
            ROD, GEAR, WIRE);

    /**
     * The three intermediates a Mekanism ore chain wants on top of the dust (issue #994, M8-10): a
     * clump out of the Purification Chamber, a dirty dust out of the Crusher, a shard out of the
     * Chemical Injection Chamber. Only the metals with an <em>ore</em> get them, because an ore is the
     * only thing those three chains start from: the Track B ores, cobalt and ardite.
     *
     * <p>No crystal. The 5x chain's crystal comes out of the
     * Chemical Crystallizer, which is fed by a slurry -- a chemical form of the metal, and D-M8-6's
     * own non-goal ("no liquid or gas forms of Forgeweave materials"). Each of the three melts as one
     * ingot in a Standard Core, like every other mod's. Only the dirty dust gives more in a better one
     * ({@link dev.gkissel.forgeweave.recipe.MeltingForms}).
     */
    public static final List<MaterialForm> ORE_CHAIN = List.of(CLUMP, DIRTY_DUST, SHARD);

    private final String suffix;
    private final String tagFamily;
    private final String displayPattern;
    private final int meltAmount;
    private final MaterialFormFamily family;

    MaterialForm(String suffix, String tagFamily, String displayPattern, int meltAmount, MaterialFormFamily family) {
        this.suffix = suffix;
        this.tagFamily = tagFamily;
        this.displayPattern = displayPattern;
        this.meltAmount = meltAmount;
        this.family = family;
    }

    /** The registry path this form takes for a material, e.g. {@code "steel_double_plate"}. */
    public String itemId(String materialId) {
        return materialId + "_" + suffix;
    }

    /** The {@code c:} leaf tag path for a material, e.g. {@code "double_plates/steel"}. */
    public String tagPath(String materialId) {
        return tagFamily + "/" + materialId;
    }

    /** The {@code c:} parent tag path this form's leaf tags hang under, e.g. {@code "double_plates"}. */
    public String tagFamily() {
        return tagFamily;
    }

    /** The English name for a material's display name, e.g. {@code "Small Steel Dust"}. */
    public String displayName(String materialDisplayName) {
        return String.format(displayPattern, materialDisplayName);
    }

    /** The form whose {@code c:} family is {@code family}, e.g. {@code "rods"}. */
    public static Optional<MaterialForm> byTagFamily(String family) {
        return Arrays.stream(values()).filter(form -> form.tagFamily.equals(family)).findFirst();
    }

    /** The config toggle that covers this form (issue #1370). */
    public MaterialFormFamily family() {
        return family;
    }

    /** Smeltery value in mB (see the class javadoc). */
    public int meltAmount() {
        return meltAmount;
    }
}
