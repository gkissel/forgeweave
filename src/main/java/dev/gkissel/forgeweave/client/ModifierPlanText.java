package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierCost;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.ModifierPlan;
import dev.gkissel.forgeweave.modifier.PlannedModifier;

/** How a planned modifier, its price and the reason it cannot go on are worded (issue #1562). */
public final class ModifierPlanText {
    private static final String REFUSED = "gui.forgeweave.planner.refused";
    private static final String TITLE = "gui.forgeweave.planner.title_says";

    /**
     * What a plan calls a modifier: its own name and the level, {@code Sharpness II}, in its color. The
     * finished tool says "Sharper" there, which means nothing to someone who picked Sharpness from a list.
     * An id nothing here knows shows bare, in red.
     */
    public static MutableComponent name(ResourceLocation id, int level) {
        if (!Language.getInstance().has("modifier." + id.getNamespace() + "." + id.getPath() + ".name")) {
            return Component.translatable("gui.forgeweave.planner.missing_modifier", id.toString())
                    .withStyle(ChatFormatting.RED);
        }
        MutableComponent name = ModifierApplication.name(id).copy();
        if (level > 1) {
            name.append(CommonComponents.SPACE).append(Component.translatableWithFallback(
                    "enchantment.level." + level, Integer.toString(level)));
        }
        return name.withStyle(Style.EMPTY.withColor(ForgeweaveModifiers.color(id)));
    }

    /** {@code 72 Nether Quartz}. An ingredient that takes several items says so, as Fins does with fish. */
    static Component need(ModifierCost.Need need) {
        return Component.translatable(need.anyOf() ? "gui.forgeweave.planner.cost.any" : "gui.forgeweave.planner.cost.item",
                need.count(), need.icon().getHoverName());
    }

    /** One line per thing to bring. Recipes that can stand in for each other share a line. */
    static List<Component> cost(List<ModifierCost> steps) {
        List<Component> lines = new ArrayList<>();
        for (ModifierCost step : steps) {
            if (step.recipes().size() == 1) {
                step.needs(step.recipes().get(0)).forEach(need -> lines.add(need(need)));
                continue;
            }
            Component line = null;
            for (var recipe : step.recipes()) {
                MutableComponent option = Component.empty();
                for (ModifierCost.Need need : step.needs(recipe)) {
                    option.append(option.getSiblings().isEmpty() ? "" : ", ").append(need(need));
                }
                line = line == null ? option : Component.translatable("gui.forgeweave.planner.cost.or", line, option);
            }
            lines.add(line);
        }
        return lines;
    }

    /** What {@code id} costs from no level up to {@code level}. */
    static List<Component> cost(HolderLookup.Provider registries, ResourceLocation id, int level) {
        return level <= 0 ? List.of()
                : cost(ModifierCost.steps(registries, id, 0, new PlannedModifier(id, level).units()));
    }

    /** What the next level after {@code level} costs. */
    static List<Component> nextCost(HolderLookup.Provider registries, ResourceLocation id, int level) {
        return cost(ModifierCost.steps(registries, id, level == 0 ? 0 : new PlannedModifier(id, level).units(),
                new PlannedModifier(id, level + 1).units()));
    }

    /** The planner's extra lines under a plan's modifiers: what was refused and why, then the whole bill. */
    static List<Component> summary(HolderLookup.Provider registries, ModifierPlan.Result plan) {
        List<Component> lines = new ArrayList<>();
        for (ModifierPlan.Step step : plan.steps()) {
            step.problem().ifPresent(problem -> lines.add(Component.empty()
                    .append(name(step.planned().id(), step.planned().level())).append(": ").append(problem)
                    .withStyle(ChatFormatting.RED)));
        }
        List<Component> cost = plan.steps().stream()
                .flatMap(step -> cost(registries, step.planned().id(), step.level()).stream()).toList();
        if (!cost.isEmpty()) {
            lines.add(null);
            lines.add(Component.translatable("gui.forgeweave.planner.cost").withStyle(ChatFormatting.UNDERLINE));
            cost.forEach(line -> lines.add(line.copy().withStyle(ChatFormatting.GRAY)));
        }
        return lines;
    }

    /**
     * What is left to do to {@code tool} before it is the planned one: done ones in green, and for the rest
     * how much of each reagent {@code carried} already holds. {@code whole} is the plan checked on a new tool.
     */
    public static List<Component> remaining(HolderLookup.Provider registries, ModifierPlan.Result whole, ItemStack tool,
            Iterable<ItemStack> carried) {
        List<PlannedModifier> missing = whole.steps().stream().map(ModifierPlan.Step::planned)
                .filter(planned -> !ModifierPlan.has(registries, tool, planned)).toList();
        ModifierPlan.Result here = ModifierPlan.check(registries, tool, missing);
        List<Component> lines = new ArrayList<>();
        boolean left = false;
        for (ModifierPlan.Step step : whole.steps()) {
            PlannedModifier planned = step.planned();
            MutableComponent name = Component.literal(" * ").append(name(planned.id(), planned.level()));
            Optional<Component> problem = here.problem(planned.id());
            boolean replaced = step.problem().isEmpty() && ForgeweaveModifiers.entry(whole.built(), planned.id()) == null;
            if (!missing.contains(planned) || problem.isPresent() && replaced) {
                lines.add(name.withStyle(ChatFormatting.GREEN));
            } else if (problem.isPresent()) {
                lines.addAll(notAllowed(name, problem.get()));
            } else {
                left = true;
                lines.add(name);
                ModifierEntry entry = ForgeweaveModifiers.entry(tool, planned.id());
                for (ModifierCost cost : ModifierCost.steps(registries, planned.id(), entry == null ? 0 : entry.level(),
                        planned.units())) {
                    lines.addAll(carried(cost, carried));
                }
            }
        }
        if (!left) {
            lines.add(Component.translatable("gui.forgeweave.planner.nothing_left").withStyle(ChatFormatting.GREEN));
        }
        return lines;
    }

    /** One line per reagent of whichever recipe {@code carried} can pay for, or of the first when it can't. */
    private static List<Component> carried(ModifierCost cost, Iterable<ItemStack> carried) {
        List<ModifierCost.Need> needs = cost.recipes().stream().map(cost::needs)
                .filter(all -> all.stream().allMatch(need -> need.held(carried) >= need.count()))
                .findFirst().orElseGet(() -> cost.needs(cost.recipes().get(0)));
        List<Component> lines = new ArrayList<>();
        for (ModifierCost.Need need : needs) {
            int held = need.held(carried);
            lines.add(Component.literal("   ").append(Component.translatable("gui.forgeweave.planner.cost.held", held,
                            need.count(), need.icon().getHoverName()))
                    .withStyle(held < need.count() ? ChatFormatting.RED : ChatFormatting.GRAY));
        }
        return lines;
    }

    /** The planned modifiers by name, for a station whose tool is not built yet. */
    static List<Component> later(ModifierPlan.Result whole) {
        List<Component> lines = new ArrayList<>();
        if (!whole.steps().isEmpty()) {
            lines.add(Component.translatable("gui.forgeweave.planner.then_add").withStyle(ChatFormatting.GRAY));
        }
        for (ModifierPlan.Step step : whole.steps()) {
            MutableComponent name = Component.literal(" * ").append(name(step.planned().id(), step.planned().level()));
            step.problem().ifPresentOrElse(problem -> lines.addAll(notAllowed(name, problem)), () -> lines.add(name));
        }
        return lines;
    }

    private static List<Component> notAllowed(Component name, Component problem) {
        Style why = Style.EMPTY.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, problem));
        return List.of(Component.empty().append(name).withStyle(why.withColor(ChatFormatting.DARK_GRAY)),
                Component.literal("   ").append(Component.translatable("gui.forgeweave.planner.not_allowed"))
                        .withStyle(why.withColor(ChatFormatting.GOLD)));
    }

    /** The slots a level takes: {@code 1 slot}, or {@code free} for one that takes none or adds some. */
    static Component slots(int cost) {
        return cost <= 0 ? Component.translatable("gui.forgeweave.planner.slots.none")
                : cost == 1 ? Component.translatable("gui.forgeweave.planner.slots.one")
                : Component.translatable("gui.forgeweave.planner.slots.many", cost);
    }

    /**
     * A station refusal in a word or two, for the end of a list row. The full sentence is in the tooltip.
     * A refusal with no short form of its own, from a newer rule or another mod, reads "can't add".
     */
    static Component shortReason(Component problem, int slotCost) {
        String reason = reason(problem);
        if (reason.equals("no_slots") && slotCost > 1) {
            return slots(slotCost);
        }
        return shorter(REFUSED, reason);
    }

    /**
     * A refusal or an error in a few words, for the planner's title line. Each of these fits the line, which
     * {@code PlannerTitleTextTest} measures. The full sentence is in the tooltip.
     */
    static Component titleReason(Component problem, int slotCost) {
        String reason = reason(problem);
        if (reason.equals("no_slots") && slotCost > 1) {
            return Component.translatable(TITLE + ".needs_slots", slotCost);
        }
        return shorter(TITLE, reason);
    }

    /** {@code no_slots} for {@code gui.forgeweave.modifier.no_slots}. Empty for text that has no key. */
    private static String reason(Component problem) {
        String key = problem.getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
        return key.substring(key.lastIndexOf('.') + 1);
    }

    private static Component shorter(String family, String reason) {
        String key = family + "." + reason;
        return Component.translatable(!reason.isEmpty() && Language.getInstance().has(key) ? key : family);
    }

    /** The first refusal in {@code after} that {@code before} did not have, {@code added}'s own one first. */
    static Optional<Component> newProblem(ModifierPlan.Result before, ModifierPlan.Result after, ResourceLocation added) {
        return after.problem(added).or(() -> after.steps().stream()
                .filter(step -> step.problem().isPresent() && before.problem(step.planned().id()).isEmpty())
                .findFirst().flatMap(ModifierPlan.Step::problem));
    }

    private ModifierPlanText() {}
}
