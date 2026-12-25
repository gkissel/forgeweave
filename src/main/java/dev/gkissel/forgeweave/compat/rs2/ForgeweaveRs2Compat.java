package dev.gkissel.forgeweave.compat.rs2;

import java.util.List;
import java.util.function.BiFunction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * The half of Forgeweave's Refined Storage integration (issue #1330) that is safe to load without it. It
 * names no {@code com.refinedmods} type: {@link AutocrafterPatterns} does, and only {@link #register} reaches
 * it, which {@code Forgeweave} calls inside its {@code ModList} guard. {@code Rs2SourceIsolationTest} keeps
 * it that way.
 */
public final class ForgeweaveRs2Compat {

    /** Refined Storage's mod id, which the {@code ModList} guard goes by. */
    public static final String MODID = "refinedstorage";

    /** Every colour of Autocrafter. It has nothing in it without the mod. */
    private static final TagKey<Item> AUTOCRAFTERS =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, "autocrafters"));

    private static BiFunction<Level, BlockPos, List<PatternInputs>> patterns = (level, pos) -> List.of();

    /** Called only once Refined Storage is confirmed present. */
    public static void register() {
        patterns = AutocrafterPatterns::sentThrough;
    }

    /** Whether {@code state} is an Autocrafter. */
    public static boolean isAutocrafter(BlockState state) {
        return state.getBlock().asItem().builtInRegistryHolder().is(AUTOCRAFTERS);
    }

    /** What the Autocrafter at {@code pos} may hand over in one go, for itself and for those that order through it. */
    static List<PatternInputs> patternsSentThrough(Level level, BlockPos pos) {
        return patterns.apply(level, pos);
    }

    static boolean isEnabled() {
        return ForgeweaveConfig.enabled(ForgeweaveConfig.REFINED_STORAGE_AUTOCRAFTING);
    }

    private ForgeweaveRs2Compat() {}
}
