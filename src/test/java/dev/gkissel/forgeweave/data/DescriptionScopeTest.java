package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;
import dev.gkissel.forgeweave.trait.TraitFamilies;

/**
 * Issue #1351: a description has to match the item kinds its effect reaches. {@link
 * DescriptionStyleTest} checks that a description states a number; this checks who the number is for.
 */
class DescriptionScopeTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /**
     * {@code Trait#afterHit} and {@code Trait#attackDurabilityBonus} run on a melee hit, on a shuriken's
     * and on an arrow's (issue #1600), so a description that says "melee" is wrong on a bow.
     */
    @Test
    void aTraitThatWorksOnEveryHitDoesNotSayMelee() throws Exception {
        JsonObject lang = lang();
        TreeSet<String> wrong = new TreeSet<>();
        int checked = 0;
        for (Map.Entry<ResourceLocation, Trait> entry : javaTraits().entrySet()) {
            if (!overrides(entry.getValue(), "afterHit") && !overrides(entry.getValue(), "attackDurabilityBonus")) {
                continue;
            }
            checked++;
            if (lang.get(TraitFamilies.langBase(entry.getKey()) + ".description").getAsString().contains("melee")) {
                wrong.add(entry.getKey().getPath());
            }
        }
        assertTrue(checked > 10, "expected the traits with a hook on the hit, found " + checked);
        assertEquals(new TreeSet<String>(), wrong, "these traits work on arrow and shuriken hits too");
    }

    /** Alien's three stats do not all reach every kind that can carry it: the case issue #1351 opened with. */
    @Test
    void alienSaysWhatArmorGets() throws IOException {
        for (String id : List.of("alien", "alien2")) {
            assertTrue(description(id).contains("Armor and shields gain only the durability"), id);
        }
    }

    /** These three run on {@code EffectOnSelfOnHit}, so the buff is the wielder's. */
    @Test
    void anOnHitBuffIsPromisedToTheWielder() throws IOException {
        for (String id : List.of("amberflow", "emberwake", "sparkforge")) {
            assertTrue(description(id).contains("grants the wielder") || description(id).contains("grant the wielder"), id);
        }
    }

    private static boolean overrides(Trait trait, String method) {
        return Arrays.stream(trait.getClass().getDeclaredMethods()).map(Method::getName).anyMatch(method::equals);
    }

    private static String description(String trait) throws IOException {
        return lang().get("trait.forgeweave." + trait + ".description").getAsString();
    }

    private static JsonObject lang() throws IOException {
        return JsonParser.parseString(Files.readString(LocalizationAuditTest.projectRoot()
                .resolve("src/generated/resources/assets/forgeweave/lang/en_us.json"), StandardCharsets.UTF_8))
                .getAsJsonObject();
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, Trait> javaTraits() throws Exception {
        var field = ForgeweaveTraits.class.getDeclaredField("REGISTRY");
        field.setAccessible(true);
        return (Map<ResourceLocation, Trait>) field.get(null);
    }
}
