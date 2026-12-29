package dev.gkissel.forgeweave.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.FileNotFoundAction;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.material.CommonTagCondition;
import dev.gkissel.forgeweave.material.ItemRegisteredCondition;

/**
 * Issue #995 (D-M8-16, D-M8-13): a {@code neoforge:conditions} predicate reading one of the {@code
 * compat} toggles {@link ForgeweaveConfig#CREATE_RECIPES}, {@link
 * ForgeweaveConfig#IMMERSIVE_ENGINEERING_RECIPES}, {@link ForgeweaveConfig#ENDER_IO_RECIPES},
 * {@link ForgeweaveConfig#POWAH_HEAT_SOURCES} and (issue #998) {@link
 * ForgeweaveConfig#ELEMENTARIUM_MATERIALS} gate, or one of the two material groups of
 * issue #1336 -- {@code {"type": "forgeweave:compat_toggle", "toggle": "createRecipes"}}. The
 * advancement tree also names the content toggles its steps belong to.
 *
 * <p>None of the four rows this issue generates is Forgeweave's own recipe type (they are {@code
 * create:mixing}, {@code immersiveengineering:arc_furnace}, {@code enderio:alloy_smelting} and a
 * Powah {@code data_maps} value), so none of them has a Forgeweave-owned lookup site to filter at the
 * way {@code ENABLE_CLAY_CASTS} filters {@link dev.gkissel.forgeweave.casting.CastingRecipe#matches}
 * or {@code DRACONIC_FUSION} filters {@code ForgeweaveDraconicCompat#acceptsFusionCatalyst}. This
 * condition is the smallest thing that reaches the same "off means the row does not resolve"
 * contract for a row Forgeweave does not own the matching code for -- one class, reused by all four
 * toggles, evaluated by NeoForge's own generic conditional-JSON loader (the same one every {@code
 * neoforge:mod_loaded} row in this codebase already goes through), not a bespoke parallel system.
 *
 * <h2>Why {@code test} does not simply call {@link ForgeweaveConfig#enabled}</h2>
 *
 * <p>Conditions run as part of the very first {@code ReloadableServerResources} build, which happens
 * while the server's {@code WorldStem} is created -- before {@code MinecraftServer.spin} constructs
 * the server object {@code ServerLifecycleHooks#handleServerAboutToStart} is called on, and it is
 * that call that loads {@code ModConfigSpec.Type.SERVER} configs (confirmed against NeoForge 21.1
 * source, PR #1028 review). So on every boot, {@link ForgeweaveConfig#loaded()} is still {@code
 * false} the first time this condition is asked anything, and {@link ForgeweaveConfig#enabled}'s
 * permissive-when-unloaded fallback would always answer {@code true} regardless of what a pack's
 * file actually says -- the toggle would only take effect after a manual {@code /reload} once the
 * spec catches up. {@link #readToggleFromDisk} is the fix: when the spec is not loaded yet, read
 * {@code compat.<toggle>} straight out of {@code config/forgeweave/compat-server.toml} with the same
 * night-config TOML parser {@link ForgeweaveConfigMigration} already uses, rather than trusting a
 * spec that has not opened the file yet. A missing file, a missing key, or a parse failure all mean
 * the declared default, {@code true} -- consistent with {@link ForgeweaveConfig#enabled}'s own
 * permissive-when-unknown contract, and safe because nothing here holds state (see below).
 *
 * <p><b>Known limit:</b> this only reads the global {@code config/forgeweave/compat-server.toml}. A
 * per-world {@code serverconfig/forgeweave/compat-server.toml} override -- the second path {@code
 * ConfigTracker.loadConfigs} also accepts -- is not visible yet at this point in startup either (the
 * save is not open), so a world-specific override of one of these four toggles is not honoured on
 * the very first datapack load, only after a subsequent {@code /reload}. No pack in this codebase
 * uses a per-world compat override today, and building a second loader for a case nothing exercises
 * is exactly the "conditional-recipe machinery" this class's own first paragraph already declines.
 *
 * <p>Off is inert, not destructive, the same as every other {@code compat} toggle: nothing here holds
 * state, so a row that stops resolving loses nothing, and it resolves again the moment the toggle
 * returns and the datapack reloads.
 */
public record ForgeweaveConfigCondition(String toggle) implements ICondition {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final Map<String, ModConfigSpec.BooleanValue> TOGGLES = Map.ofEntries(
            Map.entry("createRecipes", ForgeweaveConfig.CREATE_RECIPES),
            Map.entry("immersiveEngineeringRecipes", ForgeweaveConfig.IMMERSIVE_ENGINEERING_RECIPES),
            Map.entry("enderIoRecipes", ForgeweaveConfig.ENDER_IO_RECIPES),
            Map.entry("powahHeatSources", ForgeweaveConfig.POWAH_HEAT_SOURCES),
            // Issue #998 (D-M8-19): the same trap this class's own javadoc explains -- Elementarium's
            // presets are a datapack registry, loaded before ForgeweaveConfig.loaded() is ever true, so
            // ElementariumEnabledCondition (this issue's first attempt) always fell through to
            // ForgeweaveConfig#enabled's permissive default and the toggle never took effect. Folded
            // into this class instead of keeping a second one-off condition around.
            Map.entry("elementariumMaterials", ForgeweaveConfig.ELEMENTARIUM_MATERIALS),
            // #993 (D-M8-15): the nucleosynthesizing row is mekanism:nucleosynthesizing, Mekanism's
            // own recipe type, so it has no Forgeweave-owned lookup site to filter at either.
            Map.entry("mekanismModules", ForgeweaveConfig.MEKANISM_MODULES),
            // Issue #1728 (D-M8-30): the rows that make dust, which are Occultism's own crushing type.
            Map.entry("occultismRituals", ForgeweaveConfig.OCCULTISM_RITUALS),
            // Issue #1336 (D-M8-28): the two material groups, for the rows in other mods' machines that
            // make one of their metals. These two live in content-server.toml.
            Map.entry("modernMaterials", ForgeweaveConfig.MODERN_MATERIALS),
            Map.entry("trackBMaterials", ForgeweaveConfig.TRACK_B_MATERIALS),
            // The content families and worldgen the advancement tree gates its steps on
            // (ForgeweaveAdvancementProvider): vanilla loads advancements with the other datapack files.
            Map.entry("meleeWeapons", ForgeweaveConfig.MELEE_WEAPONS),
            Map.entry("rangedWeapons", ForgeweaveConfig.RANGED_WEAPONS),
            Map.entry("armor", ForgeweaveConfig.ARMOR),
            Map.entry("gadgets", ForgeweaveConfig.GADGETS),
            Map.entry("smeltery", ForgeweaveConfig.SMELTERY),
            Map.entry("modifiers", ForgeweaveConfig.MODIFIERS),
            Map.entry("toolLeveling", ForgeweaveConfig.TOOL_LEVELING),
            Map.entry("genTrackBOres", ForgeweaveConfig.GEN_TRACK_B_ORES),
            Map.entry("energizedTank", ForgeweaveConfig.ENERGIZED_TANK),
            Map.entry("searedCaster", ForgeweaveConfig.SEARED_CASTER));

    public static final MapCodec<ForgeweaveConfigCondition> CODEC = RecordCodecBuilder.mapCodec(instance -> instance
            .group(Codec.STRING.fieldOf("toggle").forGetter(ForgeweaveConfigCondition::toggle))
            .apply(instance, ForgeweaveConfigCondition::new));

    public static final DeferredRegister<MapCodec<? extends ICondition>> CONDITION_CODECS =
            DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, Forgeweave.MODID);

    public static final DeferredHolder<MapCodec<? extends ICondition>, MapCodec<ForgeweaveConfigCondition>> COMPAT_TOGGLE =
            CONDITION_CODECS.register("compat_toggle", () -> CODEC);

    /** Issue #1250: registered here because this is the mod's one condition register. */
    public static final DeferredHolder<MapCodec<? extends ICondition>, MapCodec<CommonTagCondition>> COMMON_TAG_FILLED =
            CONDITION_CODECS.register("common_tag_filled", () -> CommonTagCondition.CODEC);

    public static final DeferredHolder<MapCodec<? extends ICondition>, MapCodec<ItemRegisteredCondition>> ITEM_REGISTERED =
            CONDITION_CODECS.register("item_registered", () -> ItemRegisteredCondition.CODEC);

    @Override
    public boolean test(IContext context) {
        if (!TOGGLES.containsKey(toggle)) {
            throw new IllegalArgumentException("unknown forgeweave compat toggle: " + toggle);
        }
        if (ForgeweaveConfig.loaded()) {
            return ForgeweaveConfig.enabled(TOGGLES.get(toggle));
        }
        return readToggleFromDisk(FMLPaths.CONFIGDIR.get(), toggle);
    }

    /**
     * {@code <section>.<toggle>} out of {@code <configDir>/forgeweave/<section>-server.toml}, where the
     * section is {@code compat}, {@code content} or {@code worldgen}. Read directly because the spec
     * has not loaded that file yet (see this class's own javadoc). Package-private and taking {@code configDir} as a parameter, rather than reading {@link FMLPaths#CONFIGDIR}
     * itself, purely so a test can point it at a temporary directory instead of the real one.
     */
    static boolean readToggleFromDisk(Path configDir, String toggle) {
        List<String> path = TOGGLES.get(toggle).getPath();
        // Issue #1336: general.classic forces the toggle off here too, the same as ForgeweaveConfig#enabled.
        boolean classicOff = ForgeweaveConfig.CLASSIC_OFF.stream().anyMatch(value -> value.getPath().equals(path))
                && readBooleanFromDisk(configDir, "general-server.toml", List.of("general", "classic"), false);
        return !classicOff && readBooleanFromDisk(configDir, path.getFirst() + "-server.toml", path, true);
    }

    /** One boolean out of {@code <configDir>/forgeweave/<fileName>}, or {@code fallback} if it cannot be read. */
    private static boolean readBooleanFromDisk(Path configDir, String fileName, List<String> path, boolean fallback) {
        Path file = configDir.resolve(ForgeweaveConfigMigration.FOLDER).resolve(fileName);
        if (!Files.isRegularFile(file)) {
            return fallback;
        }
        try {
            CommentedConfig config = TomlFormat.instance().createParser().parse(file, FileNotFoundAction.THROW_ERROR);
            return config.get(path) instanceof Boolean bool ? bool : fallback;
        } catch (RuntimeException failure) {
            LOGGER.error("Could not read {} from {} before the config spec loaded; treating it as {}",
                    String.join(".", path), file, fallback, failure);
            return fallback;
        }
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }

    @Override
    public String toString() {
        return "forgeweave:compat_toggle(\"" + toggle + "\")";
    }
}
