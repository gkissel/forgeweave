package dev.gkissel.forgeweave.fabric.convert;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * Writes the Fabric form of our data and assets, which are kept in NeoForge's form. Only files that need another
 * form or another path are written. The table in {@code docs/fabric-data.md} is what this does.
 *
 * <p>A {@code neoforge:} name with no Fabric form here stops the build.
 */
public final class FabricResources {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();

    /** What the Fabric mod does without. {@code docs/fabric-data.md} says why for each. */
    private static final Pattern LEFT_OUT = Pattern.compile("META-INF/.*|datapacks/.*|wthit_plugins\\.json"
            + "|data/forgeweave/loot_modifiers/.*|data/neoforge/data_maps/fluid/fluid_temperatures\\.json");
    private static final Pattern BIOME_MODIFIER = Pattern.compile("(data/[^/]+)/neoforge/(biome_modifier/.*)");
    private static final Pattern NEOFORGE_FOLDER = Pattern.compile("data/neoforge/.*|data/[^/]+/neoforge/.*");
    private static final Pattern BLOCKSTATE = Pattern.compile("(.*/)?assets/[^/]+/blockstates/.*");
    private static final Pattern CASTING_RECIPE = Pattern.compile("data/forgeweave/forgeweave/casting_recipe/.*");

    /** The mixins both loaders list, but for those whose target only NeoForge has. sources.txt leaves the classes out. */
    private static final String SHARED_MIXINS = "forgeweave.vanilla.mixins.json";
    private static final Set<String> NEOFORGE_MIXINS = Set.of("ItemStackExtensionMixin");

    private static final String INGOT_METALS = "data/forgeweave/tags/fluid/ingot_metals.json";
    private static final int INGOT = 144;

    /** The arguments are the folder to write to and then the folders to read, the first of which wins. */
    public static void main(String[] args) throws IOException {
        convert(Path.of(args[0]), Stream.of(args).skip(1).map(Path::of).toList());
    }

    static void convert(Path output, List<Path> roots) throws IOException {
        Set<String> seen = new HashSet<>();
        Set<String> metals = new TreeSet<>();
        for (Path root : roots) {
            for (Path file : files(root)) {
                String path = root.relativize(file).toString().replace('\\', '/');
                if (LEFT_OUT.matcher(path).matches() || !seen.add(path)) {
                    continue;
                }
                JsonElement json;
                JsonElement converted;
                String target;
                try {
                    json = JsonParser.parseString(Files.readString(file));
                    converted = contents(path, json);
                    target = path(path);
                } catch (RuntimeException problem) {
                    throw new IllegalArgumentException(file + ": " + problem.getMessage(), problem);
                }
                if (CASTING_RECIPE.matcher(path).matches()) {
                    ingotMetal(json.getAsJsonObject()).ifPresent(metals::add);
                }
                if (!target.equals(path) || !converted.equals(json)) {
                    write(output.resolve(target), converted);
                }
            }
        }
        if (!metals.isEmpty()) {
            write(output.resolve(INGOT_METALS), tag(metals));
        }
    }

    private static List<Path> files(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(file -> file.toString().endsWith(".json") || file.toString().endsWith(".mcmeta"))
                    .filter(Files::isRegularFile).sorted().toList();
        }
    }

    private static void write(Path file, JsonElement json) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, GSON.toJson(json));
    }

    /** Where Fabric looks for the file. */
    static String path(String path) {
        var modifier = BIOME_MODIFIER.matcher(path);
        if (modifier.matches()) {
            return modifier.group(1) + "/fabric/" + modifier.group(2);
        }
        if (NEOFORGE_FOLDER.matcher(path).matches()) {
            throw new JsonParseException("a file only NeoForge reads, with no Fabric form");
        }
        return path;
    }

    /** What Fabric reads in the file. */
    static JsonElement contents(String path, JsonElement json) {
        JsonElement converted = json;
        if (path.equals(SHARED_MIXINS)) {
            JsonObject config = json.deepCopy().getAsJsonObject();
            for (String mixin : NEOFORGE_MIXINS) {
                if (!config.getAsJsonArray("mixins").remove(new JsonPrimitive(mixin))) {
                    throw new JsonParseException("lists no " + mixin + " any more");
                }
            }
            return config;
        }
        if (json instanceof JsonObject file) {
            JsonObject top = new JsonObject();
            file.asMap().forEach((key, value) -> {
                switch (key) {
                    case "neoforge:conditions" -> top.add("fabric:load_conditions", conditions(value));
                    case "neoforge:overlays" -> top.add("fabric:overlays", overlays(value.getAsJsonObject(), file));
                    default -> top.add(key, value);
                }
            });
            converted = top;
        }
        converted = values(converted, BLOCKSTATE.matcher(path).matches());
        refuseNeoForge(converted);
        return converted;
    }

    /** Converts ingredients, models and biome modifiers, however deep they are in the file. */
    private static JsonElement values(JsonElement json, boolean blockstate) {
        if (json instanceof JsonArray list) {
            JsonArray converted = new JsonArray(list.size());
            list.forEach(value -> converted.add(values(value, blockstate)));
            return converted;
        }
        if (!(json instanceof JsonObject object)) {
            return json;
        }
        JsonObject converted = new JsonObject();
        object.asMap().forEach((key, value) -> converted.add(key, values(value, blockstate)));
        if (converted.has("neoforge:ingredient_type")) {
            return ingredient(converted);
        }
        String type = text(converted, "type");
        return switch (type) {
            case "neoforge:fluid_container" -> bucket(converted);
            case "neoforge:add_features" -> {
                converted.addProperty("type", "fabric:add_features");
                yield converted;
            }
            default -> blockstate && type.startsWith("forgeweave:") ? rename(converted, "type", "fabric:type") : converted;
        };
    }

    private static JsonArray conditions(JsonElement conditions) {
        JsonArray converted = new JsonArray();
        conditions.getAsJsonArray().forEach(condition -> converted.add(condition(condition.getAsJsonObject())));
        return converted;
    }

    private static JsonObject condition(JsonObject condition) {
        String type = text(condition, "type");
        if (type.startsWith("forgeweave:")) {
            return rename(condition, "type", "condition");
        }
        return switch (type) {
            case "neoforge:or" -> {
                fields(condition, "type", "values");
                yield condition("fabric:or", "values", conditions(condition.get("values")));
            }
            case "neoforge:not" -> {
                fields(condition, "type", "value");
                yield condition("fabric:not", "value", condition(condition.getAsJsonObject("value")));
            }
            case "neoforge:mod_loaded" -> {
                fields(condition, "type", "modid");
                yield condition("fabric:all_mods_loaded", "values", list(condition.get("modid")));
            }
            case "neoforge:registered" -> {
                // Both sides mean the item registry when the file names none.
                fields(condition, "type", "value", "registry");
                JsonObject converted = condition("fabric:registry_contains", "values", list(condition.get("value")));
                if (condition.has("registry")) {
                    converted.add("registry", condition.get("registry"));
                }
                yield converted;
            }
            case "neoforge:tag_empty" -> {
                fields(condition, "type", "tag");
                yield condition("forgeweave:tag_empty", "tag", condition.get("tag"));
            }
            default -> throw new JsonParseException("no Fabric form for the condition " + condition);
        };
    }

    private static JsonObject condition(String id, String field, JsonElement value) {
        JsonObject condition = new JsonObject();
        condition.addProperty("condition", id);
        condition.add(field, value);
        return condition;
    }

    /** Fabric's overlays take one condition each and do not look at the pack format. */
    private static JsonObject overlays(JsonObject overlays, JsonObject file) {
        fields(overlays, "entries");
        JsonObject pack = file.getAsJsonObject("pack");
        JsonArray entries = new JsonArray();
        for (JsonElement element : overlays.getAsJsonArray("entries")) {
            JsonObject entry = element.getAsJsonObject();
            fields(entry, "neoforge:conditions", "directory", "min_format", "max_format");
            if (entry.get("min_format").getAsInt() > pack.get("min_format").getAsInt()
                    || entry.get("max_format").getAsInt() < pack.get("max_format").getAsInt()) {
                throw new JsonParseException("Fabric would use this overlay for every pack format: " + entry);
            }
            JsonArray conditions = conditions(entry.get("neoforge:conditions"));
            JsonObject converted = new JsonObject();
            converted.add("directory", entry.get("directory"));
            converted.add("condition", conditions.size() == 1 ? conditions.get(0) : condition("fabric:and", "values", conditions));
            entries.add(converted);
        }
        JsonObject converted = new JsonObject();
        converted.add("entries", entries);
        return converted;
    }

    private static JsonObject ingredient(JsonObject ingredient) {
        String type = text(ingredient, "neoforge:ingredient_type");
        JsonObject converted = new JsonObject();
        switch (type) {
            case "neoforge:compound" -> {
                fields(ingredient, "neoforge:ingredient_type", "children");
                converted.addProperty("fabric:type", "forgeweave:any");
                converted.add("ingredients", ingredient.get("children"));
            }
            case "neoforge:difference" -> {
                fields(ingredient, "neoforge:ingredient_type", "base", "subtracted");
                converted.addProperty("fabric:type", "fabric:difference");
                converted.add("base", ingredient.get("base"));
                converted.add("subtracted", ingredient.get("subtracted"));
            }
            case "neoforge:components" -> {
                fields(ingredient, "neoforge:ingredient_type", "items", "components");
                converted.addProperty("fabric:type", "fabric:components");
                converted.add("base", ingredient.get("items"));
                converted.add("components", ingredient.get("components"));
            }
            default -> throw new JsonParseException("no Fabric form for the ingredient " + ingredient);
        }
        return converted;
    }

    /** Vanilla's bucket with the fluid over it. */
    private static JsonObject bucket(JsonObject model) {
        fields(model, "type", "fluid", "textures");
        JsonObject textures = model.getAsJsonObject("textures");
        fields(textures, "base", "fluid");
        if (!text(textures, "base").equals("minecraft:item/bucket") || !text(textures, "fluid").equals("neoforge:item/mask/bucket_fluid")) {
            throw new JsonParseException("no Fabric form for a fluid container with the textures " + textures);
        }
        JsonObject bucket = new JsonObject();
        bucket.addProperty("type", "minecraft:model");
        bucket.addProperty("model", "minecraft:item/bucket");
        JsonObject fluid = new JsonObject();
        fluid.addProperty("type", "forgeweave:masked_fluid");
        fluid.add("fluid", model.get("fluid"));
        fluid.addProperty("mask", "forgeweave:item/mask/bucket_fluid");
        JsonArray models = new JsonArray();
        models.add(bucket);
        models.add(fluid);
        JsonObject converted = new JsonObject();
        converted.addProperty("type", "minecraft:composite");
        converted.add("models", models);
        return converted;
    }

    /**
     * The fluid of a recipe that casts an ingot. {@code StorageAdapters} trades these with other mods by the ingot.
     * Clay and dirt go in the same cast, but they make a brick and are no metal.
     */
    static Optional<String> ingotMetal(JsonObject recipe) {
        return text(recipe, "cast").equals("forgeweave:cast_ingot") && recipe.get("amount").getAsInt() == INGOT
                && !text(recipe.getAsJsonObject("result"), "id").endsWith("brick")
                ? Optional.of(text(recipe, "fluid")) : Optional.empty();
    }

    private static JsonObject tag(Set<String> fluids) {
        JsonArray values = new JsonArray();
        for (String fluid : fluids) {
            if (fluid.startsWith("forgeweave:")) {
                values.add(fluid);
            } else {
                JsonObject optional = new JsonObject();
                optional.addProperty("id", fluid);
                optional.addProperty("required", false);
                values.add(optional);
            }
        }
        JsonObject tag = new JsonObject();
        tag.add("values", values);
        return tag;
    }

    private static void refuseNeoForge(JsonElement json) {
        if (json instanceof JsonArray list) {
            list.forEach(FabricResources::refuseNeoForge);
        } else if (json instanceof JsonObject object) {
            for (Map.Entry<String, JsonElement> field : object.entrySet()) {
                refuseNeoForge(field.getKey());
                refuseNeoForge(field.getValue());
            }
        } else if (json instanceof JsonPrimitive value && value.isString()) {
            refuseNeoForge(value.getAsString());
        }
    }

    private static void refuseNeoForge(String text) {
        if (text.startsWith("neoforge:") || text.startsWith("#neoforge:")) {
            throw new JsonParseException("no Fabric form for " + text);
        }
    }

    /** Refuses a field that the caller would drop. */
    private static void fields(JsonObject object, String... known) {
        List<String> unknown = new ArrayList<>(object.keySet());
        unknown.removeAll(List.of(known));
        if (!unknown.isEmpty()) {
            throw new JsonParseException("no Fabric form for the fields " + unknown + " of " + object);
        }
    }

    private static JsonObject rename(JsonObject object, String from, String to) {
        JsonObject renamed = new JsonObject();
        object.asMap().forEach((key, value) -> renamed.add(key.equals(from) ? to : key, value));
        return renamed;
    }

    private static JsonArray list(JsonElement value) {
        JsonArray list = new JsonArray();
        list.add(value);
        return list;
    }

    /** The string in a field, or an empty one when the field is missing or holds something else. */
    private static String text(JsonObject object, String field) {
        return object.get(field) instanceof JsonPrimitive value && value.isString() ? value.getAsString() : "";
    }

    private FabricResources() {}
}
