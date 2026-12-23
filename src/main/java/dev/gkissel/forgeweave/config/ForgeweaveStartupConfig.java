package dev.gkissel.forgeweave.config;

import java.util.EnumMap;
import java.util.Map;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.data.loading.DatagenModLoader;

import dev.gkissel.forgeweave.material.MaterialForm;
import dev.gkissel.forgeweave.material.MaterialFormFamily;

/**
 * {@code config/forgeweave/forms-startup.toml} (issue #1370): which {@link MaterialFormFamily}s get
 * registered at all.
 *
 * <p>This is a {@code STARTUP} config because every other type loads after the registries freeze. FML
 * reads a STARTUP file inside {@code registerConfig} itself, on a client, a dedicated server and in
 * datagen alike, so {@code Forgeweave}'s constructor has to register {@link #SPEC} before anything
 * loads {@code ForgeweaveItems}. Reading a toggle earlier than that throws.
 *
 * <p>NeoForge does not sync this type. See the file's own comment for what a mismatch does.
 *
 * <p>{@link ForgeweaveConfig#CLASSIC} cannot reach these toggles. It lives in a server config, which is
 * not loaded yet when items register.
 */
public final class ForgeweaveStartupConfig {

    /** Under {@code config/}, next to the four server files. */
    public static final String FILE_NAME = ForgeweaveConfigMigration.FOLDER + "/forms-startup.toml";

    public static final ModConfigSpec SPEC;

    private static final Map<MaterialFormFamily, ModConfigSpec.BooleanValue> FAMILIES = new EnumMap<>(MaterialFormFamily.class);

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Which forms of its metals Forgeweave adds. All are on by default.",
                        "A form that is off is not registered: its items, its recipes and its creative tab entries are gone.",
                        "Restart the game after a change.",
                        "The server and every client need the same values. A client that is missing a form the server",
                        "has cannot join. A client with a form the server lacks can join, but those items are fake",
                        "there: its creative tab shows them and the server sees an empty slot.",
                        "WARNING: turning a form off deletes its items from existing worlds as they load. Turning it",
                        "back on does not bring them back.",
                        "Ingots, nuggets, blocks and raw ores are always there.")
                .push("materialForms");
        for (MaterialFormFamily family : MaterialFormFamily.values()) {
            FAMILIES.put(family, builder.comment(family.description().toArray(String[]::new))
                    .gameRestart()
                    .define(family.configKey(), true));
        }
        builder.pop();
        SPEC = builder.build();
    }

    /**
     * Whether {@code form}'s items get registered. Always true in datagen: the committed output has to
     * hold every form, whatever the run folder's own file says.
     */
    public static boolean registers(MaterialForm form) {
        return DatagenModLoader.isRunningDataGen() || FAMILIES.get(form.family()).get();
    }

    private ForgeweaveStartupConfig() {}
}
