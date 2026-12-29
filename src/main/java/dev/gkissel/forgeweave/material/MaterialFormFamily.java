package dev.gkissel.forgeweave.material;

import java.util.Arrays;
import java.util.List;

import net.minecraft.network.chat.Component;

/**
 * The groups of {@link MaterialForm}s a pack can switch off (issue #1370), one toggle each in {@link
 * dev.gkissel.forgeweave.config.ForgeweaveStartupConfig}. A form names its family in its own
 * constructor, so it cannot be left without one or sit in two.
 *
 * <p>Ingots, nuggets, storage blocks and raw ores are not forms and have no toggle: casting, repair and
 * alloying need them.
 */
public enum MaterialFormFamily {
    DUSTS("dusts", "Dusts. Off also removes the recipes that grind Forgeweave ores and ingots into dust in the",
            "machines of Create, Immersive Engineering, Ender IO, Mekanism and Occultism."),
    SMALL_DUSTS("smallDusts", "Small dusts and tiny dusts."),
    PLATES("plates", "Plates and double plates. Off also removes the Create and Immersive Engineering pressing recipes."),
    RODS("rods", "Rods. Tool rods are tool parts and stay."),
    GEARS("gears", "Gears."),
    WIRES("wires", "Wires."),
    ORE_PROCESSING("oreProcessing", "Clumps, shards and dirty dusts, the steps of Mekanism's 3x and 4x ore processing.",
            "Off removes those recipes for Forgeweave ores.");

    private final String configKey;
    private final List<String> description;

    MaterialFormFamily(String configKey, String... description) {
        this.configKey = configKey;
        this.description = List.of(description);
    }

    /** The toggle's key in {@code config/forgeweave/forms-startup.toml}. */
    public String configKey() {
        return configKey;
    }

    /** The toggle's name on NeoForge's config screen, reused wherever a player reads about the family. */
    public Component displayName() {
        return Component.translatable("forgeweave.configuration." + configKey);
    }

    /** The toggle's comment lines in that file. */
    public List<String> description() {
        return description;
    }

    /** The forms this toggle covers. */
    public List<MaterialForm> forms() {
        return Arrays.stream(MaterialForm.values()).filter(form -> form.family() == this).toList();
    }
}
