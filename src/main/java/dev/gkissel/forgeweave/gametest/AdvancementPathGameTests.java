package dev.gkissel.forgeweave.gametest;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.RegistryValidator;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.ModConfigSpec;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.resource.ResourcePackLoader;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.DryingRackBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.tool.MiningLevel;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The 1.2.0 advancement path: that the tree still hangs together when a config toggle takes content
 * away, that each step of the ladder can be mined with the step before it, and that the new steps are
 * granted by the thing their text asks for.
 *
 * <p>The toggle tests load the mod's own datapack again with vanilla's {@link RegistryDataLoader},
 * because the running server read its tree before the test flipped anything. {@code
 * AdvancementTreeTest} covers the combinations.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class AdvancementPathGameTests {

    /** Every id 1.1.4 shipped. {@code PlayerAdvancements} keys progress by id, so none may ever go. */
    private static final Set<String> IDS_1_1_4 = Set.of("root",
            "tools/pattern", "tools/part_builder", "tools/tool_station", "tools/first_tool", "tools/repair",
            "tools/part_exchange", "armor/first_piece", "armor/full_set", "armor/leveled", "armor/shield",
            "ranged/bow", "ranged/battlesign", "leveling/first_level", "modifiers/slots_filled",
            "smeltery/root", "smeltery/build_smeltery", "smeltery/first_melt", "smeltery/first_cast",
            "smeltery/first_alloy", "smeltery/first_modifier", "smeltery/forge", "smeltery/large_tool",
            "smeltery/emboss", "smeltery/combat_modifier", "smeltery/cast", "smeltery/core_tier",
            "smeltery/hotter_fuel", "alloys/deep", "alloys/deepest");

    private static final int NEW_STEPS = 24;

    private static final Set<String> ARMOR_STEPS =
            Set.of("armor/first_piece", "armor/full_set", "armor/leveled", "armor/heavy_set");
    private static final Set<String> LEVEL_STEPS = Set.of("armor/leveled", "leveling/first_level");
    private static final Set<String> TRACK_B_LADDER = Set.of("mining/hardcinder", "mining/glowveil",
            "mining/warspar_and_hollowstone", "mining/sunsteel", "mining/resonite", "alloys/deepest");

    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    @GameTest(template = "empty")
    public static void theDefaultConfigLoadsEveryStep(GameTestHelper helper) {
        Set<String> loaded = load(helper);
        helper.assertValueEqual(loaded.size(), IDS_1_1_4.size() + NEW_STEPS, "steps under the default config");
        Set<String> lost = new TreeSet<>(IDS_1_1_4);
        lost.removeAll(loaded);
        helper.assertTrue(lost.isEmpty(), "1.1.4 ids that are gone, and the progress players had in them: " + lost);
        helper.succeed();
    }

    /** Classic: no armor, levels, energized tank, Casters or Track B, and manyullyn is the end of the path. */
    @GameTest(template = "empty")
    public static void theClassicPresetEndsThePathAtManyullyn(GameTestHelper helper) {
        assertGone(helper, ForgeweaveConfig.CLASSIC, true,
                union(ARMOR_STEPS, LEVEL_STEPS, TRACK_B_LADDER, Set.of("smeltery/energized", "smeltery/caster",
                        "smeltery/alloy_caster", "smeltery/caster_hub", "alloys/deep")));
        with(ForgeweaveConfig.CLASSIC, true, () -> {
            AdvancementTree tree = tree(helper);
            helper.assertTrue(!node(tree, "mining/manyullyn").children().iterator().hasNext(),
                    "manyullyn must be the last step under classic");
            assertParent(helper, tree, "armor/shield", "tools/first_tool");
        });
        helper.succeed();
    }

    /** One toggle off at a time: exactly its own steps go, and everything that hung from them stays. */
    @GameTest(template = "empty")
    public static void aToggleTakesOnlyItsOwnSteps(GameTestHelper helper) {
        assertGone(helper, ForgeweaveConfig.ARMOR, false, ARMOR_STEPS);
        assertGone(helper, ForgeweaveConfig.ENERGIZED_TANK, false, Set.of("smeltery/energized"));
        assertGone(helper, ForgeweaveConfig.SEARED_CASTER, false,
                Set.of("smeltery/caster", "smeltery/alloy_caster", "smeltery/caster_hub"));
        assertGone(helper, ForgeweaveConfig.GEN_TRACK_B_ORES, false, TRACK_B_LADDER);
        assertGone(helper, ForgeweaveConfig.TRACK_B_MATERIALS, false, union(TRACK_B_LADDER, Set.of("alloys/deep")));
        assertGone(helper, ForgeweaveConfig.MODERN_MATERIALS, false, Set.of());
        assertGone(helper, ForgeweaveConfig.TOOL_LEVELING, false, LEVEL_STEPS);
        assertGone(helper, ForgeweaveConfig.RANGED_WEAPONS, false, Set.of("ranged/bow"));
        assertGone(helper, ForgeweaveConfig.MELEE_WEAPONS, false,
                Set.of("ranged/battlesign", "melee/polearm", "armor/shield"));
        assertGone(helper, ForgeweaveConfig.GADGETS, false,
                Set.of("gadgets/drying", "gadgets/moms_spaghetti", "gadgets/slimesling"));
        assertGone(helper, ForgeweaveConfig.MODIFIERS, false,
                Set.of("smeltery/first_modifier", "smeltery/combat_modifier", "modifiers/slots_filled", "smeltery/emboss"));
        assertGone(helper, ForgeweaveConfig.SMELTERY, false, union(TRACK_B_LADDER, Set.of("smeltery/build_smeltery",
                "smeltery/seared_furnace", "smeltery/first_melt", "smeltery/melted_creature", "smeltery/first_cast",
                "smeltery/cast", "smeltery/core_tier", "smeltery/end_core", "smeltery/deep_core", "smeltery/hotter_fuel",
                "smeltery/energized", "smeltery/caster", "smeltery/alloy_caster", "smeltery/caster_hub", "smeltery/first_alloy",
                "alloys/deep", "mining/iron_head", "mining/manyullyn")));
        helper.succeed();
    }

    /**
     * The ladder is climbable: the head each step gives mines the ore the next one asks for, and the
     * head before it does not, so no step can be skipped with the pickaxe already in hand.
     */
    @GameTest(template = "empty")
    public static void eachHeadOnThePathMinesTheNextOreAndTheOneBeforeDoesNot(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        assertRung(helper, player, "stone", "iron", Blocks.DIAMOND_ORE);
        assertRung(helper, player, "iron", "obsidian", ForgeweaveBlocks.COBALT_ORE.get(), ForgeweaveBlocks.ARDITE_ORE.get());
        assertRung(helper, player, "obsidian", "manyullyn", ForgeweaveBlocks.trackBOre("hardcinder").get());
        assertRung(helper, player, "manyullyn", "glowveil",
                ForgeweaveBlocks.trackBOre("warspar").get(), ForgeweaveBlocks.trackBOre("hollowstone").get());
        assertRung(helper, player, "glowveil", "sunsteel", ForgeweaveBlocks.trackBOre("resonite").get());
        helper.succeed();
    }

    /** The two head steps read the head slot: an iron handle, a bow limb or a plated helmet is no iron head. */
    @GameTest(template = "empty")
    public static void onlyTheHeadMaterialGrantsTheHeadSteps(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        AdvancementGameTests.give(player, ToolAssembly.pickaxe(helper, player, STATION, "stone", "iron", "iron"));
        AdvancementGameTests.give(player, ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryOf(ToolConstants.HELMET), List.of("iron", "iron")));
        assertGranted(helper, player, "mining/iron_head", false);

        AdvancementGameTests.give(player, ToolAssembly.pickaxe(helper, player, STATION, "iron", "wood", "wood"));
        assertGranted(helper, player, "mining/iron_head", true);
        assertGranted(helper, player, "mining/obsidian_head", false);

        AdvancementGameTests.give(player, ToolAssembly.pickaxe(helper, player, STATION, "obsidian", "wood", "wood"));
        assertGranted(helper, player, "mining/obsidian_head", true);
        helper.succeed();
    }

    /** From cobalt to truesteel, each step on the pickup its text names, and the two double ones on both. */
    @GameTest(template = "empty")
    public static void theOreStepsUnlockOnPickup(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        AdvancementGameTests.give(player, new ItemStack(ForgeweaveItems.RAW_COBALT.get()));
        assertGranted(helper, player, "mining/cobalt_and_ardite", false);
        AdvancementGameTests.give(player, new ItemStack(ForgeweaveItems.ARDITE_ORE.get()));
        assertGranted(helper, player, "mining/cobalt_and_ardite", true);

        assertPickup(helper, player, new ItemStack(ForgeweaveItems.INGOT_MANYULLYN.get()), "mining/manyullyn");
        assertPickup(helper, player, new ItemStack(ForgeweaveItems.trackBRawItem("hardcinder").get()), "mining/hardcinder");
        assertPickup(helper, player, new ItemStack(ForgeweaveItems.trackBAlloyIngot("glowveil").get()), "mining/glowveil");
        AdvancementGameTests.give(player, new ItemStack(ForgeweaveItems.trackBRawItem("hollowstone").get()));
        assertPickup(helper, player, new ItemStack(ForgeweaveItems.trackBRawItem("warspar").get()),
                "mining/warspar_and_hollowstone");
        assertPickup(helper, player, new ItemStack(ForgeweaveItems.trackBAlloyIngot("sunsteel").get()), "mining/sunsteel");
        assertPickup(helper, player, new ItemStack(ForgeweaveItems.trackBRawItem("resonite").get()), "mining/resonite");
        assertPickup(helper, player, new ItemStack(ForgeweaveItems.trackBAlloyIngot("truesteel").get()), "alloys/deepest");
        helper.succeed();
    }

    /** A mixed set is a full set, but only four heavy pieces are a Walking Fortress. */
    @GameTest(template = "empty")
    public static void theHeavySetNeedsFourHeavyPieces(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        AdvancementGameTests.give(player, new ItemStack(ForgeweaveItems.ARMOR_HEAVY_HELMET.get()));
        AdvancementGameTests.give(player, new ItemStack(ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE.get()));
        AdvancementGameTests.give(player, new ItemStack(ForgeweaveItems.ARMOR_HEAVY_LEGGINGS.get()));
        AdvancementGameTests.give(player, new ItemStack(ForgeweaveItems.ARMOR_BOOTS.get()));
        assertGranted(helper, player, "armor/full_set", true);
        assertGranted(helper, player, "armor/heavy_set", false);
        assertPickup(helper, player, new ItemStack(ForgeweaveItems.ARMOR_HEAVY_BOOTS.get()), "armor/heavy_set");
        helper.succeed();
    }

    /** Any one polearm, any colour of sling, the cooked spaghetti, and boots on the feet rather than in the bag. */
    @GameTest(template = "empty")
    public static void theSideStepsUnlockOnTheirItems(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        assertPickup(helper, player, new ItemStack(ForgeweaveItems.TOOL_GLAIVE.get()), "melee/polearm");
        assertPickup(helper, player, new ItemStack(ForgeweaveItems.slimeSlings().getLast().item().get()), "gadgets/slimesling");
        assertPickup(helper, player, new ItemStack(ForgeweaveItems.MOMS_SPAGHETTI.get()), "gadgets/moms_spaghetti");

        AdvancementGameTests.give(player, new ItemStack(ForgeweaveItems.SLIME_BOOTS.get()));
        CriteriaTriggers.LOCATION.trigger(player);
        assertGranted(helper, player, "gadgets/slime_boots", false);
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ForgeweaveItems.SLIME_BOOTS.get()));
        CriteriaTriggers.LOCATION.trigger(player);
        assertGranted(helper, player, "gadgets/slime_boots", true);
        helper.succeed();
    }

    /** Taking down something with no drying row, or something still raw, is not drying it. */
    @GameTest(template = "empty")
    public static void onlyAFinishedItemGrantsTheDryingStep(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        helper.setBlock(STATION, ForgeweaveBlocks.DRYING_RACK.get());
        DryingRackBlockEntity rack = helper.getBlockEntity(STATION, DryingRackBlockEntity.class);

        hangAndTake(player, rack, new ItemStack(Items.STICK), 0);
        hangAndTake(player, rack, new ItemStack(Items.BEEF), 1);
        assertGranted(helper, player, "gadgets/drying", false);

        hangAndTake(player, rack, new ItemStack(Items.BEEF), Integer.MAX_VALUE);
        assertGranted(helper, player, "gadgets/drying", true);
        helper.succeed();
    }

    /** Opening the controller counts once the structure stands, not before. */
    @GameTest(template = "smeltery")
    public static void openingAFormedSearedFurnaceGrantsItsStep(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SearedFurnaceGameTests.placeController(helper);
        rightClick(helper, player, SearedFurnaceGameTests.CORE_POS);
        assertGranted(helper, player, "smeltery/seared_furnace", false);

        SearedFurnaceGameTests.buildFurnace(helper, 1, 1, 1);
        SearedFurnaceGameTests.placeController(helper);
        rightClick(helper, player, SearedFurnaceGameTests.CORE_POS);
        assertGranted(helper, player, "smeltery/seared_furnace", true);
        helper.succeed();
    }

    /** As the furnace, for the Seared Reservoir. */
    @GameTest(template = "smeltery")
    public static void openingAFormedSearedReservoirGrantsItsStep(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SearedReservoirGameTests.placeController(helper);
        rightClick(helper, player, SearedReservoirGameTests.CORE_POS);
        assertGranted(helper, player, "smeltery/seared_reservoir", false);

        SearedReservoirGameTests.buildReservoir(helper, 1, 1, 1);
        SearedReservoirGameTests.placeController(helper);
        rightClick(helper, player, SearedReservoirGameTests.CORE_POS);
        assertGranted(helper, player, "smeltery/seared_reservoir", true);
        helper.succeed();
    }

    /** A core changes where it stands, so opening the smeltery has to count for a player who never holds one. */
    @GameTest(template = "smeltery")
    public static void openingASmelteryGrantsTheStepOfItsCore(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SmelteryGameTests.buildWalls(helper, 1, 1, 2);
        List<Block> cores = List.of(ForgeweaveBlocks.STANDARD_CORE.get(), ForgeweaveBlocks.NETHER_CORE.get(),
                ForgeweaveBlocks.END_CORE.get(), ForgeweaveBlocks.DEEP_CORE.get());
        List<String> steps = List.of("smeltery/core_tier", "smeltery/end_core", "smeltery/deep_core");
        for (int core = 0; core < cores.size(); core++) {
            SmelteryGameTests.placeCore(helper, cores.get(core));
            rightClick(helper, player, SmelteryGameTests.CORE_POS);
            for (int step = 0; step < steps.size(); step++) {
                assertGranted(helper, player, steps.get(step), step < core);
            }
        }
        helper.succeed();
    }

    /** Every player near a smeltery that hurts a creature gets the step. */
    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void meltingACreatureGrantsItsStep(GameTestHelper helper) {
        ServerPlayer player = SmelteryAlloyGameTests.playerAtTheSmeltery(helper);
        SmelteryControllerBlockEntity core = EntityMeltingGameTests.primedSmeltery(helper);
        helper.startSequence()
                .thenWaitUntil(() -> SpawnCapture.assertIndexServes(helper, player))
                .thenExecute(() -> {
                    assertGranted(helper, player, "smeltery/melted_creature", false);
                    EntityMeltingGameTests.spawnInside(helper, EntityTypes.COW);
                })
                .thenWaitUntil(() -> {
                    core.sweepInterior();
                    assertGranted(helper, player, "smeltery/melted_creature", true);
                })
                .thenSucceed();
    }

    /** A melt an energized tank paid for grants both melt steps. */
    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void meltingWithEnergyGrantsItsStep(GameTestHelper helper) {
        ServerPlayer player = SmelteryAlloyGameTests.playerAtTheSmeltery(helper);
        SmelteryControllerBlockEntity core =
                EnergizedTankGameTests.energizedSmeltery(helper, Fluids.LAVA, EnergizedTankGameTests.FULL);
        helper.startSequence()
                .thenWaitUntil(() -> SpawnCapture.assertIndexServes(helper, player))
                .thenExecute(() -> {
                    core.insertForMelting(new ItemStack(Items.IRON_ORE));
                    EnergizedTankGameTests.meltToCompletion(helper, core);
                    assertGranted(helper, player, "smeltery/energized", true);
                    assertGranted(helper, player, "smeltery/first_melt", true);
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- the tree under a toggle

    /**
     * A player who joins in the test's own structure. Left at the world origin, where every mock player
     * starts, this class's players push the tests around it past vanilla's 24 entity cramming limit.
     */
    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(STATION.above())));
        return player;
    }

    /** Sets {@code toggle} and expects exactly {@code gone} to be missing from an otherwise whole tree. */
    private static void assertGone(GameTestHelper helper, ModConfigSpec.BooleanValue toggle, boolean value, Set<String> gone) {
        Set<String> all = load(helper);
        with(toggle, value, () -> {
            Set<String> missing = new TreeSet<>(all);
            missing.removeAll(load(helper));
            helper.assertTrue(missing.equals(gone), "with " + toggle.getPath() + " " + value + " expected "
                    + new TreeSet<>(gone) + " to go, but these did: " + missing);
        });
    }

    private static void with(ModConfigSpec.BooleanValue toggle, boolean value, Runnable body) {
        boolean original = toggle.get();
        toggle.set(value);
        try {
            body.run();
        } finally {
            toggle.set(original);
        }
    }

    /** The paths of every step in the tree, after checking it has one root and nothing fell out of it. */
    private static Set<String> load(GameTestHelper helper) {
        AdvancementTree tree = tree(helper);
        Set<String> steps = tree.nodes().stream().map(node -> node.holder().id())
                .filter(AdvancementPathGameTests::isStep).map(Identifier::getPath).collect(Collectors.toSet());
        List<String> roots = StreamSupport.stream(tree.roots().spliterator(), false)
                .map(node -> node.holder().id()).filter(AdvancementPathGameTests::isStep).map(Identifier::getPath).toList();
        helper.assertTrue(roots.equals(List.of("root")), "expected one root, the guide book, got " + roots);
        return steps;
    }

    /** What vanilla makes of the mod's datapack right now, overlays and conditions included. */
    private static AdvancementTree tree(GameTestHelper helper) {
        PackLocationInfo location = new PackLocationInfo("mod/" + Forgeweave.MODID, Component.empty(),
                PackSource.BUILT_IN, Optional.empty());
        Pack pack = Pack.readMetaAndCreate(location, ResourcePackLoader.getPackFor(Forgeweave.MODID).orElseThrow(),
                PackType.SERVER_DATA, new PackSelectionConfig(true, Pack.Position.TOP, false));
        helper.assertTrue(pack != null, "the mod's pack.mcmeta must be readable");
        List<HolderLookup.RegistryLookup<?>> context = helper.getLevel().getServer().reloadableRegistries().lookup().listRegistries()
                .filter(registry -> !registry.key().equals(Registries.ADVANCEMENT))
                .collect(Collectors.toList());
        RegistryAccess loaded;
        try (MultiPackResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA, pack.open().toList())) {
            loaded = RegistryDataLoader.load(resources, context,
                    List.of(new RegistryDataLoader.RegistryData<>(Registries.ADVANCEMENT, Advancement.CODEC, RegistryValidator.none())),
                    Runnable::run, List.of()).join();
        }
        ServerAdvancementManager manager = new ServerAdvancementManager(
                HolderLookup.Provider.create(Stream.concat(context.stream(), loaded.listRegistries())));
        // A step whose parent is missing stays in getAllAdvancements() and out of the tree.
        Set<Identifier> orphans = new HashSet<>();
        for (AdvancementHolder holder : manager.getAllAdvancements()) {
            if (isStep(holder.id()) && manager.tree().get(holder) == null) {
                orphans.add(holder.id());
            }
        }
        helper.assertTrue(orphans.isEmpty(), "steps that loaded without their parent: " + orphans);
        return manager.tree();
    }

    private static boolean isStep(Identifier id) {
        return id.getNamespace().equals(Forgeweave.MODID) && !id.getPath().startsWith("recipes/");
    }

    private static AdvancementNode node(AdvancementTree tree, String path) {
        return tree.get(Identifier.fromNamespaceAndPath(Forgeweave.MODID, path));
    }

    private static void assertParent(GameTestHelper helper, AdvancementTree tree, String path, String parent) {
        helper.assertValueEqual(node(tree, path).parent().holder().id().getPath(), parent, "the parent of " + path);
    }

    @SafeVarargs
    private static Set<String> union(Set<String>... sets) {
        return Stream.of(sets).flatMap(Set::stream).collect(Collectors.toSet());
    }

    // ---------------------------------------------------------------- playing the steps

    private static void assertRung(GameTestHelper helper, ServerPlayer player, String before, String head, Block... ores) {
        int had = MiningLevel.held(ToolAssembly.pickaxe(helper, player, STATION, before, "wood", "wood"));
        int has = MiningLevel.held(ToolAssembly.pickaxe(helper, player, STATION, head, "wood", "wood"));
        for (Block ore : ores) {
            int needed = MiningLevel.required(ore.defaultBlockState());
            helper.assertTrue(had < needed && needed <= has, ore + " needs level " + needed + ", but " + before
                    + " gives " + had + " and " + head + " gives " + has);
        }
    }

    private static void hangAndTake(ServerPlayer player, DryingRackBlockEntity rack, ItemStack stack, int maxTicks) {
        player.getInventory().clearContent();
        rack.itemHandler().insertItem(DryingRackBlockEntity.SLOT_INPUT, stack, false);
        for (int tick = 0; tick < maxTicks && !rack.input().isEmpty(); tick++) {
            rack.serverTick();
        }
        rack.interact(player, InteractionHand.MAIN_HAND);
    }

    /** A real right-click, through the code that fires vanilla's block-use criteria. */
    private static void rightClick(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
        BlockPos absolute = helper.absolutePos(pos);
        player.gameMode.useItemOn(player, helper.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolute), Direction.WEST, absolute, false));
        player.closeContainer();
    }

    private static void assertPickup(GameTestHelper helper, ServerPlayer player, ItemStack stack, String path) {
        assertGranted(helper, player, path, false);
        AdvancementGameTests.give(player, stack);
        assertGranted(helper, player, path, true);
    }

    private static void assertGranted(GameTestHelper helper, ServerPlayer player, String path, boolean granted) {
        helper.assertTrue(AdvancementGameTests.isGranted(helper, player, path) == granted,
                "expected " + path + (granted ? " to be granted" : " to still be locked"));
    }

    private AdvancementPathGameTests() {}
}
