package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierCost;
import dev.gkissel.forgeweave.modifier.ModifierPlan;
import dev.gkissel.forgeweave.modifier.PlannedModifier;
import dev.gkissel.forgeweave.planner.Blueprint;

/**
 * The planner's modifier list (issue #1562): every modifier that fits the planned piece, and whether the
 * plan can take one more level of it.
 */
final class PlannerModifiers {

    /**
     * One row.
     *
     * @param level the level the plan has, 0 when it is not planned
     * @param max the last level there is
     * @param icon the first item that applies it
     * @param slots what one more level costs in modifier slots
     * @param problem why the planned level does not fit, or empty
     * @param refusal why one more level cannot be added, or empty when it can
     * @param removes the planned modifiers it takes the place of, which leave the plan when it is added
     */
    record Row(ResourceLocation id, int level, int max, ItemStack icon, int slots, Optional<Component> problem,
            Optional<Component> refusal, List<ResourceLocation> removes, List<Component> nextCost) {

        boolean planned() {
            return level > 0;
        }

        Component name() {
            return ModifierPlanText.name(id, Math.max(1, level));
        }

        List<Component> describe() {
            List<Component> lines = new ArrayList<>();
            lines.add(name());
            if (max > 0) {
                lines.add(ModifierApplication.description(id).copy().withStyle(ChatFormatting.GRAY));
            }
            if (max > 1) {
                lines.add(planned() ? Component.translatable("gui.forgeweave.planner.level", level, max)
                        : Component.translatable("gui.forgeweave.planner.up_to_level", max));
            }
            if (level < max) {
                lines.add(Component.translatable(planned() ? "gui.forgeweave.planner.next_level_takes"
                        : "gui.forgeweave.planner.takes", ModifierPlanText.slots(slots)));
                nextCost.forEach(cost -> lines.add(Component.translatable("gui.forgeweave.planner.costs", cost)));
            }
            removes.forEach(other -> lines.add(Component.translatable("gui.forgeweave.planner.replaces",
                    ModifierApplication.name(other)).withStyle(ChatFormatting.GOLD)));
            problem.or(() -> refusal).ifPresent(reason -> lines.add(reason.copy().withStyle(ChatFormatting.RED)));
            return lines;
        }
    }

    /**
     * Every row for {@code plan}: the ones in {@code first}, then the rest by name. The caller keeps
     * {@code first} the same from click to click. A row that moved to the top as soon as it was planned
     * would leave another modifier under the cursor for the second click.
     */
    static List<Row> rows(HolderLookup.Provider registries, Blueprint plan, ItemStack bare, ModifierPlan.Result now,
            List<ResourceLocation> first) {
        Set<ResourceLocation> all = new LinkedHashSet<>(ModifierPlan.fitting(registries, bare));
        plan.modifiers().forEach(modifier -> all.add(modifier.id()));
        Set<ResourceLocation> ids = new LinkedHashSet<>(first);
        ids.retainAll(all);
        all.stream().sorted(Comparator.comparing(id -> ModifierApplication.name(id).getString())).forEach(ids::add);
        List<Row> rows = new ArrayList<>(ids.size());
        for (ResourceLocation id : ids) {
            int level = plan.modifierLevel(id);
            Blueprint next = plan.withModifier(id, level + 1);
            ModifierPlan.Result more = ModifierPlan.check(registries, bare, next.modifiers());
            List<ResourceLocation> removes = plan.modifiers().stream().map(PlannedModifier::id)
                    .filter(other -> next.modifierLevel(other) == 0).toList();
            Optional<Component> refusal = ModifierPlanText.newProblem(now, more, id);
            rows.add(new Row(id, level, ModifierCost.maxLevel(registries, id), icon(registries, id),
                    ModifierPlan.slotCost(id, level), now.problem(id),
                    refusal, refusal.isPresent() ? List.of() : removes, ModifierPlanText.nextCost(registries, id, level)));
        }
        return List.copyOf(rows);
    }

    private static ItemStack icon(HolderLookup.Provider registries, ResourceLocation id) {
        List<ModifierCost> steps = ModifierCost.steps(registries, id, 0, 1);
        return steps.isEmpty() ? ItemStack.EMPTY
                : steps.get(0).needs(steps.get(0).recipes().get(0)).get(0).icon();
    }

    /** The rows whose name or effect contains {@code query}. {@code byName} drops the order they came in. */
    static List<Row> list(List<Row> rows, String query, boolean byName) {
        String wanted = query.strip().toLowerCase(Locale.ROOT);
        return rows.stream()
                .filter(row -> contains(row.name(), wanted) || contains(ModifierApplication.description(row.id()), wanted))
                .sorted(byName ? Comparator.comparing(row -> row.name().getString()) : (a, b) -> 0)
                .toList();
    }

    private static boolean contains(Component text, String query) {
        return text.getString().toLowerCase(Locale.ROOT).contains(query);
    }

    private PlannerModifiers() {}
}
