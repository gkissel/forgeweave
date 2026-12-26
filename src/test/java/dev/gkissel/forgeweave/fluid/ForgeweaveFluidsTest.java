package dev.gkissel.forgeweave.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.pathfinder.PathType;

import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.ExtendedFluidProperties;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Pins the nine molten metal fluids' temperatures against upstream 1.12's {@code
 * TinkerFluids#setupFluids} constants (docs/SCOPE.md M2 issue #92; NOTICE.md), and rose
 * gold/netherite/netherite scrap's maintainer-picked deviation values (see {@link
 * ForgeweaveFluids}'s class javadoc), on the {@code MoltenMetal} constants and on the fluids they
 * register.
 */
class ForgeweaveFluidsTest {

    /** Ported 1:1 from upstream's {@code TinkerFluids#setupFluids} (NOTICE.md); the last three have no 1.12 counterpart. */
    private static final Map<String, Integer> EXPECTED_TEMPERATURES = Map.of(
            "iron", 769,
            "copper", 542,
            "gold", 532,
            "cobalt", 950,
            "ardite", 860,
            "manyullyn", 1000,
            "rose_gold", 550,
            "netherite_scrap", 1100,
            "netherite", 1200);

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @ParameterizedTest
    @MethodSource("catalog")
    void temperatureIsQueryableAndMatchesExpected(String metalId, ForgeweaveFluids.MoltenMetal metal) {
        int expected = EXPECTED_TEMPERATURES.get(metalId);

        assertEquals(expected, metal.temperature(), metalId + "'s MoltenMetal.temperature() should match the expected constant");

        assertEquals(expected, FluidTemperatures.of(metal.still().get()), metalId + "'s registered fluid should answer the same temperature");
    }

    @Test
    void alloysRunHotterThanTheirComponents() {
        // Same pattern upstream uses (manyullyn 1000 > cobalt 950 / ardite 860): an alloy's
        // temperature is higher than either of its inputs, both for the ported and the deviated
        // fluids (see ForgeweaveFluids's class javadoc).
        assertTrue(ForgeweaveFluids.MANYULLYN.temperature() > ForgeweaveFluids.COBALT.temperature());
        assertTrue(ForgeweaveFluids.MANYULLYN.temperature() > ForgeweaveFluids.ARDITE.temperature());
        assertTrue(ForgeweaveFluids.NETHERITE.temperature() > ForgeweaveFluids.NETHERITE_SCRAP.temperature());
        assertTrue(ForgeweaveFluids.NETHERITE.temperature() > ForgeweaveFluids.GOLD.temperature());
    }

    private static Stream<Arguments> catalog() {
        return Stream.of(
                Arguments.of("iron", ForgeweaveFluids.IRON),
                Arguments.of("copper", ForgeweaveFluids.COPPER),
                Arguments.of("gold", ForgeweaveFluids.GOLD),
                Arguments.of("cobalt", ForgeweaveFluids.COBALT),
                Arguments.of("ardite", ForgeweaveFluids.ARDITE),
                Arguments.of("manyullyn", ForgeweaveFluids.MANYULLYN),
                Arguments.of("rose_gold", ForgeweaveFluids.ROSE_GOLD),
                Arguments.of("netherite_scrap", ForgeweaveFluids.NETHERITE_SCRAP),
                Arguments.of("netherite", ForgeweaveFluids.NETHERITE));
    }

    // ------------------------------------------------------------------ #285 fluid physics parity

    /**
     * #285: molten fluids need lava's entity hazard behavior -- both upstream generations do this
     * (1.12's {@code BlockMolten} extends {@code BlockTinkerFluid} with {@code Material.LAVA}; 1.20's
     * {@code TinkerFluids#hot} builds the equivalent modern property set). Swimming is the {@code
     * minecraft:swimmable} fluid tag since 26.4, which the generated data has to leave them out of.
     */
    @Test
    void moltenFluidsHaveLavaLikeEntityBehavior() throws IOException {
        SmelteryFluid fluid = ForgeweaveFluids.MANYULLYN.still().get();
        ExtendedFluidProperties properties = fluid.getExtendedProperties();
        Path root = Path.of("").toAbsolutePath();
        while (!Files.exists(root.resolve("settings.gradle"))) {
            root = root.getParent();
        }
        String swimmable = Files.readString(root.resolve("src/generated/resources/data/minecraft/tags/fluid/swimmable.json"));

        assertEquals(SmelteryFluid.Kind.MOLTEN, fluid.kind());
        assertTrue(swimmable.contains("\"forgeweave:blood\""), "non-vacuity: blood is swum in, " + swimmable);
        assertFalse(swimmable.contains("manyullyn"), "molten fluid should be un-swimmable like lava");
        assertFalse(properties.canDrown(), "molten fluid should not be drownable like water -- lava damages instead");
        assertEquals(PathType.LAVA, properties.getBlockPathType(),
                "mobs should path around molten fluid the same way they avoid lava");
        assertEquals(Optional.of(SoundEvents.BUCKET_FILL_LAVA), fluid.getPickupSound());
        assertEquals(SoundEvents.BUCKET_EMPTY_LAVA, properties.getSound(SoundActions.BUCKET_EMPTY));
    }

    /** #285: obsidian and seared stone ride the stone still/flowing texture pair (molten clay already does), not the shared metal texture. */
    @Test
    void obsidianAndSearedStoneUseStoneTextures() {
        Identifier stoneStill = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/liquid_stone");
        Identifier stoneFlowing = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/liquid_stone_flow");
        Identifier metalStill = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/molten_metal");

        assertEquals(stoneStill, ForgeweaveFluids.OBSIDIAN.stillTexture());
        assertEquals(stoneFlowing, ForgeweaveFluids.OBSIDIAN.flowingTexture());
        assertEquals(stoneStill, ForgeweaveFluids.SEARED_STONE.stillTexture());
        assertEquals(stoneFlowing, ForgeweaveFluids.SEARED_STONE.flowingTexture());
        assertNotEquals(metalStill, ForgeweaveFluids.OBSIDIAN.stillTexture());
        assertNotEquals(metalStill, ForgeweaveFluids.SEARED_STONE.stillTexture());
    }

    /**
     * #502 (T71): molten dirt is upstream's third {@code fluidStone} fluid alongside obsidian and
     * molten clay (TinkerFluids#dirt, 0xa68564, temperature 500) -- same stone texture pair, same
     * lava-tier {@link SmelteryFluid.Kind#MOLTEN}, not the shared metal texture.
     */
    @Test
    void moltenDirtMatchesUpstreamTemperatureAndUsesStoneTextures() {
        Identifier stoneStill = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/liquid_stone");
        Identifier stoneFlowing = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/liquid_stone_flow");

        assertEquals(500, ForgeweaveFluids.MOLTEN_DIRT.temperature());
        assertEquals(stoneStill, ForgeweaveFluids.MOLTEN_DIRT.stillTexture());
        assertEquals(stoneFlowing, ForgeweaveFluids.MOLTEN_DIRT.flowingTexture());
    }

    /**
     * #473 (T42): molten glass is a {@code fluidMetal} upstream ({@code TinkerFluids#setupFluids}:
     * {@code fluidMetal("glass", 0xc0f5fe)}, {@code setTemperature(625)}), so unlike obsidian and
     * molten dirt it rides the shared tinted metal texture pair rather than the stone one.
     */
    @Test
    void moltenGlassMatchesUpstreamTemperatureAndUsesTheSharedMetalTextures() {
        Identifier metalStill = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/molten_metal");
        Identifier metalFlowing = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/molten_metal_flow");

        assertEquals(625, ForgeweaveFluids.GLASS.temperature());
        assertEquals(0xC0F5FE, ForgeweaveFluids.GLASS.color());
        assertEquals(metalStill, ForgeweaveFluids.GLASS.stillTexture());
        assertEquals(metalFlowing, ForgeweaveFluids.GLASS.flowingTexture());
    }

    /**
     * #285: the placed fluid block's light level derives from the fluid's own {@link
     * SmelteryFluid.Kind} instead of a hardcoded 10, so blood, which is a cool fluid, renders
     * non-glowing, as {@link ForgeweaveFluids}'s field comment on {@code BLOOD} documents.
     */
    @Test
    void liquidBlockLightLevelDerivesFromTheFluid() {
        assertEquals(10, ForgeweaveFluids.IRON.block().get().defaultBlockState().getLightEmission(EmptyBlockGetter.INSTANCE, BlockPos.ZERO),
                "molten metal keeps its lit-lava-like light level");
        assertEquals(0, ForgeweaveFluids.BLOOD.block().get().defaultBlockState().getLightEmission(EmptyBlockGetter.INSTANCE, BlockPos.ZERO),
                "blood is a cool fluid, so its block should not glow");
    }

    /**
     * #285 gave molten slime upstream's own density and viscosity ({@code TinkerFluids#slime}) next to
     * the lava-tier ones. 26.4 has neither property, and nothing in the game read them. What is left
     * to pin is that slime is still one of the hot fluids, at upstream's 310.
     */
    @Test
    void slimeIsAHotFluidAtUpstreamsTemperature() {
        SmelteryFluid slime = ForgeweaveFluids.SLIME.still().get();

        assertEquals(SmelteryFluid.Kind.MOLTEN, slime.kind());
        assertEquals(310, FluidTemperatures.of(slime));
    }
}
