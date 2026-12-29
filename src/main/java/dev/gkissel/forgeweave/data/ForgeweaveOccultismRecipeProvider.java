package dev.gkissel.forgeweave.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.compat.occultism.ForgeweaveOccultismCompat;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.material.MaterialForm;
import dev.gkissel.forgeweave.material.MaterialForms;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * The Occultism rows (issue #997, docs/SCOPE.md M8, D-M8-18), all three kinds, under
 * {@code data/forgeweave/recipe/compat/occultism/}. Every row carries a {@code neoforge:conditions}
 * {@code mod_loaded} gate, so a Forgeweave-only datapack drops the lot and the mod boots with no
 * Occultism installed at all -- which is what {@code runGameTestServer} proves on every build. That
 * gate is load-bearing rather than tidy: all three are Occultism's own recipe types, so without the
 * condition an install without it would fail to load the file rather than skip it. The
 * crushing and miner rows also carry the Track B materials toggle (issue #1336).
 *
 * <p><b>Crushing.</b> Two {@code occultism:crushing} rows per Track B ore, 22 in all: the ore block
 * tag and the ore's raw form, each grinding to the metal's own ingot. {@code min_tier} comes from
 * {@link ForgeweaveOccultismCompat#crusherTier}, so a foliot crusher cannot chew through resonite.
 * {@code ignore_crushing_multiplier} is set on the raw row and not on the ore row, which is
 * Occultism's own convention: a spirit's output multiplier is what makes crushing an ore block worth
 * doing, and leaving it on a raw-to-ingot row would be a duplication loop, since the smeltery already
 * turns an ingot back into a raw's worth of metal.
 *
 * <p>Fulmenite is the one ore with a single row rather than two: issue #929 gave it a crystal drop
 * instead of a raw item (the brimspar shape), so it has {@code c:gems/fulmenite} where the other ten
 * have {@code c:raw_materials/<id>}, and that crystal is what the second row grinds.
 *
 * <p><b>Dusts.</b> Occultism grinds cobalt and steel into dust by itself, and nothing else of ours
 * (issue #1728, D-M8-30). Every other metal gets an ingot row, and ardite and brimspar, which are on no
 * Track B roster, get their ore and their raw ardite or crystal too. Only the two ore rows leave the
 * spirit's multiplier on: an ingot that ground into more than one dust would never run out.
 *
 * <p><b>Miner.</b> One {@code occultism:miner} row per Track B ore, all eleven in Occultism's general
 * {@code #occultism:miners/basic} pool -- the one every miner spirit item matches -- weighted by
 * {@link ForgeweaveOccultismCompat#minerWeight}. The tier gate here is the weight rather than the
 * pool: an ore in a narrower pool would be unreachable to a foliot outright, and Track B is meant to
 * be climbed slowly, not locked behind a spirit rank twice over (the crushing rows already do that
 * half). Occultism 26.1 replaced its {@code miners/ores} pool with tiered ones; {@code basic} holds
 * the same spirits {@code ores} did, plus the debug and ancient eldritch miners.
 *
 * <p><b>Rituals.</b> One {@code occultism:ritual} row per
 * {@link ForgeweaveOccultismCompat#RITUALS} entry, each naming the
 * {@code occultism:ritual_factories} entry {@code compat.occultism.SpiritBindingRitual} registers.
 * The two stacks Occultism's JEI category draws off the recipe -- {@code ritual_dummy}, the row's own
 * icon, and {@code result} -- are both a Forgeweave pickaxe carrying the modifier entry the ritual
 * grants, so the category shows the modifier by name in its tooltip. Neither is what the ritual
 * actually produces: the real output is the tool the player laid on the golden bowl, which is a
 * function of that tool and cannot be a literal in a recipe file. Occultism does the same thing with
 * its own {@code occultism:repair} rows and their {@code occultism:repair_icon}.
 *
 * <p>Written as JSON rather than through a {@code RecipeOutput} for {@code
 * ForgeweaveDraconicRecipeProvider}'s reason: all three serializers belong to Occultism, and
 * {@code runData} runs on a Forgeweave-only classpath. The ids that can be checked at build time
 * are: every Forgeweave item here is a real registry object rather than a string, every ore comes
 * off {@link TrackBOre#ALL}, and every modifier id is verified against {@link ForgeweaveModifiers#get}
 * before it is written.
 */
public class ForgeweaveOccultismRecipeProvider implements DataProvider {

    private static final String CRUSHING_TYPE = ForgeweaveOccultismCompat.MODID + ":crushing";
    private static final String MINER_TYPE = ForgeweaveOccultismCompat.MODID + ":miner";
    private static final String RITUAL_TYPE = ForgeweaveOccultismCompat.MODID + ":ritual";

    /**
     * The miner pool every Track B row joins -- Occultism's general ore tag, which each of its five
     * miner spirit items is a member of.
     */
    private static final String MINER_POOL = "#" + ForgeweaveOccultismCompat.MODID + ":miners/basic";

    /** Occultism's own default is 200 ticks; an ore block is worth a slower grind than a raw item. */
    private static final int ORE_CRUSHING_TICKS = 400;
    private static final int RAW_CRUSHING_TICKS = 200;

    /** The metals Occultism has its own ingot to dust row for. */
    private static final Set<String> OWN_DUSTS = Set.of("cobalt", "steel");

    /** How long a binding ritual runs, in seconds -- Occultism's own field, whose default is 30. */
    private static final int RITUAL_SECONDS = 120;

    private final PackOutput.PathProvider recipes;

    public ForgeweaveOccultismRecipeProvider(PackOutput output) {
        this.recipes = output.createPathProvider(PackOutput.Target.DATA_PACK, "recipe");
    }

    @Override
    public String getName() {
        return "Forgeweave Occultism crushing, miner and ritual recipes";
    }

    @Override
    public CompletableFuture<?> run(CachedOutput output) {
        List<CompletableFuture<?>> written = new ArrayList<>();

        for (TrackBOre ore : TrackBOre.ALL) {
            int tier = ForgeweaveOccultismCompat.crusherTier(ore.tier());
            String ingot = "c:ingots/" + ore.id();

            written.add(save(output, "crushing/" + ore.id() + "_from_ore",
                    crushing("#c:ores/" + ore.id(), ingot, 2, tier, ORE_CRUSHING_TICKS, false)));
            // #929: fulmenite drops a crystal, not a raw item, so its second row grinds the crystal.
            String raw = ore.dropsCrystal() ? "#c:gems/" + ore.id() : "#c:raw_materials/" + ore.id();
            written.add(save(output, "crushing/" + ore.id() + "_from_raw",
                    crushing(raw, ingot, 1, tier, RAW_CRUSHING_TICKS, true)));

            written.add(save(output, "miner/" + ore.id(),
                    miner("#c:ores/" + ore.id(), ForgeweaveOccultismCompat.minerWeight(ore.tier()))));
        }

        written.add(save(output, "crushing/ardite_from_ore", dust("#c:ores/ardite", "ardite", 2, false)));
        written.add(save(output, "crushing/ardite_from_raw", dust("#c:raw_materials/ardite", "ardite", 1, true)));
        written.add(save(output, "crushing/brimspar_from_ore", dust("#c:ores/brimspar", "brimspar", 2, false)));
        written.add(save(output, "crushing/brimspar_from_raw", dust("#c:gems/brimspar", "brimspar", 1, true)));
        for (MaterialForms.FormedMaterial material : MaterialForms.ALL) {
            // Brimspar is the one material with no ingot.
            if (!material.id().equals("brimspar") && !OWN_DUSTS.contains(material.id())) {
                written.add(save(output, "crushing/" + material.id() + "_dust_from_ingot",
                        dust("#c:ingots/" + material.id(), material.id(), 1, true)));
            }
        }

        for (ForgeweaveOccultismCompat.Ritual ritual : ForgeweaveOccultismCompat.RITUALS) {
            Identifier modifier = Identifier.parse(ritual.modifier());
            if (ForgeweaveModifiers.get(modifier) == null) {
                throw new IllegalStateException("no modifier registered as " + modifier
                        + " -- ForgeweaveOccultismCompat.RITUALS names one that does not exist");
            }
            written.add(save(output, "ritual/" + ritual.name(), ritual(ritual, modifier)));
        }

        return CompletableFuture.allOf(written.toArray(CompletableFuture[]::new));
    }

    /**
     * One {@code occultism:crushing} row. {@code result} is Occultism's registry-dispatched
     * {@code RecipeResult}, so the {@code type} field inside it is required rather than decorative --
     * {@code occultism:tag} resolves the tag through AlmostUnified where present and otherwise takes
     * the tag's first item, which is the Forgeweave ingot either way.
     */
    private static JsonObject crushing(String ingredient, String resultTag, int count, int minTier,
            int crushingTime, boolean ignoreMultiplier) {
        JsonObject json = crushing(ingredient, resultTag, count, crushingTime, ignoreMultiplier, trackBConditions());
        json.addProperty("min_tier", minTier);
        return json;
    }

    /** A row that makes {@code material}'s dust. Any spirit can do it, as with Occultism's own cobalt rows. */
    private static JsonObject dust(String ingredient, String material, int count, boolean ignoreMultiplier) {
        String dusts = "c:" + MaterialForm.DUST.tagPath(material);
        MaterialFamily family = MaterialFamily.ofItem(
                Identifier.fromNamespaceAndPath(Forgeweave.MODID, MaterialForm.DUST.itemId(material)));
        JsonArray conditions = family == null ? conditions() : conditions(family);
        JsonObject toggle = new JsonObject();
        toggle.addProperty("type", Forgeweave.MODID + ":compat_toggle");
        toggle.addProperty("toggle", "occultismRituals");
        conditions.add(toggle);
        JsonObject empty = new JsonObject(); // a pack can switch dusts off (#1370)
        empty.addProperty("type", "neoforge:tag_empty");
        empty.addProperty("tag", dusts);
        JsonObject filled = new JsonObject();
        filled.addProperty("type", "neoforge:not");
        filled.add("value", empty);
        conditions.add(filled);
        return crushing(ingredient, dusts, count,
                ignoreMultiplier ? RAW_CRUSHING_TICKS : ORE_CRUSHING_TICKS, ignoreMultiplier, conditions);
    }

    private static JsonObject crushing(String ingredient, String resultTag, int count, int crushingTime,
            boolean ignoreMultiplier, JsonArray conditions) {
        JsonObject result = new JsonObject();
        result.addProperty("type", ForgeweaveOccultismCompat.MODID + ":tag");
        result.addProperty("tag", resultTag);
        result.addProperty("count", count);

        JsonObject json = new JsonObject();
        json.addProperty("type", CRUSHING_TYPE);
        json.add("ingredient", ingredient(ingredient));
        json.add("result", result);
        json.addProperty("crushing_time", crushingTime);
        json.addProperty("ignore_crushing_multiplier", ignoreMultiplier);
        json.add("neoforge:conditions", conditions);
        return json;
    }

    /**
     * One {@code occultism:miner} row. {@code weight} sits inside the result rather than at the top
     * level, which is where Occultism's {@code WeightedRecipeResult} codec reads it.
     */
    private static JsonObject miner(String oreTag, int weight) {
        JsonObject result = new JsonObject();
        result.addProperty("type", ForgeweaveOccultismCompat.MODID + ":weighted_tag");
        result.addProperty("tag", oreTag.substring(1));
        result.addProperty("count", 1);
        result.addProperty("weight", weight);

        JsonObject json = new JsonObject();
        json.addProperty("type", MINER_TYPE);
        json.add("ingredient", ingredient(MINER_POOL));
        json.add("result", result);
        json.add("neoforge:conditions", trackBConditions());
        return json;
    }

    /** One {@code occultism:ritual} row naming a {@code forgeweave:bind_*} ritual factory. */
    private static JsonObject ritual(ForgeweaveOccultismCompat.Ritual ritual, Identifier modifier) {
        JsonArray ingredients = new JsonArray();
        for (String item : ritual.ingredients()) {
            ingredients.add(ingredient(item));
        }

        JsonObject json = new JsonObject();
        json.addProperty("type", RITUAL_TYPE);
        json.addProperty("ritual_type", Forgeweave.MODID + ":" + ritual.factoryName());
        json.addProperty("pentacle_id", ritual.pentacle());
        json.add("activation_item", ingredient("#" + ForgeweaveOccultismCompat.RITUAL_BINDABLE.location()));
        json.add("ingredients", ingredients);
        json.addProperty("duration", RITUAL_SECONDS);
        json.add("ritual_dummy", display(modifier, ritual.level()));
        json.add("result", display(modifier, ritual.level()));
        json.add("neoforge:conditions", conditions());
        return json;
    }

    /**
     * The stack Occultism's JEI ritual category draws: a Forgeweave pickaxe carrying the modifier
     * entry the ritual grants, so the slot's tooltip names the modifier. A representative rather
     * than the real output -- see the class javadoc.
     */
    private static JsonObject display(Identifier modifier, int level) {
        JsonObject entry = new JsonObject();
        entry.addProperty("id", modifier.toString());
        entry.addProperty("level", level);
        JsonArray entries = new JsonArray();
        entries.add(entry);

        JsonObject components = new JsonObject();
        components.add(Forgeweave.MODID + ":modifiers", entries);

        JsonObject stack = new JsonObject();
        stack.addProperty("id", itemId());
        stack.addProperty("count", 1);
        stack.add("components", components);
        return stack;
    }

    /**
     * {@code "#namespace:path"} is a tag ingredient, anything else an item one. Since 1.21.2 an
     * ingredient is that bare string, not a {@code {"item"|"tag": ...}} object (Occultism's own
     * 26.1.2 recipes use it too).
     */
    private static JsonPrimitive ingredient(String id) {
        return new JsonPrimitive(id);
    }

    /** {@link #conditions} plus the Track B material group's own toggle (issue #1336). */
    private static JsonArray trackBConditions() {
        return conditions(MaterialFamily.TRACK_B);
    }

    private static JsonArray conditions(MaterialFamily family) {
        JsonObject toggle = new JsonObject();
        toggle.addProperty("type", Forgeweave.MODID + ":compat_toggle");
        toggle.addProperty("toggle", family == MaterialFamily.TRACK_B ? "trackBMaterials" : "modernMaterials");
        JsonArray array = conditions();
        array.add(toggle);
        return array;
    }

    private static JsonArray conditions() {
        JsonObject modLoaded = new JsonObject();
        modLoaded.addProperty("type", "neoforge:mod_loaded");
        modLoaded.addProperty("modid", ForgeweaveOccultismCompat.MODID);
        JsonArray array = new JsonArray();
        array.add(modLoaded);
        return array;
    }

    private static String itemId() {
        return BuiltInRegistries.ITEM.getKey(ForgeweaveItems.TOOL_PICKAXE.get()).toString();
    }

    private CompletableFuture<?> save(CachedOutput output, String name, JsonObject json) {
        return DataProvider.saveStable(output, json,
                recipes.json(Identifier.fromNamespaceAndPath(Forgeweave.MODID, "compat/occultism/" + name)));
    }
}
