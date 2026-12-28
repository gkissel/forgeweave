package dev.gkissel.forgeweave.fabric.convert;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * Writes the Fabric form of every resource that says something only NeoForge reads. The files in
 * {@code src/main/resources} and {@code src/generated/resources} stay the one source for both loaders, and
 * the Fabric build runs this over them, so nothing it writes is committed and the NeoForge jar does not
 * change. {@code docs/fabric-data.md} has the reasons and what each form becomes.
 *
 * <p>It fails on any {@code neoforge:} name it has no Fabric form for, so a new one cannot reach the Fabric
 * jar and be ignored there.
 */
public final class FabricResources {
    private static final String NEOFORGE = "neoforge:";
    private static final String CONDITIONS = "neoforge:conditions";
    private static final String INGREDIENT = "neoforge:ingredient_type";
    private static final String OVERLAYS = "neoforge:overlays";
    private static final String FLUID_CONTAINER = "neoforge:fluid_container";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** NeoForge types that only need another name: the two loaders read the same fields. */
    private static final Map<String, String> RENAMED = Map.of("neoforge:add_features", "fabric:add_features");

    private FabricResources() {}

    /** {@code <output folder> <resource folder>...}: writes each file whose Fabric form differs. */
    public static void main(String[] args) throws IOException {
        Path output = Path.of(args[0]);
        for (String root : List.of(args).subList(1, args.length)) {
            convertAll(Path.of(root), output);
            writeIngotMetals(Path.of(root), output);
        }
    }

    /**
     * The fluids that come out as an ingot at 144 mB, read off the casting recipes. Other Fabric mods count a
     * ninth of a bucket to an ingot, and {@code StorageAdapters} converts these where they meet ours.
     */
    static JsonObject ingotMetals(Path root) throws IOException {
        Path recipes = root.resolve("data/forgeweave/forgeweave/casting_recipe");
        TreeSet<String> metals = new TreeSet<>();
        if (Files.isDirectory(recipes)) {
            try (Stream<Path> files = Files.list(recipes)) {
                for (Path file : files.filter(file -> file.getFileName().toString().startsWith("ingot_")).toList()) {
                    JsonObject recipe = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                    if (recipe.get("amount").getAsInt() == 144) {
                        metals.add(recipe.get("fluid").getAsString());
                    }
                }
            }
        }
        JsonArray values = new JsonArray();
        for (String metal : metals) {
            values.add(optional(metal));
            values.add(optional("#c:" + metal.substring(metal.indexOf(':') + 1)));
        }
        JsonObject tag = new JsonObject();
        tag.add("values", values);
        return tag;
    }

    private static JsonObject optional(String id) {
        JsonObject entry = new JsonObject();
        entry.addProperty("id", id);
        entry.addProperty("required", false);
        return entry;
    }

    private static void writeIngotMetals(Path root, Path output) throws IOException {
        JsonObject tag = ingotMetals(root);
        if (!tag.getAsJsonArray("values").isEmpty()) {
            Path written = output.resolve("data/forgeweave/tags/fluid/ingot_metals.json");
            Files.createDirectories(written.getParent());
            Files.writeString(written, GSON.toJson(tag) + "\n");
        }
    }

    static void convertAll(Path root, Path output) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            files.filter(Files::isRegularFile).parallel().forEach(file -> {
                try {
                    convertFile(root, file, output);
                } catch (IOException failure) {
                    throw new UncheckedIOException(failure);
                }
            });
        }
    }

    private static void convertFile(Path root, Path file, Path output) throws IOException {
        String path = root.relativize(file).toString().replace('\\', '/');
        Optional<String> target = path(path);
        if (target.isEmpty() || !path.endsWith(".json") && !path.endsWith(".mcmeta")) {
            return;
        }
        String text = Files.readString(file);
        if (!text.contains(NEOFORGE) && !path.contains("/blockstates/")) {
            return;
        }
        JsonElement source = JsonParser.parseString(text);
        JsonElement converted = convert(path, source);
        if (converted.equals(source) && target.get().equals(path)) {
            return;
        }
        Path written = output.resolve(target.get());
        Files.createDirectories(written.getParent());
        Files.writeString(written, GSON.toJson(converted) + "\n");
    }

    /**
     * Where a resource goes in the Fabric jar, or empty when Fabric has no use for it. Fabric keeps
     * datapack biome modifiers in a registry of its own. The loot modifiers are {@code ForgeweaveFabricLoot},
     * the data map is {@code FluidTemperatures}, and the partner datapacks are for mods with no Fabric build.
     */
    static Optional<String> path(String path) {
        if (path.startsWith("data/neoforge/") || path.startsWith("datapacks/")
                || path.startsWith("data/forgeweave/loot_modifiers/")) {
            return Optional.empty();
        }
        return Optional.of(path.replace("/neoforge/biome_modifier/", "/fabric/biome_modifier/"));
    }

    static JsonElement convert(String path, JsonElement source) {
        JsonElement converted = convert(source);
        if (path.contains("/blockstates/")) {
            nameBlockStateTypes(converted);
        }
        requireNoNeoForge(path, converted);
        return converted;
    }

    private static JsonElement convert(JsonElement source) {
        return switch (source) {
            case JsonObject object when object.has(INGREDIENT) -> ingredient(object);
            case JsonObject object when object.get("type") instanceof JsonPrimitive type
                    && type.getAsString().equals(FLUID_CONTAINER) -> bucket(object);
            case JsonObject object -> {
                JsonObject out = new JsonObject();
                object.entrySet().forEach(entry -> {
                    switch (entry.getKey()) {
                        case CONDITIONS -> out.add("fabric:load_conditions", conditions(entry.getValue()));
                        case OVERLAYS -> out.add("fabric:overlays", overlays(entry.getValue().getAsJsonObject()));
                        default -> out.add(entry.getKey(), convert(entry.getValue()));
                    }
                });
                yield out;
            }
            case JsonArray array -> {
                JsonArray out = new JsonArray();
                array.forEach(element -> out.add(convert(element)));
                yield out;
            }
            case JsonPrimitive value when value.isString() ->
                    new JsonPrimitive(RENAMED.getOrDefault(value.getAsString(), value.getAsString()));
            default -> source;
        };
    }

    /** Both loaders take a list and want all of it to pass. */
    private static JsonArray conditions(JsonElement source) {
        JsonArray out = new JsonArray();
        source.getAsJsonArray().forEach(condition -> out.add(condition(condition.getAsJsonObject())));
        return out;
    }

    /**
     * One condition. Fabric names the kind in {@code condition}, not {@code type}, and its mod and registry
     * checks take lists. {@code forgeweave:} conditions have the same id and fields on both loaders.
     *
     * <p>{@code neoforge:tag_empty} does not become a negated {@code fabric:tags_populated}: Fabric counts a
     * tag as populated once a file for it exists, and Forgeweave ships files for tags whose entries are all
     * optional. {@code forgeweave:tag_empty} looks at the entries, as NeoForge does.
     */
    static JsonObject condition(JsonObject source) {
        String type = source.get("type").getAsString();
        JsonObject out = new JsonObject();
        switch (type) {
            case "neoforge:or", "neoforge:and" -> {
                out.addProperty("condition", type.replace(NEOFORGE, "fabric:"));
                out.add("values", conditions(source.get("values")));
            }
            case "neoforge:not" -> {
                out.addProperty("condition", "fabric:not");
                out.add("value", condition(source.getAsJsonObject("value")));
            }
            case "neoforge:mod_loaded" -> {
                out.addProperty("condition", "fabric:all_mods_loaded");
                out.add("values", listOf(source.get("modid")));
            }
            case "neoforge:registered" -> {
                out.addProperty("condition", "fabric:registry_contains");
                if (source.has("registry")) {
                    out.add("registry", source.get("registry"));
                }
                out.add("values", listOf(source.get("value")));
            }
            case "neoforge:tag_empty" -> copyFields(source, out, "forgeweave:tag_empty");
            default -> {
                if (!type.startsWith("forgeweave:")) {
                    throw new IllegalArgumentException("no Fabric form for the condition " + type);
                }
                copyFields(source, out, type);
            }
        }
        return out;
    }

    private static void copyFields(JsonObject source, JsonObject out, String type) {
        out.addProperty("condition", type);
        source.entrySet().stream().filter(entry -> !entry.getKey().equals("type"))
                .forEach(entry -> out.add(entry.getKey(), entry.getValue()));
    }

    private static JsonObject ingredient(JsonObject source) {
        String type = source.get(INGREDIENT).getAsString();
        JsonObject out = new JsonObject();
        switch (type) {
            case "neoforge:compound" -> {
                out.addProperty("fabric:type", "forgeweave:any");
                out.add("ingredients", convert(source.get("children")));
            }
            case "neoforge:difference" -> {
                out.addProperty("fabric:type", "fabric:difference");
                out.add("base", convert(source.get("base")));
                out.add("subtracted", convert(source.get("subtracted")));
            }
            case "neoforge:components" -> {
                // Fabric has no strict form: it always allows other components on the item.
                if (source.has("strict") && source.get("strict").getAsBoolean()) {
                    throw new IllegalArgumentException("no Fabric form for a strict components ingredient");
                }
                out.addProperty("fabric:type", "fabric:components");
                out.add("base", convert(source.get("items")));
                out.add("components", source.get("components"));
            }
            default -> throw new IllegalArgumentException("no Fabric form for the ingredient " + type);
        }
        return out;
    }

    /**
     * A bucket: vanilla's empty one with the fluid over its opening, which {@code forgeweave:masked_fluid}
     * draws. NeoForge's model does both, and its mask is a texture of its own that the Fabric game lacks.
     */
    private static JsonObject bucket(JsonObject source) {
        JsonObject expected = new JsonObject();
        expected.addProperty("base", "minecraft:item/bucket");
        expected.addProperty("fluid", "neoforge:item/mask/bucket_fluid");
        if (source.size() != 3 || !expected.equals(source.get("textures"))) {
            throw new IllegalArgumentException("no Fabric form for the fluid container " + source);
        }
        JsonObject bucket = new JsonObject();
        bucket.addProperty("type", "minecraft:model");
        bucket.addProperty("model", "minecraft:item/bucket");
        JsonObject fluid = new JsonObject();
        fluid.addProperty("type", "forgeweave:masked_fluid");
        fluid.add("fluid", source.get("fluid"));
        fluid.addProperty("mask", "forgeweave:item/mask/bucket_fluid");
        JsonArray models = new JsonArray();
        models.add(bucket);
        models.add(fluid);
        JsonObject out = new JsonObject();
        out.addProperty("type", "minecraft:composite");
        out.add("models", models);
        return out;
    }

    /** Fabric takes one condition per overlay and no format range. */
    private static JsonObject overlays(JsonObject source) {
        JsonArray entries = new JsonArray();
        source.getAsJsonArray("entries").forEach(element -> {
            JsonObject entry = element.getAsJsonObject();
            JsonArray conditions = conditions(entry.get(CONDITIONS));
            JsonObject all = new JsonObject();
            all.addProperty("condition", "fabric:and");
            all.add("values", conditions);
            JsonObject out = new JsonObject();
            out.add("condition", conditions.size() == 1 ? conditions.get(0) : all);
            out.add("directory", entry.get("directory"));
            entries.add(out);
        });
        JsonObject out = new JsonObject();
        out.add("entries", entries);
        return out;
    }

    /** A blockstate names a custom model type in {@code type} on NeoForge and in {@code fabric:type} on Fabric. */
    private static void nameBlockStateTypes(JsonElement element) {
        if (element instanceof JsonArray array) {
            array.forEach(FabricResources::nameBlockStateTypes);
        } else if (element instanceof JsonObject object) {
            if (object.get("type") instanceof JsonPrimitive type) {
                object.remove("type");
                object.add("fabric:type", type);
            }
            object.entrySet().forEach(entry -> nameBlockStateTypes(entry.getValue()));
        }
    }

    private static JsonArray listOf(JsonElement value) {
        JsonArray list = new JsonArray();
        list.add(value);
        return list;
    }

    private static void requireNoNeoForge(String path, JsonElement converted) {
        if (path.contains("/lang/")) {
            return;
        }
        int at = converted.toString().indexOf(NEOFORGE);
        if (at >= 0) {
            String text = converted.toString();
            throw new IllegalStateException(path + " still names a NeoForge type: "
                    + text.substring(at, Math.min(text.length(), at + 60)));
        }
    }
}
