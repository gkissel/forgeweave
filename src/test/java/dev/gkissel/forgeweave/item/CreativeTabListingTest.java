package dev.gkissel.forgeweave.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import net.neoforged.neoforge.common.ModConfigSpec;

import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.config.LoadedServerConfig;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab.Listing;

/**
 * Which options make the creative tabs stale (issue #1491). {@code ForgeweaveCreativeTabGameTests} covers
 * what happens to the tabs then, but a test server never loads the client config, so its two options are
 * only covered here.
 */
class CreativeTabListingTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach
    void loadConfig() throws ReflectiveOperationException {
        LoadedServerConfig.load();
        LoadedServerConfig.load(ForgeweaveClientConfig.SPEC);
    }

    @AfterEach
    void unloadConfig() {
        ForgeweaveClientConfig.SPEC.acceptConfig(null);
        LoadedServerConfig.unload();
    }

    @Test
    void everyOptionThatHidesContentChangesTheListing() {
        for (ModConfigSpec.BooleanValue option : List.of(ForgeweaveConfig.CLASSIC, ForgeweaveConfig.HARVEST_TOOLS,
                ForgeweaveConfig.MELEE_WEAPONS, ForgeweaveConfig.RANGED_WEAPONS, ForgeweaveConfig.ARMOR,
                ForgeweaveConfig.GADGETS, ForgeweaveConfig.MODIFIER_WORKTABLE, ForgeweaveConfig.SEARED_CASTER,
                ForgeweaveConfig.BORDERLESS_GLASS, ForgeweaveConfig.DECORATIVE_SEARED_BLOCKS, ForgeweaveConfig.SEARED_LOOKS,
                ForgeweaveConfig.MODERN_MATERIALS, ForgeweaveConfig.TRACK_B_MATERIALS,
                ForgeweaveClientConfig.LIST_ALL_PART_MATERIALS, ForgeweaveClientConfig.LIST_ALL_TABLE_VARIANTS)) {
            Listing before = Listing.now();
            boolean value = option.get();
            option.set(!value);
            assertNotEquals(before, Listing.now(), () -> option.getPath() + " must change the listing");
            option.set(value);
            assertEquals(before, Listing.now(), () -> option.getPath() + " set back must restore it");
        }
    }

    @Test
    void anOptionNoTabReadsLeavesTheListingAlone() {
        for (ModConfigSpec.BooleanValue option : List.of(ForgeweaveConfig.TOOL_LEVELING, ForgeweaveConfig.DRACONIC_FUSION,
                ForgeweaveClientConfig.EXTRA_TOOLTIPS, ForgeweaveClientConfig.TRAIT_FEEDBACK)) {
            Listing before = Listing.now();
            option.set(!option.get());
            assertEquals(before, Listing.now(), () -> option.getPath() + " must not change the listing");
        }
    }

    /** A toggle the preset already forces off hides nothing more, so switching it under classic changes nothing. */
    @Test
    void aToggleClassicForcesOffChangesNothingUnderClassic() {
        ForgeweaveConfig.CLASSIC.set(true);
        Listing before = Listing.now();
        ForgeweaveConfig.ARMOR.set(false);
        assertEquals(before, Listing.now());
    }
}
