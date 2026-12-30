package dev.gkissel.forgeweave.fluid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.PathType;

import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.trackb.TrackBAlloy;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * The nine molten metal fluids (docs/SCOPE.md M2 issue #92): iron, copper, gold, cobalt, ardite,
 * manyullyn, rose gold, netherite, netherite scrap. Temperatures and tint colors for the six with a
 * 1.12 counterpart are ported from upstream's {@code TinkerFluids#setupFluids} (fluid temperature)
 * and {@code TinkerMaterials}'s {@code materialTextColor} (NOTICE.md); every molten metal there
 * shares one greyscale still/flowing texture pair ({@code FluidMolten}'s default {@code
 * ICON_MetalStill}/{@code ICON_MetalFlowing}) tinted per fluid, which this class ports the same way
 * via {@code dev.gkissel.forgeweave.client.ForgeweaveFluidClientExtensions} rather than one texture
 * per metal.
 *
 * <p>Rose gold, netherite and netherite scrap have no 1.12 counterpart -- their temperature and
 * color are a maintainer pick consistent with upstream's scale (alloys run hotter than their
 * inputs, same as manyullyn running hotter than cobalt/ardite), recorded as a deviation in the
 * issue #92 PR rather than an upstream-derived constant.
 *
 * <p>#286 reverses the earlier scope decision recorded here ("no bucket item is registered: M2's
 * smeltery moves fluid through tanks/faucets/casting, not buckets"). Maintainer decision on issue
 * #286 (2026-08-14): every molten fluid gets a bucket, matching upstream 1.12, where every smeltery
 * fluid is bucketable -- {@code TinkerFluids#registerItems} calls {@code
 * FluidRegistry.addBucketForFluid} for each non-metal fluid and {@code MaterialIntegration#preInit}
 * does the same for every registered material's molten fluid. Buckets also make each fluid
 * browsable in JEI, which had no other item form to hang a fluid off (0.3.2 playtest note).
 * {@link #register} therefore registers one {@link BucketItem} per fluid and wires it both ways --
 * {@code BaseFlowingFluid.Properties#bucket} so {@code Fluid#getBucket} answers it (pickup), and
 * the {@code BucketItem}'s own {@code content} so emptying it places the fluid back.
 */
public final class ForgeweaveFluids {
    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, Forgeweave.MODID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, Forgeweave.MODID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Forgeweave.MODID);
    /** #286 -- the per-fluid buckets. Their own register rather than {@code ForgeweaveItems.ITEMS} so a fluid stays defined in one file. */
    public static final DeferredRegister.Items BUCKETS = DeferredRegister.createItems(Forgeweave.MODID);

    // Every fluid this class registers, in declaration order. Client tints, bucket item models,
    // lang keys and the creative tab all walk this instead of keeping their own hand list -- the
    // exact drift that shipped #256's untinted parts and #139's missing creative-tab entries.
    private static final List<MoltenMetal> ALL = new ArrayList<>();
    private static final List<MoltenMetal> ALL_VIEW = Collections.unmodifiableList(ALL);

    /** Every registered molten fluid, in declaration order. */
    public static List<MoltenMetal> all() {
        return ALL_VIEW;
    }

    private static final ResourceLocation STILL_TEXTURE = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/molten_metal");
    private static final ResourceLocation FLOWING_TEXTURE = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/molten_metal_flow");

    // #233 -- the two non-metal smeltery fluids' own texture pairs, ported the same way the shared
    // molten metal pair was: upstream's FluidColored.ICON_LiquidStill/Flowing (blood) and
    // ICON_StoneStill/Flowing (molten clay), each greyscale-ish base tinted per fluid (NOTICE.md).
    private static final ResourceLocation LIQUID_STILL = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/liquid");
    private static final ResourceLocation LIQUID_FLOWING = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/liquid_flow");
    private static final ResourceLocation STONE_STILL = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/liquid_stone");
    private static final ResourceLocation STONE_FLOWING = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "derived/block/liquid_stone_flow");

    // #1331: a melt with stars in it, original art (scripts/generate_star_metal_texture.py), tinted per fluid.
    private static final ResourceLocation STAR_STILL = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "block/molten_star_metal");
    private static final ResourceLocation STAR_FLOWING = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "block/molten_star_metal_flow");

    /** A registered smeltery fluid: its registry name, its client tint and textures, its {@link BucketItem} (#286), and the smeltery-fuel-gating temperature that governs it (upstream's {@code FluidType#getTemperature}). */
    public record MoltenMetal(String name, DeferredHolder<FluidType, FluidType> fluidType, DeferredHolder<Fluid, FlowingFluid> still,
            DeferredHolder<Fluid, FlowingFluid> flowing, DeferredBlock<LiquidBlock> block, DeferredItem<BucketItem> bucket,
            int color, int temperature, ResourceLocation stillTexture, ResourceLocation flowingTexture) {}

    // Ported 1:1 from TinkerFluids#setupFluids (temperature) and TinkerMaterials (materialTextColor).
    public static final MoltenMetal IRON = register("iron", 0xA81212, 769);
    public static final MoltenMetal COPPER = register("copper", 0xED9F07, 542);
    public static final MoltenMetal GOLD = register("gold", 0xF6D609, 532);
    public static final MoltenMetal COBALT = register("cobalt", 0x2882D4, 950);
    public static final MoltenMetal ARDITE = register("ardite", 0xD14210, 860);
    public static final MoltenMetal MANYULLYN = register("manyullyn", 0xA15CF8, 1000);
    // #234 M3.2: steel, ported the same way (TinkerFluids#setupFluids 681; materialTextColor 0xa7a7a7).
    public static final MoltenMetal STEEL = register("steel", 0xA7A7A7, 681);

    // M3.2 issue #231: upstream's TinkerFluids#setupFluids obsidian (fluidStone, 0x2c0d59, 1000).
    // Not a metal -- #285: it rides molten clay's stone still/flowing texture pair (upstream's own
    // FluidColored ICON_StoneStill/Flowing), not the shared metal texture.
    public static final MoltenMetal OBSIDIAN = register("molten_obsidian", 0x2C0D59, 1000,
            () -> moltenFluidType(1000), STONE_STILL, STONE_FLOWING);

    // Issue #884 (1): basalt replaces the retired "cinderstone" Track B ore -- a Part-Builder-only
    // material (material/basalt.json), not a TrackBOre entry, so it needs its own standalone fluid
    // registration rather than TRACK_B_ORE_TEMPERATURES' loop. The only thing that consumes this
    // fluid today is quakestone's alloy recipe (cinderstone's old input, swapped to basalt); rides
    // obsidian's stone texture pair for the same reason obsidian does -- it is rock, not metal.
    // Temperature kept at cinderstone's old 850 (below lava, the roster's one stone-tier slot).
    public static final MoltenMetal BASALT = register("molten_basalt", 0x5C5F66, 850,
            () -> moltenFluidType(850), STONE_STILL, STONE_FLOWING);

    // No 1.12 counterpart -- deviation recorded in the issue #92 PR (see class javadoc).
    public static final MoltenMetal ROSE_GOLD = register("rose_gold", 0xB76E79, 550);
    public static final MoltenMetal NETHERITE_SCRAP = register("netherite_scrap", 0x6B4A34, 1100);
    public static final MoltenMetal NETHERITE = register("netherite", 0x4A3B47, 1200);
    // #234: molten carbon, steel's alloy partner (coal/charcoal melt into it). Upstream 1.12 has no
    // steel recipe at all, so this fluid and its 600-degree temperature are a maintainer pick on
    // issue #234, slotted between copper (542) and steel's own 681 on upstream's scale.
    public static final MoltenMetal CARBON = register("carbon", 0x31302E, 600);

    // #232 -- the knightslime alloy chain (docs/SCOPE.md M3.2). Knightslime and seared stone are
    // straight 1.12 ports: TinkerFluids' knightslime (fluidMetal of TinkerMaterials.knightslime's
    // 0xf18ff0, temperature 520) and searedStone (0x777777, temperature 800). Molten slime is the
    // maintainer-decided green substitute for upstream's purple slime alloy input (issue #232): its
    // color is the slime material's own 0x82c873 and its temperature is upstream's slime-fluid 310
    // (TinkerFluids#blueslime, the 1.12 generation's slime fluid temperature).
    // #285: molten slime gets its own FluidType, de-tuned from the shared lava-tier density/viscosity
    // the same way upstream's TinkerFluids#slime does (cool(name).density(1600).viscosity(1600) vs.
    // hot()'s density(2000).viscosity(10000)) -- lava-like movement like every other molten fluid
    // here, just thinner. It burns like them too, a maintainer decision (PR #1360): upstream has no
    // molten slime, and its own slime fluids (1.12 purpleslime/blueslime on Material.WATER) are cold.
    public static final MoltenMetal SLIME = register("molten_slime", 0x82c873, 310,
            () -> slimeFluidType(310), STILL_TEXTURE, FLOWING_TEXTURE);
    // #285: seared stone rides the stone still/flowing texture pair too (see OBSIDIAN above).
    public static final MoltenMetal SEARED_STONE = register("molten_seared_stone", 0x777777, 800,
            () -> moltenFluidType(800), STONE_STILL, STONE_FLOWING);
    public static final MoltenMetal KNIGHTSLIME = register("knightslime", 0xf18ff0, 520);

    // #233 -- the pig iron alloy chain (docs/SCOPE.md M3.2, maintainer decision on the issue: real
    // blood, no substitute). Pig iron is a molten metal like the nine above (TinkerFluids: 600,
    // TinkerMaterials.pigiron's 0xef9e9b). Blood and molten clay are upstream's two non-metal
    // smeltery fluids: blood is a water-like FluidColored ("classic", 336, 0x540000, no glow) and
    // clay a stone-textured FluidMolten (700, 0xc67453) -- each keeps its upstream texture pair
    // rather than the shared metal one (NOTICE.md).
    public static final MoltenMetal PIG_IRON = register("pig_iron", 0xEF9E9B, 600);
    public static final MoltenMetal BLOOD = register("blood", 0x540000, 336,
            () -> new FluidType(FluidType.Properties.create().temperature(336)), LIQUID_STILL, LIQUID_FLOWING);
    public static final MoltenMetal MOLTEN_CLAY = register("molten_clay", 0xC67453, 700,
            () -> moltenFluidType(700), STONE_STILL, STONE_FLOWING);

    // #502 (T71 parity audit): molten dirt, upstream's third and last non-metal smeltery fluid
    // (TinkerFluids#dirt: fluidStone("dirt", 0xa68564), temperature 500, NOTICE.md). Upstream's own
    // registry name is bare "dirt" (fluidStone("dirt", ...), the same helper that names MOLTEN_CLAY
    // "clay" upstream); named "molten_dirt" here for the same reason MOLTEN_CLAY departs from its
    // own upstream id -- consistency with the "molten_" family every other non-blood fluid in this
    // class uses. Rides the same stone still/flowing texture pair as MOLTEN_CLAY and OBSIDIAN above.
    // Melting any dirt block and casting it back out as mud bricks lives in the datapack recipes
    // (melting_recipe/casting_recipe), not Java, same as every other smeltery recipe here.
    public static final MoltenMetal MOLTEN_DIRT = register("molten_dirt", 0xA68564, 500,
            () -> moltenFluidType(500), STONE_STILL, STONE_FLOWING);

    // #235 M3.2: amethyst and amethyst bronze, from the 1.20 clone (the by-name modern-branch
    // additions, docs/SCOPE.md M3.2). The 1.20 branch measures its fluid temperatures 300 degrees
    // above the 1.12 scale this class uses (its obsidian is 1300 where 1.12's -- and OBSIDIAN
    // above -- is 1000), so TinkerFluids#moltenAmethyst 1250 and #moltenAmethystBronze 1120 land
    // here as 950 and 820. Tints are the clone's mantle/colors.json material colours (NOTICE.md);
    // like OBSIDIAN, amethyst is not a metal but rides the same shared tinted texture.
    public static final MoltenMetal AMETHYST = register("amethyst", 0xB38EF1, 950);
    public static final MoltenMetal AMETHYST_BRONZE = register("amethyst_bronze", 0xC687BD, 820);

    // Molten emerald is what the #270 entity-melting parity set's villager/vindicator/evoker/illusioner
    // row pours, and what #272's gem cast consumes. Ported 1:1 from TinkerFluids#setupFluids
    // (fluidMetal("emerald", 0x58e78e), setTemperature(999)); like AMETHYST it is a gem rather than a
    // metal but rides the same shared tinted texture upstream does.
    public static final MoltenMetal EMERALD = register("emerald", 0x58E78E, 999);

    // #473 (T42) -- molten glass, what sand/glass/panes melt into and what casts back out as a glass
    // pane or clear glass. Ported 1:1 from TinkerFluids#setupFluids (fluidMetal("glass", 0xc0f5fe),
    // setTemperature(625)); a fluidMetal, so like EMERALD and AMETHYST it rides the shared tinted
    // metal texture pair rather than the stone one OBSIDIAN/MOLTEN_CLAY/MOLTEN_DIRT use.
    public static final MoltenMetal GLASS = register("glass", 0xC0F5FE, 625);

    // #270 -- the two blood variants the maintainer added on top of the 1.12 set. Both are bloods, so
    // both are named without a molten_ prefix the way BLOOD is.
    //
    // Blazing blood has no 1.12 counterpart but does exist by name in the 1.20 clone
    // (TinkerFluids#blazingBlood: temperature 1800, lightLevel 15, density 3500), so it lands the same
    // way AMETHYST did -- the 1.20 branch's fluid temperatures sit 300 above the 1.12 scale this class
    // uses, making its 1800 a 1500 here. That is hotter than every other fluid in this file and hotter
    // than lava's own 1000 on the 1.12 smeltery scale, which is the point (issue #270: "future hot
    // smeltery fuel, hotter than lava"). Its tint is the 1.20 clone's mantle/colors.json "blaze"
    // (#FFC100), and it takes the shared molten-metal lava-like FluidType rather than a bespoke one --
    // ponytail: upstream's lightLevel 15 and density 3500 are cosmetic next to the temperature that
    // actually gates fuel, so it shares moltenFluidType until something needs them apart.
    public static final MoltenMetal BLAZING_BLOOD = register("blazing_blood", 0xFFC100, 1500,
            () -> moltenFluidType(1500), STILL_TEXTURE, FLOWING_TEXTURE);

    // Deep blood has no counterpart in either clone -- the warden it comes from postdates both. It is
    // a maintainer addition on issue #270 (future Deep-smeltery reagent, see #181), so it inherits
    // BLOOD's own shape wholesale: the same water-like non-hazardous FluidType at blood's own 1.12
    // temperature of 336, and the same classic liquid texture pair. Only the tint differs, taken from
    // the sculk palette the warden is drawn in.
    public static final MoltenMetal DEEP_BLOOD = register("deep_blood", 0x1B4B4E, 336,
            () -> new FluidType(FluidType.Properties.create().temperature(336)), LIQUID_STILL, LIQUID_FLOWING);

    // #844 -- meltable dragon breath (issue #181): the sibling issue #845 pours this into a Nether
    // Core smeltery to transform it into an End Core, but the fluid itself and its melting recipe
    // belong here with the rest of the fluid work. No counterpart in either upstream clone -- 1.12
    // has no dragon-breath fluid at all, so temperature and tint are a maintainer pick recorded as a
    // deviation here rather than a port: BLOOD/DEEP_BLOOD's own non-hazardous water-like FluidType
    // (a vapor, not a molten metal, so no lava-like burn/drown behavior), tinted the vanilla dragon's
    // breath particle's own purple, at a mild 400 degrees -- just past ambient, since nothing about
    // #845's pour-to-transform mechanic depends on this fluid running hot.
    public static final MoltenMetal DRAGON_BREATH = register("molten_dragon_breath", 0x9B3DA5, 400,
            () -> new FluidType(FluidType.Properties.create().temperature(400)), LIQUID_STILL, LIQUID_FLOWING);

    // #625 (parity audit T18/T57) -- the two cool slime fluids a slime island's lake is filled with,
    // upstream's TinkerFluids#blueslime (0xef67f0f5, temperature 310, viscosity and density 1500) and
    // #purpleSlime (0xefd236ff, 370, 1600), both fluidClassic and so both on the FluidColored
    // ICON_LiquidStill/Flowing pair the blood fluids above already ride. Upstream's leading 0xef is
    // the render alpha its FluidColored packs into one int; every Forgeweave tint is plain 0xRRGGBB
    // (ForgeweaveFluidClientExtensions forces alpha opaque), so only the colour half carries over.
    //
    // Unlike every fluid above these are *not* lava-like: upstream registers their blocks as
    // BlockLiquidSlime(fluid, Material.WATER) -- swimmable, non-damaging, water pathfinding and
    // water bucket sounds -- which is what slimeFluidType below builds. Their temperature is
    // upstream's own and gates nothing today; the melting recipes that pour them are T57 (#635).
    public static final MoltenMetal BLUE_SLIME = register("blue_slime", 0x67F0F5, 310,
            () -> waterLikeSlimeFluidType(310, 1500), LIQUID_STILL, LIQUID_FLOWING);
    public static final MoltenMetal PURPLE_SLIME = register("purple_slime", 0xD236FF, 370,
            () -> waterLikeSlimeFluidType(370, 1600), LIQUID_STILL, LIQUID_FLOWING);

    // #843 (closes #180) -- the 1.20-branch material gap's two brand-new T4 alloy fluids and their
    // two prerequisite fluids, all with no 1.12 counterpart, so all four follow the AMETHYST/
    // AMETHYST_BRONZE precedent (issue #235): the 1.20 clone's own temperatures land 300 degrees
    // above the 1.12 scale this class uses, so its moltenHepatizon 1700 and moltenQueensSlime 1450
    // become 1400 and 1150 here. Tints are the clone's mantle/colors.json material colours (NOTICE.md).
    public static final MoltenMetal QUEENS_SLIME = register("queens_slime", 0x236C45, 1150);
    public static final MoltenMetal HEPATIZON = register("hepatizon", 0x60496B, 1400);
    // Prerequisite fluids the audit named: a liquid magma cream (queens slime's alloy input, distinct
    // from the existing solid magma_slime_crystal item) and molten quartz (hepatizon's alloy input).
    // Neither carries a 1.12 counterpart either, so both take the same -300 treatment: magma cream's
    // 600 (TinkerFluids#magma) becomes 300, and quartz's 937 (TinkerFluids#moltenQuartz) becomes 637.
    // Tints are a maintainer pick (no material JSON of their own to source a colour from): magma
    // cream reuses the existing magmaslime material's own #ff960d, and quartz takes a pale quartz
    // tone.
    public static final MoltenMetal MAGMA_CREAM = register("magma_cream", 0xFF960D, 300);
    public static final MoltenMetal QUARTZ = register("quartz", 0xE8D5C4, 637);

    // #840 -- Track B's molten fluids (M6 epic #824, closing the loop #839/#864 left open: ore/ingot/
    // nugget/raw items existed with no molten form). Ore-metal fluids reuse each TrackBOre's own
    // ore-block tint (dev.gkissel.forgeweave.trackb.TrackBOre) rather than picking a second color, the
    // same "one color per material" precedent QUARTZ/MAGMA_CREAM's own picks already set; temperatures
    // are this issue's own design decision (deliverable 2), placed on the existing lava(1000)/blazing
    // blood(1500) scale by tier -- the one stone-tier ore lands below lava, the one diamond-tier ore
    // near it, and the ten netherite-tier ores spread across 1080-1280.
    private static final Map<String, Integer> TRACK_B_ORE_TEMPERATURES = Map.ofEntries(
            Map.entry("fulmenite", 980),
            Map.entry("duskspar", 1080), Map.entry("voltcinder", 1100), Map.entry("murkiron", 1120),
            Map.entry("hardcinder", 1140), Map.entry("nightshale", 1160), Map.entry("warspar", 1180),
            Map.entry("hollowstone", 1200), Map.entry("resonite", 1220), Map.entry("starfall_stone", 1240),
            Map.entry("voidglass", 1260));

    private static final Map<String, MoltenMetal> TRACK_B_ORE_FLUIDS = new LinkedHashMap<>();
    private static final Map<String, MoltenMetal> TRACK_B_ALLOY_FLUIDS = new LinkedHashMap<>();

    static {
        for (TrackBOre ore : TrackBOre.ALL) {
            TRACK_B_ORE_FLUIDS.put(ore.id(), register(ore.id(), ore.color(), TRACK_B_ORE_TEMPERATURES.get(ore.id())));
        }
        // The 18 alloy tool materials (research doc §7.3 "Alloy" table): see TrackBAlloy's own javadoc
        // for the color/temperature design rationale.
        for (TrackBAlloy alloy : TrackBAlloy.ALL) {
            TRACK_B_ALLOY_FLUIDS.put(alloy.id(), register(alloy.id(), alloy.color(), alloy.temperature()));
        }
    }

    /** A Track B ore-metal fluid by material id (e.g. {@code "cinderstone"}), or {@code null} if unknown. */
    public static MoltenMetal trackBOreFluid(String id) {
        return TRACK_B_ORE_FLUIDS.get(id);
    }

    /** A Track B alloy fluid by material id, or {@code null} if unknown. */
    public static MoltenMetal trackBAlloyFluid(String id) {
        return TRACK_B_ALLOY_FLUIDS.get(id);
    }

    // #873 -- the JC3 reversal (M6 epic #824, session 2 2026-08-31): every Track A / recovery compat
    // metal gets full smeltery integration instead of Part-Builder-only. Registered unconditionally in
    // Java (the same NeoForge platform constraint every fluid in this file lives under) and hidden from
    // creative/JEI when the backing material's own provider is absent -- see
    // dev.gkissel.forgeweave.material.CompatMaterialAvailability, consulted by ForgeweaveCreativeTab
    // rather than duplicated here. Colors are each material's own existing `color` field (its Part
    // Builder tint); temperatures are this issue's own design pick (deliverable 1), banded by the
    // material's harvest tier on the established 700-1330 sub-lava-to-near-blazing-blood scale (stone
    // ~720-810, iron ~900-1030, diamond ~1040-1140, netherite ~1150-1330) with a small per-tier spread
    // so same-tier metals do not all melt at one identical temperature -- the same spread technique
    // TRACK_B_ORE_TEMPERATURES above already uses. Excluded (gems/crystals/organics upstream never
    // treated as meltable, or a non-metal synthetic -- listed in the PR): black_quartz, certus_quartz,
    // diamatine_crystal, dragonyst, emeradic_crystal, enori_crystal, fluix, fluorite, hdpe,
    // palis_crystal, psigem, restonia_crystal, sky_stone, void_crystal.
    public static final MoltenMetal ALUMINIUM = register("aluminium", 0xC6C7C8, 720);
    public static final MoltenMetal BRONZE = register("bronze", 0xE3BD68, 900);
    public static final MoltenMetal CONDUCTIVE_ALLOY = register("conductive_alloy", 0xC4732E, 916);
    public static final MoltenMetal CONSTANTAN = register("constantan", 0xA8794A, 932);
    public static final MoltenMetal DARK_STEEL = register("dark_steel", 0x272727, 1160);
    public static final MoltenMetal DRACONIUM_AWAKENED = register("draconium_awakened", 0xF06000, 1172);
    public static final MoltenMetal DRACONIUM = register("draconium", 0x5B4BC4, 1184);
    public static final MoltenMetal ELECTRUM = register("electrum", 0xE8DB49, 738);
    public static final MoltenMetal END_STEEL = register("end_steel", 0xB29FE0, 1196);
    public static final MoltenMetal ENERGETIC_ALLOY = register("energetic_alloy", 0xD8A23C, 948);
    public static final MoltenMetal IESNIUM = register("iesnium", 0x5C3A21, 1208);
    public static final MoltenMetal INVAR = register("invar", 0xD1CDB9, 964);
    public static final MoltenMetal IRIDIUM = register("iridium", 0xEBEBFF, 1220);
    public static final MoltenMetal LEAD = register("lead", 0x4D4968, 756);
    public static final MoltenMetal NICKEL = register("nickel", 0xC7C2AC, 980);
    public static final MoltenMetal OSMIUM = register("osmium", 0x5764DB, 996);
    public static final MoltenMetal PLATINUM = register("platinum", 0xE5E5E5, 1040);
    public static final MoltenMetal PSIMETAL = register("psimetal", 0x6FCEDF, 1012);
    public static final MoltenMetal EBONY_PSIMETAL = register("ebony_psimetal", 0x221E26, 1054);
    public static final MoltenMetal IVORY_PSIMETAL = register("ivory_psimetal", 0xF5F0E1, 1068);
    public static final MoltenMetal PULSATING_ALLOY = register("pulsating_alloy", 0x7368C7, 1028);
    public static final MoltenMetal REDSTONE_ALLOY = register("redstone_alloy", 0xB0413E, 774);
    public static final MoltenMetal REFINED_GLOWSTONE = register("refined_glowstone", 0xF9E75B, 1082);
    public static final MoltenMetal REFINED_OBSIDIAN = register("refined_obsidian", 0x2E1743, 1232);
    public static final MoltenMetal SILVER = register("silver", 0xD1ECF6, 792);
    public static final MoltenMetal SOULARIUM = register("soularium", 0xD9C98A, 1096);
    public static final MoltenMetal TIN = register("tin", 0xD4D4D4, 810);
    public static final MoltenMetal HELLFORGED = register("hellforged", 0x99D6CB, 1320);
    public static final MoltenMetal THAUMIUM = register("thaumium", 0x6A4FB0, 1180);
    public static final MoltenMetal VOID_METAL = register("void_metal", 0x3B2A5E, 1340);
    public static final MoltenMetal TITANIUM = register("titanium", 0x8A8F92, 1110);
    public static final MoltenMetal TUNGSTEN = register("tungsten", 0x545454, 1124);
    public static final MoltenMetal URANIUM = register("uranium", 0xA8B84B, 1138);
    public static final MoltenMetal VIBRANT_ALLOY = register("vibrant_alloy", 0x4FD8B0, 1152);
    public static final MoltenMetal PINK_SLIME = register("pink_slime", 0xF49AC1, 1166);
    public static final MoltenMetal GRAPHITE = register("graphite", 0x36393B, 828);
    public static final MoltenMetal DARK_MATTER = register("dark_matter", 0x1A0A26, 1244);
    public static final MoltenMetal RED_MATTER = register("red_matter", 0xBD2645, 1256);
    public static final MoltenMetal COSMIC_NEUTRONIUM = register("cosmic_neutronium", 0x3D1A5C, 1268);
    public static final MoltenMetal CRYSTAL_MATRIX = register("crystal_matrix", 0x7FD9F5, 1280);
    public static final MoltenMetal INFINITY = register("infinity", 0xF5E9C8, 1292);
    public static final MoltenMetal QUARTZ_ENRICHED_IRON = register("quartz_enriched_iron", 0xC9A96A, 846);
    public static final MoltenMetal SILICON = register("silicon", 0x4A4A4A, 864);
    public static final MoltenMetal ENERGISED_STEEL = register("energised_steel", 0xFACC50, 1180);
    public static final MoltenMetal BLUTONIUM = register("blutonium", 0x3A5FE0, 1194);
    public static final MoltenMetal CYANITE = register("cyanite", 0x1B1F3B, 1208);
    public static final MoltenMetal LUDICRITE = register("ludicrite", 0xE066CC, 1328);
    public static final MoltenMetal URANINITE = register("uraninite", 0x7FA83B, 1222);

    // Issue #1059 (D-M8-25): Twilight Forest and Ice and Fire's eight melting materials. Registered
    // the same unconditional-in-Java way every compat metal above is (the NeoForge platform
    // constraint this whole file lives under); CompatMaterialAvailability is what hides each
    // fluid's bucket from creative and JEI when its backing mod is absent. Colors are each
    // material's own Part Builder tint (see the shipped material JSON); temperatures continue the
    // harvest-tier band the compat metals above already use (iron ~900-1030, diamond ~1040-1140,
    // netherite ~1150-1330).
    public static final MoltenMetal IRONWOOD = register("ironwood", 0x8A9B5E, 906);
    public static final MoltenMetal STEELEAF = register("steeleaf", 0x4E7A3D, 1046);
    public static final MoltenMetal KNIGHTMETAL = register("knightmetal", 0x7A8FA6, 1052);
    public static final MoltenMetal FIERY = register("fiery", 0x861540, 1158);
    public static final MoltenMetal DRAGON_BONE = register("dragon_bone", 0xE3D6A0, 912);
    public static final MoltenMetal DRAGONSTEEL_FIRE = register("dragonsteel_fire", 0xB23A1E, 1164);
    public static final MoltenMetal DRAGONSTEEL_ICE = register("dragonsteel_ice", 0x5FA8D3, 1170);
    public static final MoltenMetal DRAGONSTEEL_LIGHTNING = register("dragonsteel_lightning", 0x6A4C93, 1176);

    // Issue #1059 (D-M8-25, repairing #1031): ferricore, blazegold and eclipsealloy shipped with
    // cast_only material JSON and melting/casting rows naming forgeweave:molten_ferricore,
    // molten_blazegold and molten_eclipsealloy, but #1041 never registered those three fluids --
    // Just Dire Things being absent from the build/test classpath meant the neoforge:conditions gate
    // hid every one of those rows from GameTests, so nothing ever tried to decode the missing fluid
    // and the gap went uncaught. Registered here the same unconditional-in-Java way every compat
    // metal is; CompatMaterialAvailability hides each bucket when Just Dire Things is absent. Colors
    // are each material's own Part Builder tint; temperatures continue the harvest-tier band above.
    // celestigem carries no cast_only and gets no fluid -- it stays Part Builder only.
    public static final MoltenMetal FERRICORE = register("ferricore", 0x8C5344, 924);
    public static final MoltenMetal BLAZEGOLD = register("blazegold", 0xE8871E, 1064);
    public static final MoltenMetal ECLIPSEALLOY = register("eclipsealloy", 0x1B2A4A, 1188);
    // Issue #1058 (D-M8-24): the nine ingot-shaped materials in the Silent Gear, PneumaticCraft:
    // Repressurized, Forbidden and Arcanus and L_Ender's Cataclysm batch -- each melts and casts, so
    // each needs its own registered molten fluid the way every other cast_only compat metal above
    // does. zanite, gravitite and ambrosium (The Aether) are Part Builder only, like celestigem, and
    // get no fluid. Colors match each material's own JSON "color" (PaletteAuditTest); temperatures
    // sit near their tier's existing compat-metal neighbours above (iron ~930-980, diamond
    // ~1000-1140, netherite ~1150-1260) -- separate from each melting recipe's own explicit
    // "temperature" field, which is what TrackAMeltingTemperatureTest checks.
    // blaze_gold and compressed_iron went through two retuning passes each (PaletteAuditTest first
    // caught them on molten_cinderforge/molten_titanium, then their first replacements on
    // blazing_blood's owned yellow hue and molten_silicon); deorum needed one retune off
    // molten_faultsteel. The other six cleared the floor on the first try.
    public static final MoltenMetal BLAZE_GOLD = register("blaze_gold", 0xB56A2E, 945);
    public static final MoltenMetal COMPRESSED_IRON = register("compressed_iron", 0x2E4C6B, 960);
    public static final MoltenMetal AZURE_SILVER = register("azure_silver", 0xCBBAFF, 1060);
    public static final MoltenMetal CRIMSON_STEEL = register("crimson_steel", 0xDC143C, 1230);
    public static final MoltenMetal AZURE_ELECTRUM = register("azure_electrum", 0x4575E3, 1210);
    public static final MoltenMetal TYRIAN_STEEL = register("tyrian_steel", 0xB01080, 1250);
    public static final MoltenMetal DEORUM = register("deorum", 0xB8860B, 1220);
    public static final MoltenMetal IGNITIUM = register("ignitium", 0xFF4500, 1260);
    public static final MoltenMetal CURSIUM = register("cursium", 0x5B2C6F, 1240);

    // 1.0.0 release blocker: the six Elementarium presets, the six Allthemodium-family presets and
    // the nine Mystical Agriculture metals shipped cast_only with no fluid, melting or casting row,
    // so nothing could make a part from them. Same unconditional-in-Java registration as every compat
    // metal above; CompatMaterialAvailability hides each bucket when its mod is absent. Temperatures
    // are scripts/_compat_smeltery_data.py's tier band, which this change extends past netherite.
    // Tints start from each material's own color and move only as far as PaletteAuditTest's floor
    // needs: Elementarium's six greys sit on top of each other and of titanium and nickel otherwise.
    public static final MoltenMetal ELEMENTARIUM_VANADIUM = register("elementarium_vanadium", 0x9A8BA0, 1044);
    public static final MoltenMetal ELEMENTARIUM_CHROMIUM = register("elementarium_chromium", 0xB8BCC8, 1060);
    public static final MoltenMetal ELEMENTARIUM_MOLYBDENUM = register("elementarium_molybdenum", 0x8C9AA6, 1076);
    public static final MoltenMetal ELEMENTARIUM_PALLADIUM = register("elementarium_palladium", 0xB6D4D2, 1092);
    public static final MoltenMetal ELEMENTARIUM_HAFNIUM = register("elementarium_hafnium", 0x435D67, 1236);
    public static final MoltenMetal ELEMENTARIUM_TANTALUM = register("elementarium_tantalum", 0x374754, 1250);
    public static final MoltenMetal ALLTHEMODIUM = register("allthemodium", 0xED7635, 1340);
    public static final MoltenMetal VIBRANIUM = register("vibranium", 0x18A878, 1370);
    public static final MoltenMetal UNOBTAINIUM = register("unobtainium", 0x8C36C8, 1400);
    public static final MoltenMetal VIBRANIUM_ALLTHEMODIUM_ALLOY = register("vibranium_allthemodium_alloy", 0x90A656, 1410);
    public static final MoltenMetal UNOBTAINIUM_ALLTHEMODIUM_ALLOY = register("unobtainium_allthemodium_alloy", 0xB75A75, 1420);
    public static final MoltenMetal UNOBTAINIUM_VIBRANIUM_ALLOY = register("unobtainium_vibranium_alloy", 0x467E9A, 1430);
    public static final MoltenMetal INFERIUM = register("inferium", 0x94B200, 882);
    public static final MoltenMetal PRUDENTIUM = register("prudentium", 0x00AD1A, 1108);
    public static final MoltenMetal TERTIUM = register("tertium", 0xE44400, 1264);
    public static final MoltenMetal IMPERIUM = register("imperium", 0x0085ED, 1340);
    public static final MoltenMetal SUPREMIUM = register("supremium", 0xDB0000, 1350);
    public static final MoltenMetal AWAKENED_SUPREMIUM = register("awakened_supremium", 0xD76B00, 1380);
    public static final MoltenMetal INSANIUM = register("insanium", 0x7100B2, 1440);
    public static final MoltenMetal PROSPERITY = register("prosperity", 0x84A6A2, 1124);
    public static final MoltenMetal SOULIUM = register("soulium", 0x8C5A30, 1278);

    // Issue #1331: Super Cool Calculator's three metals. Temperatures are scripts/_compat_smeltery_data.py's.
    public static final MoltenMetal STELLAR_STEEL = registerStarMetal("stellar_steel", 0x4A64B8, 1352);
    public static final MoltenMetal STELLAR_NEUTRONIUM = registerStarMetal("stellar_neutronium", 0xD2CEF8, 1364);
    public static final MoltenMetal STELLAR_DARK_MATTER = registerStarMetal("stellar_dark_matter", 0x8E3A82, 1376);

    // Issue #1485: L_Ender's Cataclysm, Born in Chaos and Caverns & Chasms. Temperatures from the same script.
    public static final MoltenMetal ANCIENT_METAL = register("ancient_metal", 0xBA9041, 1292);
    public static final MoltenMetal BLACK_STEEL = register("black_steel", 0x1E364A, 1306);
    public static final MoltenMetal WITHERITE = register("witherite", 0x8C6977, 1388);
    public static final MoltenMetal DARK_METAL = register("dark_metal", 0x4A1522, 1400);
    public static final MoltenMetal NECROMIUM = register("necromium", 0x658C5E, 1412);
    // Issue #1482: the metals of Excessive Utilities and Extra Utilities: Reutilized, from the same script.
    public static final MoltenMetal ENCHANTED_METAL = register("enchanted_metal", 0xA8F080, 1140);
    public static final MoltenMetal DEMON_METAL = register("demon_metal", 0x7A0400, 1292);
    public static final MoltenMetal UNSTABLE = register("unstable", 0xFFFFE6, 1388);
    public static final MoltenMetal EVIL_INFUSED_IRON = register("evil_infused_iron", 0x0F2414, 1400);
    public static final MoltenMetal BEDROCKIUM = register("bedrockium", 0x453C30, 1412);

    // Issue #1735: Tensura: Reincarnated, from the same script. Every hex here is our own pick.
    public static final MoltenMetal LOW_MAGISTEEL = register("low_magisteel", 0x857A93, 1334);
    public static final MoltenMetal HIGH_MAGISTEEL = register("high_magisteel", 0xC27BAC, 1460);
    public static final MoltenMetal MITHRIL = register("mithril", 0xA3B1F7, 1472);
    public static final MoltenMetal ORICHALCUM = register("orichalcum", 0xBCD422, 1484);
    public static final MoltenMetal PURE_MAGISTEEL = register("pure_magisteel", 0x7A92FF, 1496);
    public static final MoltenMetal ADAMANTITE = register("adamantite", 0x158F46, 1508);
    public static final MoltenMetal HIHIIROKANE = register("hihiirokane", 0xFF5472, 1520);

    public static final MoltenMetal ZINC = register("zinc", 0xA9C7C2, 1200);
    public static final MoltenMetal BRASS = register("brass", 0xCCB66A, 1200);

    // Issue #857: Botania's three metals, for Botania Revived on 1.21.1.
    public static final MoltenMetal MANASTEEL = register("manasteel", 0x4888E8, 1040);
    public static final MoltenMetal ELEMENTIUM = register("elementium", 0xE86BB3, 1054);
    public static final MoltenMetal TERRASTEEL = register("terrasteel", 0x4FCF2A, 1160);

    // Issue #1277: common modded metals that melt and cast but are not tool materials, so they have no
    // material JSON to take a color from. Each tint is the mid-tone of the metal's ingot, lifted because
    // the molten texture darkens it by about 30%, then moved just clear of its neighbours for
    // PaletteAuditTest. scripts/generate_common_metal_recipes.py writes their rows.
    public static final MoltenMetal LUMIUM = register("lumium", 0xFFED8C, 956);
    public static final MoltenMetal SIGNALUM = register("signalum", 0xFF6912, 972);
    public static final MoltenMetal ENDERIUM = register("enderium", 0x117272, 1118);
    public static final MoltenMetal CAST_IRON = register("cast_iron", 0x758498, 940);
    public static final MoltenMetal STAINLESS_STEEL = register("stainless_steel", 0xBEC3F0, 1104);
    public static final MoltenMetal PLUTONIUM = register("plutonium", 0xE000F0, 1146);
    public static final MoltenMetal ANTIMONY = register("antimony", 0xDCDCF0, 780);
    // Issue #1335, same rule. Nethersteel and obdurium have no fluid here: they melt into their own mod's.
    // Lithium uses Create: Metallurgy's while that mod is installed, and this one otherwise.
    public static final MoltenMetal LITHIUM = register("lithium", 0xDCC4A4, 620);
    public static final MoltenMetal THORIUM = register("thorium", 0x00D8F0, 1180);

    private static final Map<String, MoltenMetal> COMPAT_METAL_FLUIDS = Map.ofEntries(
            Map.entry("lumium", LUMIUM), Map.entry("signalum", SIGNALUM), Map.entry("enderium", ENDERIUM),
            Map.entry("cast_iron", CAST_IRON), Map.entry("stainless_steel", STAINLESS_STEEL),
            Map.entry("plutonium", PLUTONIUM), Map.entry("antimony", ANTIMONY),
            Map.entry("lithium", LITHIUM), Map.entry("thorium", THORIUM),
            Map.entry("stellar_steel", STELLAR_STEEL), Map.entry("stellar_neutronium", STELLAR_NEUTRONIUM),
            Map.entry("stellar_dark_matter", STELLAR_DARK_MATTER),
            Map.entry("ancient_metal", ANCIENT_METAL), Map.entry("black_steel", BLACK_STEEL),
            Map.entry("witherite", WITHERITE), Map.entry("dark_metal", DARK_METAL),
            Map.entry("necromium", NECROMIUM),
            Map.entry("enchanted_metal", ENCHANTED_METAL), Map.entry("demon_metal", DEMON_METAL),
            Map.entry("unstable", UNSTABLE), Map.entry("evil_infused_iron", EVIL_INFUSED_IRON),
            Map.entry("bedrockium", BEDROCKIUM),
            Map.entry("low_magisteel", LOW_MAGISTEEL), Map.entry("high_magisteel", HIGH_MAGISTEEL),
            Map.entry("mithril", MITHRIL), Map.entry("orichalcum", ORICHALCUM),
            Map.entry("pure_magisteel", PURE_MAGISTEEL), Map.entry("adamantite", ADAMANTITE),
            Map.entry("hihiirokane", HIHIIROKANE),
            Map.entry("zinc", ZINC), Map.entry("brass", BRASS),
            Map.entry("manasteel", MANASTEEL), Map.entry("elementium", ELEMENTIUM),
            Map.entry("terrasteel", TERRASTEEL),
            Map.entry("aluminium", ALUMINIUM), Map.entry("bronze", BRONZE),
            Map.entry("conductive_alloy", CONDUCTIVE_ALLOY), Map.entry("constantan", CONSTANTAN),
            Map.entry("dark_steel", DARK_STEEL), Map.entry("draconium_awakened", DRACONIUM_AWAKENED),
            Map.entry("draconium", DRACONIUM), Map.entry("electrum", ELECTRUM),
            Map.entry("end_steel", END_STEEL), Map.entry("energetic_alloy", ENERGETIC_ALLOY),
            Map.entry("iesnium", IESNIUM), Map.entry("invar", INVAR), Map.entry("iridium", IRIDIUM),
            Map.entry("lead", LEAD), Map.entry("nickel", NICKEL), Map.entry("osmium", OSMIUM),
            Map.entry("platinum", PLATINUM), Map.entry("psimetal", PSIMETAL),
            Map.entry("ebony_psimetal", EBONY_PSIMETAL), Map.entry("ivory_psimetal", IVORY_PSIMETAL),
            Map.entry("pulsating_alloy", PULSATING_ALLOY), Map.entry("redstone_alloy", REDSTONE_ALLOY),
            Map.entry("refined_glowstone", REFINED_GLOWSTONE), Map.entry("refined_obsidian", REFINED_OBSIDIAN),
            Map.entry("silver", SILVER), Map.entry("soularium", SOULARIUM), Map.entry("tin", TIN),
            Map.entry("hellforged", HELLFORGED),
            Map.entry("thaumium", THAUMIUM), Map.entry("void_metal", VOID_METAL),
            Map.entry("titanium", TITANIUM), Map.entry("tungsten", TUNGSTEN), Map.entry("uranium", URANIUM),
            Map.entry("vibrant_alloy", VIBRANT_ALLOY), Map.entry("pink_slime", PINK_SLIME),
            Map.entry("graphite", GRAPHITE), Map.entry("dark_matter", DARK_MATTER),
            Map.entry("red_matter", RED_MATTER), Map.entry("cosmic_neutronium", COSMIC_NEUTRONIUM),
            Map.entry("crystal_matrix", CRYSTAL_MATRIX), Map.entry("infinity", INFINITY),
            Map.entry("quartz_enriched_iron", QUARTZ_ENRICHED_IRON), Map.entry("silicon", SILICON),
            Map.entry("energised_steel", ENERGISED_STEEL), Map.entry("blutonium", BLUTONIUM),
            Map.entry("cyanite", CYANITE), Map.entry("ludicrite", LUDICRITE), Map.entry("uraninite", URANINITE),
            // Issue #1058 (D-M8-24).
            Map.entry("blaze_gold", BLAZE_GOLD), Map.entry("compressed_iron", COMPRESSED_IRON),
            Map.entry("azure_silver", AZURE_SILVER), Map.entry("crimson_steel", CRIMSON_STEEL),
            Map.entry("azure_electrum", AZURE_ELECTRUM), Map.entry("tyrian_steel", TYRIAN_STEEL),
            Map.entry("deorum", DEORUM), Map.entry("ignitium", IGNITIUM), Map.entry("cursium", CURSIUM),
            // Issue #1059 (D-M8-25), and the three Just Dire Things metals it repaired (#1031).
            Map.entry("ironwood", IRONWOOD), Map.entry("steeleaf", STEELEAF), Map.entry("knightmetal", KNIGHTMETAL),
            Map.entry("fiery", FIERY), Map.entry("dragon_bone", DRAGON_BONE),
            Map.entry("dragonsteel_fire", DRAGONSTEEL_FIRE), Map.entry("dragonsteel_ice", DRAGONSTEEL_ICE),
            Map.entry("dragonsteel_lightning", DRAGONSTEEL_LIGHTNING),
            Map.entry("ferricore", FERRICORE), Map.entry("blazegold", BLAZEGOLD), Map.entry("eclipsealloy", ECLIPSEALLOY),
            // 1.0.0 release blocker: Elementarium, Allthemodium and Mystical Agriculture.
            Map.entry("elementarium_vanadium", ELEMENTARIUM_VANADIUM),
            Map.entry("elementarium_chromium", ELEMENTARIUM_CHROMIUM),
            Map.entry("elementarium_molybdenum", ELEMENTARIUM_MOLYBDENUM),
            Map.entry("elementarium_palladium", ELEMENTARIUM_PALLADIUM),
            Map.entry("elementarium_hafnium", ELEMENTARIUM_HAFNIUM),
            Map.entry("elementarium_tantalum", ELEMENTARIUM_TANTALUM),
            Map.entry("allthemodium", ALLTHEMODIUM), Map.entry("vibranium", VIBRANIUM),
            Map.entry("unobtainium", UNOBTAINIUM),
            Map.entry("vibranium_allthemodium_alloy", VIBRANIUM_ALLTHEMODIUM_ALLOY),
            Map.entry("unobtainium_allthemodium_alloy", UNOBTAINIUM_ALLTHEMODIUM_ALLOY),
            Map.entry("unobtainium_vibranium_alloy", UNOBTAINIUM_VIBRANIUM_ALLOY),
            Map.entry("inferium", INFERIUM), Map.entry("prudentium", PRUDENTIUM), Map.entry("tertium", TERTIUM),
            Map.entry("imperium", IMPERIUM), Map.entry("supremium", SUPREMIUM),
            Map.entry("awakened_supremium", AWAKENED_SUPREMIUM), Map.entry("insanium", INSANIUM),
            Map.entry("prosperity", PROSPERITY), Map.entry("soulium", SOULIUM));

    /** A compat metal's molten fluid by material id (e.g. {@code "bronze"}), or {@code null} if unknown. */
    public static MoltenMetal compatMetalFluid(String id) {
        return COMPAT_METAL_FLUIDS.get(id);
    }

    // The 6 smeltery-only catalysts (research doc §7.3 "Smeltery-only ingredients"): no tool stats,
    // no ingot/nugget/block item of their own -- deliverable 5's "fluids/items with no Material entry
    // at all" branch, picked over a stats-less Material JSON because nothing ever needs to carry one
    // of these as a solid item outside the smeltery (see the melting_recipe rows this issue ships,
    // which source each one straight from a common vanilla item rather than a Forgeweave ore/ingot).
    // Colors/temperatures are this issue's own pick, themed to each id; none needs a TrackBOre-style
    // roster class since nothing else in the codebase has to walk this list of seven by material id.
    public static final MoltenMetal FLAREALLOY = register("flarealloy", 0xFF7A1A, 900);
    public static final MoltenMetal DEEPALLOY = register("deepalloy", 0x123A3A, 950);
    public static final MoltenMetal SPARKALLOY = register("sparkalloy", 0xEAE92B, 920);
    public static final MoltenMetal REDCINDER = register("redcinder", 0xB22621, 880);
    public static final MoltenMetal PEARLCINDER = register("pearlcinder", 0xE8C9D6, 860);
    public static final MoltenMetal AMBERCINDER = register("ambercinder", 0xC9862A, 870);
    // #910 retired the seventh catalyst, twinalloy (a 910-degree fuel melted from amethyst shards):
    // brimspar below already fills the same role -- a mined fluid that is both a fuel and an alloy
    // input -- so the two merged, and every alloy recipe that took molten_twinalloy now takes
    // molten_brimspar at the same amount (scripts/generate_track_b_recipes.py). The ladder loses its
    // sub-lava rung with it: nothing burns below lava any more, which is also the shape of the TAIGA
    // ladder this rung was mapped from (inspiration only, CLAUDE.md).

    // #903 -- the fuel ladder's two mined rungs, both fuel-only like PYREALLOY below (no tool stats,
    // no ingot/nugget/block, no Material JSON). Their 200-degree steps continue the ladder the
    // maintainer confirmed on #897 and extended on #903/#910: lava 1300 -> blazing blood 1500 ->
    // molten magma 1700 -> molten brimspar 1900 -> pyrealloy 2100.
    //
    // Molten magma is what a vanilla magma block melts into (melting_recipe/magma_block.json). Unlike
    // the two below it is also an alloy *input*: pyrealloy is alloyed from it plus flarealloy (#903
    // re-bases that recipe off lava). Tint is the magma block's own ember red.
    public static final MoltenMetal MOLTEN_MAGMA = register("magma", 0x92002C, 1700);
    // Molten brimspar is what the Nether's brimspar crystals melt into
    // (melting_recipe/brimspar_crystal.json, dev.gkissel.forgeweave.block.UnstableOreBlock). It burns
    // as smeltery_fuel/brimspar.json and, since #910 folded twinalloy into it, is also the catalyst
    // input quakestone's alternate and both glowveil recipes take (32 mB, twinalloy's own old amount).
    // Tint is a sulfurous brimstone yellow, the crystal's own flavor color (the same hex
    // UnstableOreBlock#BRIMSPAR_CRYSTAL_COLOR feeds the art script).
    public static final MoltenMetal BRIMSPAR = register("brimspar", 0x0FBD59, 1900);

    // #897 -- the smeltery fuel ladder's top rung. Fuel-only like the six catalysts above (no tool
    // stats, no ingot/nugget/block, no Material JSON), but unlike them it is never an alloy *input*:
    // nothing consumes it except smeltery_fuel/pyrealloy.json. Its 2100 is the ladder's own design
    // number (see MOLTEN_MAGMA above for the full five-rung ladder), sitting far enough above the rung
    // below it to be worth the alloy chain and well short of the 3100 the TAIGA fluid that inspired
    // the rung ran at (inspiration only, see CLAUDE.md -- no code, numbers or assets taken). Tint is a
    // white-hot step past flarealloy's own ember orange, the catalyst it is alloyed from. #903
    // re-bases its alloy_recipe onto molten magma in place of lava, TAIGA's own magma+catalyst shape.
    //
    // #910 also makes it the ladder's one *long-burn* fuel: smeltery_fuel/pyrealloy.json drains
    // 100 mB per cycle but burns for 500 melt ticks, against every other fuel's 50 mB / 100 ticks --
    // twice the fuel for five times the burn, i.e. 2.5x the work per mB, the reward for finishing the
    // alloy chain rather than only a hotter number.
    public static final MoltenMetal PYREALLOY = register("pyrealloy", 0xFF58C2, 2100);

    private static MoltenMetal register(String metalId, int color, int temperature) {
        return register("molten_" + metalId, color, temperature, () -> moltenFluidType(temperature),
                STILL_TEXTURE, FLOWING_TEXTURE);
    }

    private static MoltenMetal registerStarMetal(String metalId, int color, int temperature) {
        return register("molten_" + metalId, color, temperature, () -> moltenFluidType(temperature), STAR_STILL, STAR_FLOWING);
    }

    private static MoltenMetal register(String name, int color, int temperature,
            Supplier<FluidType> typeFactory, ResourceLocation stillTexture, ResourceLocation flowingTexture) {
        DeferredHolder<FluidType, FluidType> type = FLUID_TYPES.register(name, typeFactory);

        // Source, Flowing and the LiquidBlock each need a supplier pointing at one of the other two,
        // none of which exist as Java values yet at this point in the method (BaseFlowingFluid
        // .Properties needs the block below; LiquidBlock needs the still fluid above). These
        // one-element arrays give the properties supplier a slot to read that gets filled in a few
        // lines later -- every lambda here only actually runs at NeoForge's RegisterEvent, well after
        // this method has returned and every slot is filled.
        @SuppressWarnings("unchecked")
        DeferredHolder<Fluid, FlowingFluid>[] stillRef = new DeferredHolder[1];
        @SuppressWarnings("unchecked")
        DeferredHolder<Fluid, FlowingFluid>[] flowingRef = new DeferredHolder[1];
        @SuppressWarnings("unchecked")
        DeferredBlock<LiquidBlock>[] blockRef = new DeferredBlock[1];

        // #286 -- the fluid's bucket. The BucketItem factory reads stillRef[0] at the item registry's
        // own RegisterEvent, the same deferred read every other lambda in this method does, so it is
        // safe to register here before stillRef is filled in below.
        DeferredItem<BucketItem> bucket = BUCKETS.registerItem(name + "_bucket",
                props -> new BucketItem(stillRef[0].get(), props),
                // Vanilla's own bucket properties (see Items#LAVA_BUCKET): one per slot, and the
                // empty bucket comes back when the filled one is used up in a recipe.
                new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1));

        Supplier<BaseFlowingFluid.Properties> properties = () -> new BaseFlowingFluid.Properties(
                type, () -> stillRef[0].get(), () -> flowingRef[0].get())
                .block(() -> blockRef[0].get())
                // The pickup half of the round trip: LiquidBlock#pickupBlock hands out
                // `new ItemStack(fluid.getBucket())`, which is Items.AIR without this.
                .bucket(bucket);

        // #285: the block's light level derives from the fluid's own FluidType#getLightLevel()
        // instead of a hardcoded 10, so BLOOD (no lightLevel() call on its FluidType.Properties,
        // default 0) renders non-glowing the way its own javadoc above documents. Read via a throwaway
        // FluidType built from the same (pure, stateless) typeFactory rather than through the `type`
        // DeferredHolder above: BlockBehaviour precomputes each BlockState's light emission eagerly at
        // Block construction time (unlike the FluidState-based accessors this class otherwise defers
        // through stillRef/flowingRef), which lands before the fluid_type registry's own RegisterEvent
        // has necessarily bound `type` -- calling type.get() here throws.
        FluidType probe = typeFactory.get();
        int lightLevel = probe.getLightLevel();
        // 1.12's BlockMolten (Material.LAVA) burns whatever stands in it; BlockTinkerFluid
        // (Material.WATER) does not. moltenFluidType and slimeFluidType build the burning ones.
        boolean burns = probe instanceof MoltenFluidType;

        stillRef[0] = FLUIDS.register(name, () -> new BaseFlowingFluid.Source(properties.get()));
        flowingRef[0] = FLUIDS.register("flowing_" + name, () -> new BaseFlowingFluid.Flowing(properties.get()));
        blockRef[0] = BLOCKS.register(name, () -> {
            BlockBehaviour.Properties blockProperties = BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .replaceable()
                    .noCollission()
                    .strength(100f)
                    .noLootTable()
                    .liquid()
                    .pushReaction(PushReaction.DESTROY)
                    .lightLevel(state -> lightLevel);
            return burns ? new MoltenLiquidBlock(stillRef[0].get(), blockProperties)
                    : new LiquidBlock(stillRef[0].get(), blockProperties);
        });

        MoltenMetal fluid = new MoltenMetal(name, type, stillRef[0], flowingRef[0], blockRef[0], bucket,
                color, temperature, stillTexture, flowingTexture);
        ALL.add(fluid);
        return fluid;
    }

    // #285: forge/upstream's lava motionScale, ported 1:1 (TinkerFluids#hot's "from forge lava type"
    // comment; both upstream clones' molten fluids use it -- 1.12's BlockMolten via Material.LAVA,
    // 1.20's hot() via this exact constant).
    private static final double LAVA_MOTION_SCALE = 0.0023333333333333335D;

    /**
     * Every molten fluid's shared lava-like entity hazard behavior (#285): no swimming, no drowning
     * (burns/damages like lava instead), lava's mob pathfinding avoidance, and lava's bucket sounds --
     * 1.12's {@code BlockMolten} extends {@code BlockTinkerFluid} with {@code Material.LAVA}; 1.20's
     * {@code TinkerFluids#hot} builds the modern equivalent property set this mirrors. Density and
     * viscosity are left to the caller since {@link #moltenFluidType} and {@link #slimeFluidType}
     * differ there.
     */
    private static FluidType.Properties lavaLikeProperties(int temperature) {
        return FluidType.Properties.create()
                .lightLevel(10)
                .temperature(temperature)
                .canSwim(false)
                .canDrown(false)
                .motionScale(LAVA_MOTION_SCALE)
                .pathType(PathType.LAVA)
                .adjacentPathType(null)
                .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL_LAVA)
                .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY_LAVA);
    }

    /** Package-visible so the temperature wiring can be exercised directly without a live registry (see {@code ForgeweaveFluidsTest}). Color is client-only ({@code ForgeweaveFluidClientExtensions}) and plays no part in {@link FluidType} itself. */
    static FluidType moltenFluidType(int temperature) {
        return new MoltenFluidType(lavaLikeProperties(temperature)
                .density(2000)
                .viscosity(10000));
    }

    /** Marks the fluid types whose block burns entities like lava (see {@link MoltenLiquidBlock}). */
    static final class MoltenFluidType extends FluidType {
        MoltenFluidType(Properties properties) {
            super(properties);
        }
    }

    /**
     * #625: the blue and purple slime fluids' {@link FluidType}. Upstream's {@code BlockLiquidSlime}
     * takes {@code Material.WATER}, so unlike every molten fluid above these are swimmable, do not
     * burn, path like water and use the water bucket sounds -- vanilla's own defaults, which is why
     * this sets nothing but upstream's temperature, viscosity and density.
     */
    private static FluidType waterLikeSlimeFluidType(int temperature, int viscosityAndDensity) {
        return new FluidType(FluidType.Properties.create()
                .temperature(temperature)
                .viscosity(viscosityAndDensity)
                .density(viscosityAndDensity));
    }

    /** #285: molten slime's own {@link FluidType} -- the same lava-like movement as every other molten fluid, de-tuned density/viscosity (see {@link #SLIME}'s field comment). */
    private static FluidType slimeFluidType(int temperature) {
        return new MoltenFluidType(lavaLikeProperties(temperature)
                .density(1600)
                .viscosity(1600));
    }

    private ForgeweaveFluids() {}
}
