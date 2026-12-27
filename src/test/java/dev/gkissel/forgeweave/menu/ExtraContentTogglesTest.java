package dev.gkissel.forgeweave.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.registries.DeferredHolder;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.config.LoadedServerConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Issue #1336: {@code modifierWorktable} and {@code borderlessGlass}, #986's {@code searedCaster} and
 * #1476's {@code decorativeSearedBlocks},
 * on, off and under classic, at
 * {@link ContentFamilies#itemEnabled}, plus the generated recipes that carry the gate. Runs against
 * in-memory configs, which are unloaded again after each test because the specs are static.
 */
class ExtraContentTogglesTest {

    private static Path recipes() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir.resolve("src/generated/resources/data/forgeweave/recipe");
            }
        }
        throw new AssertionError("could not locate the project root");
    }

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach
    void loadDefaults() throws ReflectiveOperationException {
        LoadedServerConfig.load();
    }

    @AfterEach
    void unload() {
        LoadedServerConfig.unload();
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
    void allAreOnByDefaultAndHideNothing() {
        assertTrue(ForgeweaveConfig.SEARED_CASTER.get());
        assertTrue(ForgeweaveConfig.MODIFIER_WORKTABLE.get());
        assertTrue(ForgeweaveConfig.BORDERLESS_GLASS.get());
        assertTrue(ForgeweaveConfig.CLEAR_GLASS_PANES.get());
        assertTrue(ForgeweaveConfig.DECORATIVE_SEARED_BLOCKS.get());
        assertTrue(ForgeweaveConfig.SEARED_LOOKS.get());
        assertEquals(List.of(), hidden());
    }

    @Test
    void theWorktableToggleHidesTheWorktableAlone() {
        ForgeweaveConfig.MODIFIER_WORKTABLE.set(false);
        assertEquals(List.of(ForgeweaveItems.MODIFIER_WORKTABLE.get()), hidden());
    }

    @Test
    void theCasterToggleHidesBothCastersAndTheHub() {
        ForgeweaveConfig.SEARED_CASTER.set(false);
        assertEquals(List.of(ForgeweaveItems.SEARED_CASTER.get(), ForgeweaveItems.ALLOY_CASTER.get(),
                ForgeweaveItems.CASTER_HUB.get()), hidden());
    }

    @Test
    void theDecorativeSearedToggleHidesTheThirteenAlone() {
        ForgeweaveConfig.DECORATIVE_SEARED_BLOCKS.set(false);
        assertEquals(13, ForgeweaveBlocks.DECORATIVE_SEARED.size());
        assertEquals(ForgeweaveBlocks.DECORATIVE_SEARED.stream().<Item>map(block -> block.get().asItem()).toList(), hidden());
    }

    /** The blocks themselves stay: only a stack that keeps a look goes. */
    @Test
    void theLooksToggleHidesTheLooksAndNoBlock() {
        ItemStack plain = new ItemStack(ForgeweaveItems.SEARED_BRICKS.get());
        ItemStack nether = SearedLook.KEPT_NETHER.on(plain.copy());
        assertTrue(ContentFamilies.itemEnabled(nether));
        ForgeweaveConfig.SEARED_LOOKS.set(false);
        assertEquals(List.of(), hidden());
        assertTrue(ContentFamilies.itemEnabled(plain));
        assertFalse(ContentFamilies.itemEnabled(nether));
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

    /** Issue #1494. */
    @Test
    void thePaneToggleHidesAllSeventeenPanesAndNoGlassBlock() {
        ForgeweaveConfig.CLEAR_GLASS_PANES.set(false);
        List<Item> hidden = hidden();
        assertEquals(17, hidden.size(), hidden.toString());
        assertTrue(hidden.stream().allMatch(item -> path(item).endsWith("clear_glass_pane")), hidden.toString());
    }

    @Test
    void classicHidesThemWithoutChangingAnyOption() {
        ForgeweaveConfig.CLASSIC.set(true);
        assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.SEARED_CASTER.get()));
        assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.ALLOY_CASTER.get()));
        assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.CASTER_HUB.get()));
        assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.MODIFIER_WORKTABLE.get()));
        assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.BORDERLESS_CLEAR_GLASS.get()));
        assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.CLEAR_GLASS_PANE.get()));
        assertFalse(ContentFamilies.itemEnabled(ForgeweaveBlocks.SEARED_RUNES.get().asItem()));
        assertTrue(ContentFamilies.itemEnabled(ForgeweaveItems.SEARED_CREEPER.get()));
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
        int caster = 0;
        int panes = 0;
        int seared = 0;
        Set<String> decorative = ForgeweaveBlocks.DECORATIVE_SEARED.stream()
                .map(block -> block.getId().toString()).collect(Collectors.toSet());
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
                } else if (id.endsWith("clear_glass_pane")) {
                    assertEquals("forgeweave:gated_shaped", type, file.toString());
                    panes++;
                } else if (id.equals("forgeweave:modifier_worktable")) {
                    assertEquals("forgeweave:gated_shaped", type, file.toString());
                    worktable++;
                } else if (id.equals("forgeweave:seared_caster") || id.equals("forgeweave:alloy_caster")
                        || id.equals("forgeweave:caster_hub")) {
                    assertEquals("forgeweave:gated_shaped", type, file.toString());
                    caster++;
                } else if (decorative.contains(id)) {
                    assertTrue(type.startsWith("forgeweave:gated_"), file.toString());
                    seared++;
                }
            }
        }
        assertEquals(68, glass, "two ways into each of the 34 borderless glasses");
        assertEquals(33, panes, "blocks into each of the 17 panes, and a dye into each of the 16 stained ones");
        assertEquals(1, worktable);
        assertEquals(3, caster, "both Casters and the Hub");
        assertEquals(26, seared, "one stonecutting and one crafting recipe for each decorative seared block");
    }
}
