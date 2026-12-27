package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.client.ModifierPlanText;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierCost;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.ModifierPlan;
import dev.gkissel.forgeweave.modifier.PlannedModifier;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * Planned modifiers against the real station and the shipped recipes (issue #1562). A plan has to end
 * at the item the station would hand over, and has to be refused for the station's own reasons.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ModifierPlanGameTests {

    @GameTest(template = "empty")
    public static void aPlanWithModifiersIsTheToolTheStationMakes(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack tool = ToolAssembly.pickaxe(helper, player, pos, "iron", "wood", "stone");
        tool = applyAtStation(helper, player, pos, tool, new ItemStack(Items.REDSTONE_BLOCK, 11), new ItemStack(Items.REDSTONE, 1));
        tool = applyAtStation(helper, player, pos, tool, new ItemStack(Items.QUARTZ_BLOCK, 18), ItemStack.EMPTY);

        Blueprint plan = pickaxe("iron", "wood", "stone", planned("haste", 2), planned("sharpness", 1));
        ModifierPlan.Result result = check(helper, plan);

        helper.assertTrue(result.possible(), "the station made it, so the plan is possible: " + result.steps());
        helper.assertTrue(ItemStack.isSameItemSameComponents(result.built(), tool),
                "plan and station disagree\nplanned: " + result.built().getComponents() + "\nstation: " + tool.getComponents());
        helper.assertTrue(plan.equals(Blueprint.of(tool).orElseThrow()),
                "copying the finished tool should give the plan back, got " + Blueprint.of(tool));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aPlanStopsWhereTheSlotsRunOut(GameTestHelper helper) {
        ModifierPlan.Result result = check(helper,
                pickaxe("iron", "wood", "wood", planned("haste", 2), planned("sharpness", 2)));

        helper.assertFalse(result.possible(), "four levels do not fit in three slots");
        assertProblem(helper, result, "sharpness", "no_slots");
        helper.assertTrue(result.problem(id("haste")).isEmpty(), "haste fits");
        helper.assertValueEqual(result.step(id("sharpness")).orElseThrow().level(), 1, "the sharpness level that fits");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aPlanCannotPassTheLevelCap(GameTestHelper helper) {
        ModifierPlan.Result result = check(helper, pickaxe("iron", "wood", "wood", planned("silky", 2)));

        assertProblem(helper, result, "silky", "max_level");
        helper.assertValueEqual(ModifierCost.maxLevel(helper.getLevel().registryAccess(), id("silky")), 1, "silky's cap");
        helper.assertValueEqual(ModifierCost.maxLevel(helper.getLevel().registryAccess(), id("haste")), 5, "haste's cap");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void modifiersThatClashAreRefusedInAPlan(GameTestHelper helper) {
        ModifierPlan.Result silkyFirst = check(helper,
                pickaxe("iron", "wood", "wood", planned("silky", 1), planned("luck", 1)));
        helper.assertFalse(silkyFirst.possible(), "luck and silky do not go together");
        helper.assertTrue(silkyFirst.problem(id("luck")).isPresent(), "luck is the one refused");

        // A sponge handle makes the pickaxe squeaky, and squeaky refuses luck.
        assertProblem(helper, check(helper, pickaxe("stone", "wood", "sponge", planned("luck", 1))), "luck",
                "incompatible_trait");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aPlanKeepsModifiersOffPiecesTheyDoNotFit(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        assertProblem(helper, check(helper, pickaxe("iron", "wood", "wood", planned("elytra_flight", 1))),
                "elytra_flight", "unsupported_tool");

        ItemStack pickaxe = pickaxe("iron", "wood", "wood").preview(registries).orElseThrow();
        List<ResourceLocation> fitting = ModifierPlan.fitting(registries, pickaxe);
        helper.assertTrue(fitting.contains(id("haste")) && !fitting.contains(id("elytra_flight")),
                "a pickaxe takes haste and no elytra, got " + fitting);
        helper.succeed();
    }

    /** Creative Flight needs Elytra Flight on the piece first, whichever way round the plan names them. */
    @GameTest(template = "empty")
    public static void aPlanFindsTheOrderAPrerequisiteNeeds(GameTestHelper helper) {
        Blueprint chestplate = new Blueprint(
                BuiltInRegistries.ITEM.getKey(ToolAssembly.entryOf(ToolConstants.CHESTPLATE).tool().get()),
                List.of(id("iron"), id("iron")));

        assertProblem(helper, check(helper, chestplate.withModifier(id("creative_flight"), 1)), "creative_flight",
                "requires_elytra_flight");
        ModifierPlan.Result both = check(helper,
                chestplate.withModifier(id("creative_flight"), 1).withModifier(id("elytra_flight"), 1));
        helper.assertTrue(both.possible(), "elytra first, then creative flight: " + both.steps());
        helper.assertTrue(both.steps().get(0).planned().id().equals(id("elytra_flight")),
                "the steps should say elytra first, got " + both.steps());
        helper.succeed();
    }

    /**
     * Creative Flight takes Elytra Flight's place and slot (issue #1498), so a full piece still takes it. The
     * plan pays for both. A finished piece has only the one, and copying it plans both again.
     */
    @GameTest(template = "empty")
    public static void aPlanGivesBackTheSlotOfAReplacedModifier(GameTestHelper helper) {
        Blueprint plan = chestplate(planned("creative_flight", 1), planned("elytra_flight", 1), planned("thorns", 2));
        ModifierPlan.Result result = check(helper, plan);

        helper.assertTrue(result.possible(), "three slots hold thorns 2 and one flight: " + result.steps());
        helper.assertTrue(result.steps().stream().allMatch(step -> step.level() == step.planned().level()),
                "both flights are paid for, got " + result.steps());
        helper.assertTrue(ForgeweaveModifiers.entry(result.built(), id("elytra_flight")) == null
                && ForgeweaveModifiers.entry(result.built(), id("creative_flight")) != null,
                "only creative flight stays, got " + ForgeweaveModifiers.of(result.built()));
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(result.built()), 0, "the free slots");

        Blueprint copy = Blueprint.of(result.built()).orElseThrow();
        helper.assertTrue(copy.modifiers().stream().map(PlannedModifier::id).toList()
                .containsAll(List.of(id("elytra_flight"), id("creative_flight"))), "the copy: " + copy.modifiers());
        ModifierPlan.Result again = check(helper, copy);
        helper.assertTrue(again.possible(), "a copy of a finished piece can be made: " + again.steps());
        helper.assertTrue(ItemStack.isSameItemSameComponents(again.built(), result.built()), "and it is the same piece");
        helper.succeed();
    }

    /** Elytra Flight takes Double Jump's place, so paying for both would waste the wind charges. */
    @GameTest(template = "empty")
    public static void aPlanWithAModifierAndItsReplacementIsRefused(GameTestHelper helper) {
        for (Blueprint both : List.of(chestplate(planned("double_jump", 1), planned("elytra_flight", 1)),
                chestplate(planned("elytra_flight", 1), planned("double_jump", 1)),
                chestplate(planned("double_jump", 1), planned("elytra_flight", 1), planned("creative_flight", 1)))) {
            ModifierPlan.Result result = check(helper, both);
            assertProblem(helper, result, "double_jump", "replaced");
            helper.assertValueEqual(result.step(id("double_jump")).orElseThrow().level(), 0, "the double jump paid for");
            helper.assertTrue(result.problem(id("elytra_flight")).isEmpty(), "elytra flight is fine");
        }
        helper.succeed();
    }

    /** Adding it to a full plan does what the station does: the old one leaves and its slot pays. */
    @GameTest(template = "empty")
    public static void addingTheStrongerModifierTakesTheWeakerOneOffThePlan(GameTestHelper helper) {
        Blueprint full = chestplate(planned("double_jump", 1), planned("thorns", 2));
        helper.assertTrue(check(helper, full).possible(), "three slots, all used");

        Blueprint elytra = full.withModifier(id("elytra_flight"), 1);

        helper.assertTrue(elytra.modifiers().equals(List.of(planned("thorns", 2), planned("elytra_flight", 1))),
                "elytra flight for double jump, got " + elytra.modifiers());
        helper.assertTrue(check(helper, elytra).possible(), "in the slot it gave back");
        assertProblem(helper, check(helper, elytra.withModifier(id("double_jump"), 1)), "double_jump", "replaced");

        // On the piece that was already built, the station asks for elytra flight and nothing else.
        assertLeft(helper, elytra, check(helper, full).built(), "elytra_flight");
        // A piece that already has elytra flight can never take double jump: it says so instead of asking for it.
        List<Component> lines = ModifierPlanText.remaining(helper.getLevel().registryAccess(),
                check(helper, chestplate(planned("double_jump", 1))), check(helper, elytra).built(), List.of());
        helper.assertTrue(lines.stream().flatMap(line -> line.getSiblings().stream())
                .anyMatch(line -> line.getContents() instanceof TranslatableContents text
                        && text.getKey().equals("gui.forgeweave.planner.not_allowed")), "double jump: " + lines);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void elytraFlightTakesBothAirModifiersOffThePlan(GameTestHelper helper) {
        Blueprint both = chestplate(planned("double_jump", 1), planned("slow_glide", 1));
        helper.assertTrue(check(helper, both).possible(), "the two go together");
        Blueprint elytra = both.withModifier(id("elytra_flight"), 1);
        helper.assertTrue(elytra.modifiers().equals(List.of(planned("elytra_flight", 1))), "got " + elytra.modifiers());
        assertProblem(helper, check(helper, elytra.withModifier(id("slow_glide"), 1)), "slow_glide", "replaced");
        helper.succeed();
    }

    /** What the station lists under the plan's name while the piece is worked on. */
    @GameTest(template = "empty")
    public static void theStationCountsAReplacedModifierAsDone(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        Blueprint plan = chestplate(planned("elytra_flight", 1), planned("creative_flight", 1));
        ItemStack bare = plan.preview(registries).orElseThrow();
        ItemStack elytra = check(helper, chestplate(planned("elytra_flight", 1))).built();

        assertLeft(helper, plan, bare, "elytra_flight", "creative_flight");
        assertLeft(helper, plan, elytra, "creative_flight");
        assertLeft(helper, plan, check(helper, plan).built());
        helper.succeed();
    }

    /** Haste 3 fills the three slots, so Extra Modifier only goes on if it goes on first. */
    @GameTest(template = "empty")
    public static void aPlanPutsExtraModifierBeforeWhatNeedsItsSlot(GameTestHelper helper) {
        ModifierPlan.Result result = check(helper, pickaxe("iron", "wood", "wood", planned("haste", 3),
                planned("sharpness", 1), planned("extra_slot", 1)));

        helper.assertTrue(result.possible(), "extra modifier makes room for the fourth level: " + result.steps());
        helper.assertTrue(result.steps().get(0).planned().id().equals(id("extra_slot")),
                "the steps should put extra modifier first, got " + result.steps());
        helper.assertValueEqual(ModifierPlan.slotCost(id("extra_slot"), 0), -1, "what extra modifier gives");
        helper.assertValueEqual(ModifierPlan.slotCost(id("haste"), 1), 1, "what a haste level costs");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void anUnknownModifierIsReportedAndLeavesTheRest(GameTestHelper helper) {
        ModifierPlan.Result result = check(helper,
                pickaxe("iron", "wood", "wood", planned("nothing_by_this_name", 3), planned("haste", 1)));

        assertProblem(helper, result, "nothing_by_this_name", "unavailable");
        helper.assertTrue(result.problem(id("haste")).isEmpty(), "haste is still planned");
        helper.assertTrue(ModifierPlan.of(result.built()).equals(List.of(planned("haste", 1))),
                "only haste reaches the tool, got " + ModifierPlan.of(result.built()));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aPlanIsRefusedWhileModifiersAreSwitchedOff(GameTestHelper helper) {
        Blueprint plan = pickaxe("iron", "wood", "wood", planned("haste", 1));
        boolean before = ForgeweaveConfig.MODIFIERS.get();
        try {
            ForgeweaveConfig.MODIFIERS.set(false);
            assertProblem(helper, check(helper, plan), "haste", "modifiers_disabled");
        } finally {
            ForgeweaveConfig.MODIFIERS.set(before);
        }
        helper.assertTrue(check(helper, plan).possible(), "haste is back once modifiers are on");
        helper.succeed();
    }

    /** A leveled tool can hold more than a new one. Its plan keeps all of it and says what does not fit. */
    @GameTest(template = "empty")
    public static void aCopyOfALeveledToolCountsOnlyANewToolsSlots(GameTestHelper helper) {
        ItemStack tool = ToolAssembly.pickaxe(helper, helper.makeMockPlayer(GameType.SURVIVAL), new BlockPos(1, 1, 1),
                "iron", "wood", "wood");
        tool.set(ForgeweaveDataComponents.GRANTED_SLOTS.get(), 2);
        tool.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("haste"), 201),
                new ModifierEntry(id("fortification.iron"), 1)));

        Blueprint copy = Blueprint.of(tool).orElseThrow();

        helper.assertTrue(copy.modifiers().equals(List.of(planned("haste", 5))),
                "part of a level counts as the level and Fortified stays out, got " + copy.modifiers());
        ModifierPlan.Result result = check(helper, copy);
        assertProblem(helper, result, "haste", "no_slots");
        helper.assertValueEqual(result.step(id("haste")).orElseThrow().level(), 3, "the haste a new pickaxe holds");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void costsComeFromTheLoadedRecipes(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        ModifierCost haste = only(helper, "haste", new PlannedModifier(id("haste"), 2).units());
        ModifierCost.Need redstone = haste.needs(haste.recipes().get(0)).get(0);
        helper.assertTrue(redstone.icon().is(Items.REDSTONE) && redstone.count() == 100,
                "haste 2 is 100 redstone, got " + redstone);
        helper.assertValueEqual(redstone.held(List.of(new ItemStack(Items.REDSTONE_BLOCK, 2), new ItemStack(Items.REDSTONE, 5),
                new ItemStack(Items.STICK, 9))), 23, "two blocks and five dust, counted as dust");

        ModifierCost extra = only(helper, "extra_slot", 1);
        helper.assertValueEqual(extra.recipes().size(), 2, "the items that each pay for an extra modifier");

        List<ModifierCost> surgebound = ModifierCost.steps(registries, id("surgebound"), 0, Integer.MAX_VALUE);
        helper.assertTrue(surgebound.stream().allMatch(step -> step.recipes().size() == 1),
                "each surgebound step takes one crystal, got " + surgebound);
        helper.succeed();
    }

    // ------------------------------------------------------------------ helpers

    private static ModifierCost only(GameTestHelper helper, String modifier, int units) {
        List<ModifierCost> steps = ModifierCost.steps(helper.getLevel().registryAccess(), id(modifier), 0, units);
        helper.assertValueEqual(steps.size(), 1, modifier + "'s steps");
        return steps.get(0);
    }

    static ModifierPlan.Result check(GameTestHelper helper, Blueprint plan) {
        return plan.check(helper.getLevel().registryAccess()).orElseThrow();
    }

    static void assertProblem(GameTestHelper helper, ModifierPlan.Result result, String modifier, String reason) {
        helper.assertFalse(result.possible(), modifier + " should be refused");
        String key = result.problem(id(modifier))
                .map(problem -> ((TranslatableContents) problem.getContents()).getKey()).orElse("no problem at all");
        helper.assertTrue(key.equals("gui.forgeweave.modifier." + reason), modifier + " should say " + reason + ", got " + key);
    }

    /** The station's list for {@code tool} asks for exactly {@code modifiers}: neither green nor refused. */
    static void assertLeft(GameTestHelper helper, Blueprint plan, ItemStack tool, String... modifiers) {
        List<Component> lines = ModifierPlanText.remaining(helper.getLevel().registryAccess(), check(helper, plan), tool,
                List.of());
        List<String> left = plan.modifiers().stream().map(PlannedModifier::id)
                .filter(modifier -> lines.stream().anyMatch(line -> line.getStyle().getColor() == null
                        && line.getString().equals(" * " + ModifierApplication.name(modifier).getString())))
                .map(ResourceLocation::getPath).toList();
        helper.assertTrue(left.equals(List.of(modifiers)),
                "the station should still ask for " + List.of(modifiers) + ", got " + left + " from " + lines);
        boolean done = lines.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents text
                && text.getKey().equals("gui.forgeweave.planner.nothing_left"));
        helper.assertValueEqual(done, modifiers.length == 0, "nothing left to do");
    }

    private static ItemStack applyAtStation(GameTestHelper helper, Player player, BlockPos pos, ItemStack tool,
            ItemStack first, ItemStack second) {
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(pos);
        blockEntity.container().setItem(0, tool);
        blockEntity.container().setItem(1, first);
        blockEntity.container().setItem(2, second);
        ToolStationMenu menu = ToolAssembly.menu(helper, player, pos, blockEntity);
        menu.broadcastChanges();
        ItemStack output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
        helper.assertFalse(output.isEmpty(), "the station refused " + first + ": " + menu.rejection());
        menu.getSlot(ToolStationMenu.OUTPUT_SLOT).onTake(player, output);
        return output;
    }

    private static Blueprint pickaxe(String head, String binding, String handle, PlannedModifier... modifiers) {
        ToolAssemblyRecipes.Entry entry = ToolAssemblyRecipes.entryFor(new ItemStack(ForgeweaveItems.TOOL_PICKAXE.get()))
                .orElseThrow();
        return new Blueprint(BuiltInRegistries.ITEM.getKey(entry.tool().get()), List.of(id(head), id(binding), id(handle)),
                List.of(modifiers));
    }

    static Blueprint chestplate(PlannedModifier... modifiers) {
        return new Blueprint(
                BuiltInRegistries.ITEM.getKey(ToolAssembly.entryOf(ToolConstants.CHESTPLATE).tool().get()),
                List.of(id("iron"), id("iron")), List.of(modifiers));
    }

    static PlannedModifier planned(String modifier, int level) {
        return new PlannedModifier(id(modifier), level);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }
}
