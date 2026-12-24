package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolStats;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/** The planner's material list: which materials fit a part, filtered and sorted (issue #1240). */
final class PlannerChoices {
    /** How the material picker orders its list; each stat sorts best first. */
    enum Sort {
        NAME, DURABILITY, MINING_SPEED, ATTACK, ARMOR, TOUGHNESS;

        Component label() {
            return Component.translatable("gui.forgeweave.planner.sort." + name().toLowerCase(Locale.ROOT));
        }

        static List<Sort> forTool(boolean armor) {
            return armor ? List.of(NAME, DURABILITY, ARMOR, TOUGHNESS) : List.of(NAME, DURABILITY, MINING_SPEED, ATTACK);
        }

        float of(ItemStack built) {
            ArmorStats armor = built.get(ForgeweaveDataComponents.ARMOR_STATS.get());
            ToolStats.Stats tool = armor == null ? ForgeweaveModifiers.effectiveStats(built) : null;
            return switch (this) {
                case NAME -> 0.0F;
                case DURABILITY -> built.getOrDefault(DataComponents.MAX_DAMAGE, 0);
                case MINING_SPEED -> tool == null ? 0.0F : tool.miningSpeed();
                case ATTACK -> tool == null ? 0.0F : tool.attackDamage();
                case ARMOR -> armor == null ? 0.0F : armor.armor();
                case TOUGHNESS -> armor == null ? 0.0F : armor.toughness();
            };
        }
    }

    /** One row of the material picker: the material, the traits it gives the tool from this slot, and the sorted stat. */
    record Choice(ResourceLocation id, Component name, List<Component> traits, float value) {}

    private PlannerChoices() {}

    static List<Choice> list(HolderLookup.Provider registries, ToolAssemblyRecipes.Entry entry, Blueprint plan,
            int slot, Sort sort, String filter) {
        String query = filter.strip().toLowerCase(Locale.ROOT);
        List<Choice> list = new ArrayList<>();
        for (ResourceLocation id : Blueprint.materialsFor(registries, entry, slot)) {
            Component name = MaterialDisplay.name(registries, id);
            Material material = MaterialDisplay.lookup(registries, id).orElseThrow();
            List<Component> traits = StationText.traits(null,
                    ForgeweaveTraits.canonical(ToolAssemblyRecipes.slotTraits(entry, slot, material)));
            if (!matches(name, traits, query)) {
                continue;
            }
            float value = sort == Sort.NAME ? 0.0F
                    : plan.with(slot, id).preview(registries).map(sort::of).orElse(0.0F);
            list.add(new Choice(id, name, traits, value));
        }
        Comparator<Choice> byName = Comparator.comparing(choice -> choice.name().getString());
        list.sort(sort == Sort.NAME ? byName
                : Comparator.comparingDouble((Choice choice) -> -choice.value()).thenComparing(byName));
        return List.copyOf(list);
    }

    /** Name or any trait the material grants in this slot, so "jagged" finds every jagged material. */
    private static boolean matches(Component name, List<Component> traits, String query) {
        return name.getString().toLowerCase(Locale.ROOT).contains(query)
                || traits.stream().anyMatch(trait -> trait.getString().toLowerCase(Locale.ROOT).contains(query));
    }
}
