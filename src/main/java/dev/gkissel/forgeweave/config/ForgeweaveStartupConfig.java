package dev.gkissel.forgeweave.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.FileNotFoundAction;
import com.electronwill.nightconfig.toml.TomlFormat;

import net.neoforged.fml.loading.FMLPaths;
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
 * <p>NeoForge does not sync this type. {@link MaterialFormsPayload} tells a joining client which families
 * the server registered, and the file's own comment says what happens when they differ.
 *
 * <p>{@link ForgeweaveConfig#CLASSIC} cannot reach these toggles. It lives in a server config, which is
 * not loaded yet when items register.
 */
public final class ForgeweaveStartupConfig {

    /** Under {@code config/}, next to the four server files. */
    public static final String FILE_NAME = ForgeweaveConfigMigration.FOLDER + "/forms-startup.toml";

    public static final ModConfigSpec SPEC;

    private static final String SECTION = "materialForms";

    private static final Map<MaterialFormFamily, ModConfigSpec.BooleanValue> FAMILIES = new EnumMap<>(MaterialFormFamily.class);

    private static Set<MaterialFormFamily> registered;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Which forms of its metals Forgeweave adds. All are on by default.",
                        "A form that is off is not registered: its items, its recipes and its creative tab entries are gone.",
                        "Restart the game after a change.",
                        "The server and its players can have different values:",
                        "- A form only the player has is hidden while they are on that server.",
                        "- A form only the server has keeps the player out. The game shows a screen that names it, with",
                        "  a button that turns it on in this file. The player restarts the game and joins again.",
                        "A server never turns a form off here, and nothing is written until the player clicks.",
                        "WARNING: turning a form off deletes its items from existing worlds as they load. Turning it",
                        "back on does not bring them back.",
                        "Ingots, nuggets, blocks and raw ores are always there.")
                .push(SECTION);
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
        return registered().contains(form.family());
    }

    /**
     * The families this game registered at startup. A later change to the file does not move this set,
     * because the items cannot change until the game restarts.
     */
    public static synchronized Set<MaterialFormFamily> registered() {
        if (registered == null) {
            Set<MaterialFormFamily> on = EnumSet.allOf(MaterialFormFamily.class);
            if (!DatagenModLoader.isRunningDataGen()) {
                on.removeIf(family -> !FAMILIES.get(family).get());
            }
            registered = Collections.unmodifiableSet(on);
        }
        return registered;
    }

    /** Whether the file has {@code family} on right now, so that it registers after a restart. */
    public static boolean isOnAfterRestart(MaterialFormFamily family) {
        return FAMILIES.get(family).getRaw();
    }

    /**
     * Turns {@code families} on in this player's own file, for the button on the mismatch screen. It takes
     * no value to write, so no caller can turn a family off: that would delete its items from the player's
     * own worlds.
     *
     * @throws RuntimeException when the file cannot be written
     */
    public static void turnOn(Collection<MaterialFormFamily> families) {
        Map<MaterialFormFamily, Boolean> current = new EnumMap<>(MaterialFormFamily.class);
        FAMILIES.forEach((family, value) -> current.put(family, value.getRaw()));
        // Saving writes every toggle, so pick up what the player edited by hand since startup first.
        Path file = FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
        if (Files.exists(file)) {
            current.putAll(read(TomlFormat.instance().createParser().parse(file, FileNotFoundAction.THROW_ERROR)));
        }
        withTurnedOn(current, families).forEach((family, on) -> FAMILIES.get(family).set(on));
        try {
            SPEC.save();
        } catch (RuntimeException e) {
            current.forEach((family, on) -> FAMILIES.get(family).set(on)); // the file still says this
            throw e;
        }
    }

    /** The toggles {@code file} sets. One that is missing or not a boolean is left out. */
    static Map<MaterialFormFamily, Boolean> read(UnmodifiableConfig file) {
        Map<MaterialFormFamily, Boolean> values = new EnumMap<>(MaterialFormFamily.class);
        for (MaterialFormFamily family : MaterialFormFamily.values()) {
            if (file.getRaw(List.of(SECTION, family.configKey())) instanceof Boolean on) {
                values.put(family, on);
            }
        }
        return values;
    }

    /** {@code current} with {@code families} on and every other toggle as it was. */
    static Map<MaterialFormFamily, Boolean> withTurnedOn(Map<MaterialFormFamily, Boolean> current,
            Collection<MaterialFormFamily> families) {
        Map<MaterialFormFamily, Boolean> next = new EnumMap<>(MaterialFormFamily.class);
        next.putAll(current);
        families.forEach(family -> next.put(family, true));
        return next;
    }

    private ForgeweaveStartupConfig() {}
}
