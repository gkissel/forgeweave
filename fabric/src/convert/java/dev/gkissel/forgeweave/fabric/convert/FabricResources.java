package dev.gkissel.forgeweave.fabric.convert;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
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
            + "|data/forgeweave/loot_modifiers/.*|data/neoforge/loot_modifiers/.*");
    private static final Pattern BIOME_MODIFIER = Pattern.compile("(data/[^/]+)/neoforge/(biome_modifier/.*)");
    private static final Pattern NEOFORGE_FOLDER = Pattern.compile("data/neoforge/.*|data/[^/]+/neoforge/.*");
    private static final Pattern BLOCKSTATE = Pattern.compile("assets/([^/]+)/blockstates/(.*)\\.json");
    private static final Pattern MODEL = Pattern.compile("assets/([^/]+)/models/(.*)\\.json");
    private static final Pattern CASTING_RECIPE = Pattern.compile("data/forgeweave/forgeweave/casting_recipe/.*");

    private static final String BLOCK_LAYERS = "assets/forgeweave/fabric_block_layers.json";
    /** What a block with several kinds of models is drawn as: the last of these that any of them asks for. */
    private static final List<String> LAYERS = List.of("minecraft:cutout_mipped", "minecraft:cutout", "minecraft:translucent");
    private static final String INGOT_METALS = "data/forgeweave/tags/fluid/ingot_metals.json";
    private static final int INGOT = 144;

    /** The arguments are the folder to write to and then the folders to read, the first of which wins. */
    public static void main(String[] args) throws IOException {
        convert(Path.of(args[0]), Stream.of(args).skip(1).map(Path::of).toList());
    }

    static void convert(Path output, List<Path> roots) throws IOException {
        Set<String> seen = new HashSet<>();
        Set<String> metals = new TreeSet<>();
        Map<String, JsonObject> blockstates = new TreeMap<>();
        Map<String, JsonObject> models = new HashMap<>();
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
                var blockstate = BLOCKSTATE.matcher(path);
                if (blockstate.matches()) {
                    blockstates.put(blockstate.group(1) + ":" + blockstate.group(2), json.getAsJsonObject());
                }
                var model = MODEL.matcher(path);
                if (model.matches()) {
                    models.put(model.group(1) + ":" + model.group(2), json.getAsJsonObject());
                }
                if (!target.equals(path) || !converted.equals(json)) {
                    write(output.resolve(target), converted);
                }
            }
        }
        if (!metals.isEmpty()) {
            write(output.resolve(INGOT_METALS), tag(metals));
        }
        if (!blockstates.isEmpty()) {
            write(output.resolve(BLOCK_LAYERS), layers(blockstates, models));
        }
    }

    /** The blocks by the {@code render_type} their models ask for, which the game keeps in a list of its own. */
    static JsonObject layers(Map<String, JsonObject> blockstates, Map<String, JsonObject> models) {
        JsonObject layers = new JsonObject();
        blockstates.forEach((block, blockstate) -> {
            int layer = -1;
            for (String model : modelNames(blockstate, new TreeSet<>())) {
                String type = renderType(model, models);
                if (!type.isEmpty()) {
                    if (!LAYERS.contains(type)) {
                        throw new JsonParseException("no Fabric form for the render type " + type);
                    }
                    layer = Math.max(layer, LAYERS.indexOf(type));
                }
            }
            if (layer >= 0) {
                String type = LAYERS.get(layer);
                if (!layers.has(type)) {
                    layers.add(type, new JsonArray());
                }
                layers.getAsJsonArray(type).add(block);
            }
        });
        return layers;
    }

    /** Every {@code model} field, however deep it is in the file. */
    private static Set<String> modelNames(JsonElement json, Set<String> names) {
        if (json instanceof JsonArray list) {
            list.forEach(value -> modelNames(value, names));
        } else if (json instanceof JsonObject object) {
            object.asMap().forEach((key, value) -> {
                if (key.equals("model") && value.isJsonPrimitive()) {
                    names.add(value.getAsString());
                } else {
                    modelNames(value, names);
                }
            });
        }
        return names;
    }

    /** What a model or the nearest of its parents says, or an empty string. */
    private static String renderType(String name, Map<String, JsonObject> models) {
        JsonObject model = models.get(name.contains(":") ? name : "minecraft:" + name);
        if (model == null) {
            return "";
        }
        return model.has("render_type") ? text(model, "render_type") : renderType(text(model, "parent"), models);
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
        converted = values(converted);
        refuseNeoForge(converted);
        return converted;
    }

    /** Converts ingredients, buckets and biome modifiers, however deep they are in the file. */
    private static JsonElement values(JsonElement json) {
        if (json instanceof JsonArray list) {
            JsonArray converted = new JsonArray(list.size());
            list.forEach(value -> converted.add(values(value)));
            return converted;
        }
        if (!(json instanceof JsonObject object)) {
            return json;
        }
        JsonObject converted = new JsonObject();
        object.asMap().forEach((key, value) -> converted.add(key, values(value)));
        if (text(converted, "loader").equals("neoforge:fluid_container")) {
            return bucket(converted);
        }
        return switch (text(converted, "type")) {
            case "neoforge:compound", "neoforge:difference", "neoforge:components" -> ingredient(converted);
            case "neoforge:add_features" -> {
                converted.addProperty("type", "fabric:add_features");
                yield converted;
            }
            default -> converted;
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
            case "neoforge:and" -> {
                fields(condition, "type", "values");
                yield condition("fabric:and", "values", conditions(condition.get("values")));
            }
            case "neoforge:item_exists" -> {
                fields(condition, "type", "item");
                yield condition("forgeweave:item_exists", "item", condition.get("item"));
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
            fields(entry, "neoforge:conditions", "directory", "formats");
            if (!entry.get("formats").equals(pack.get("supported_formats"))) {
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
        String type = text(ingredient, "type");
        JsonObject converted = new JsonObject();
        switch (type) {
            case "neoforge:compound" -> {
                fields(ingredient, "type", "children");
                converted.addProperty("fabric:type", "forgeweave:any");
                converted.add("ingredients", ingredient.get("children"));
            }
            case "neoforge:difference" -> {
                fields(ingredient, "type", "base", "subtracted");
                converted.addProperty("fabric:type", "fabric:difference");
                converted.add("base", ingredient.get("base"));
                converted.add("subtracted", ingredient.get("subtracted"));
            }
            case "neoforge:components" -> {
                fields(ingredient, "type", "items", "components", "strict");
                boolean strict = ingredient.has("strict") && ingredient.get("strict").getAsBoolean();
                converted.addProperty("fabric:type", strict ? "forgeweave:exact" : "fabric:components");
                converted.add("base", items(ingredient.get("items")));
                converted.add("components", ingredient.get("components"));
            }
            default -> throw new JsonParseException("no Fabric form for the ingredient " + ingredient);
        }
        return converted;
    }

    /** Items as a tag file names them, in the words of an ingredient. */
    private static JsonElement items(JsonElement items) {
        if (items instanceof JsonArray list) {
            JsonArray converted = new JsonArray();
            list.forEach(item -> converted.add(items(item)));
            return converted;
        }
        String name = items.getAsString();
        JsonObject converted = new JsonObject();
        converted.addProperty(name.startsWith("#") ? "tag" : "item", name.startsWith("#") ? name.substring(1) : name);
        return converted;
    }

    /** Vanilla's bucket with the fluid over it, for {@code MaskedFluidItemModel}. */
    private static JsonObject bucket(JsonObject model) {
        fields(model, "loader", "parent", "fluid", "flip_gas");
        if (!text(model, "parent").equals("neoforge:item/bucket")) {
            throw new JsonParseException("no Fabric form for a fluid container that looks like " + text(model, "parent"));
        }
        JsonObject textures = new JsonObject();
        textures.addProperty("base", "minecraft:item/bucket");
        textures.addProperty("mask", "forgeweave:item/mask/bucket_fluid");
        JsonObject converted = new JsonObject();
        converted.addProperty("parent", "minecraft:item/generated");
        converted.addProperty("loader", "forgeweave:masked_fluid");
        converted.add("fluid", model.get("fluid"));
        converted.add("textures", textures);
        return converted;
    }

    /**
     * The fluid of a recipe that casts an ingot. {@code StorageAdapters} trades these with other mods by the ingot.
     * Clay and dirt go in the same cast, but they make a brick and are no metal.
     */
    static Optional<String> ingotMetal(JsonObject recipe) {
        return recipe.has("cast") && recipe.get("cast").isJsonObject()
                && text(recipe.getAsJsonObject("cast"), "item").equals("forgeweave:cast_ingot") && recipe.get("amount").getAsInt() == INGOT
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
