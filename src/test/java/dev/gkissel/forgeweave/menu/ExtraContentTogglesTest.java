package dev.gkissel.forgeweave.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;

import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Issue #1336: {@code modifierWorktable} and {@code borderlessGlass}, on, off and under classic, at
 * {@link ContentFamilies#itemEnabled}, plus the generated recipes that carry the gate. Runs against
 * in-memory configs, which are unloaded again after each test because the specs are static.
 */
class ExtraContentTogglesTest {

    private static final List<ModConfigSpec> SPECS = List.of(ForgeweaveConfig.GENERAL_SPEC,
            ForgeweaveConfig.CONTENT_SPEC, ForgeweaveConfig.COMPAT_SPEC, ForgeweaveConfig.WORLDGEN_SPEC);

    private static Path recipes() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir.resolve("src/generated/resources/data/forgeweave/recipe");
            }
        }
        throw new AssertionError("could not locate the project root");
    }

    /** FML's own config holder: package-private, and the only class its sealed interface permits. */
    private static IConfigSpec.ILoadedConfig inMemory(CommentedConfig config) throws ReflectiveOperationException {
        Constructor<?> constructor = Class.forName("net.neoforged.fml.config.LoadedConfig")
                .getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
        constructor.setAccessible(true);
        return (IConfigSpec.ILoadedConfig) constructor.newInstance(config, null, null);
    }

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach
    void loadDefaults() throws ReflectiveOperationException {
        for (ModConfigSpec spec : SPECS) {
            CommentedConfig config = CommentedConfig.inMemory();
            spec.correct(config);
            spec.acceptConfig(inMemory(config));
        }
    }

    @AfterEach
    void unload() {
        SPECS.forEach(spec -> spec.acceptConfig(null));
    }

    /** Every registered item the current config hides. */
    private static List<Item> hidden() {
        return ForgeweaveItems.ITEMS.getEntries().stream()
                .<Item>map(DeferredHolder::get)
                .filter(item -> !ContentFamilies.itemEnabled(item))
                .toList();
    }

    private static String path(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    @Test
    void bothAreOnByDefaultAndHideNothing() {
        assertTrue(ForgeweaveConfig.MODIFIER_WORKTABLE.get());
        assertTrue(ForgeweaveConfig.BORDERLESS_GLASS.get());
        assertEquals(List.of(), hidden());
    }

    @Test
    void theWorktableToggleHidesTheWorktableAlone() {
        ForgeweaveConfig.MODIFIER_WORKTABLE.set(false);
        assertEquals(List.of(ForgeweaveItems.MODIFIER_WORKTABLE.get()), hidden());
    }

    @Test
    void theGlassToggleHidesAllThirtyFourBorderlessGlassesAndNoOrdinaryOne() {
        ForgeweaveConfig.BORDERLESS_GLASS.set(false);
        List<Item> hidden = hidden();
        assertEquals(34, hidden.size(), hidden.toString());
        assertEquals(17, hidden.stream().filter(item -> path(item).contains("glinting")).count());
        assertTrue(hidden.stream().allMatch(item -> path(item).contains("borderless")), hidden.toString());
        assertFalse(hidden.contains(ForgeweaveItems.CLEAR_GLASS.get()));
    }

    @Test
    void classicHidesBothWithoutChangingEitherOption() {
        ForgeweaveConfig.CLASSIC.set(true);
        assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.MODIFIER_WORKTABLE.get()));
        assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.BORDERLESS_CLEAR_GLASS.get()));
        assertTrue(ContentFamilies.itemEnabled(ForgeweaveItems.CLEAR_GLASS.get()));
        assertTrue(ForgeweaveConfig.MODIFIER_WORKTABLE.get() && ForgeweaveConfig.BORDERLESS_GLASS.get());

        ForgeweaveConfig.CLASSIC.set(false);
        assertEquals(List.of(), hidden());
    }

    /** A recipe that makes a gated item under a plain vanilla type would ignore the toggle. */
    @Test
    void everyRecipeForAGatedItemIsAGatedRecipe() throws IOException {
        int glass = 0;
        int worktable = 0;
        try (Stream<Path> files = Files.walk(recipes())) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                JsonObject recipe = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (!(recipe.get("result") instanceof JsonObject result) || !result.has("id")) {
                    continue;
                }
                String id = result.get("id").getAsString();
                String type = recipe.get("type").getAsString();
                if (id.endsWith("borderless_clear_glass")) {
                    assertEquals("forgeweave:gated_stonecutting", type, file.toString());
                    glass++;
                } else if (id.equals("forgeweave:modifier_worktable")) {
                    assertEquals("forgeweave:gated_shaped", type, file.toString());
                    worktable++;
                }
            }
        }
        assertEquals(68, glass, "two ways into each of the 34 borderless glasses");
        assertEquals(1, worktable);
    }
}
