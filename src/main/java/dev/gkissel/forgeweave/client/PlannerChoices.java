package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.minecraft.ChatFormatting;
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
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolStats;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;
import dev.gkissel.forgeweave.trait.TraitFamilies;
import dev.gkissel.forgeweave.trait.TraitSides;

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
                case ARMOR -> armor == null ? 0.0F : StationText.worn(armor.armor());
                case TOUGHNESS -> armor == null ? 0.0F : StationText.worn(armor.toughness());
            };
        }
    }

    /**
     * One row of the material picker: the material, the traits it gives the tool from this slot, what
     * there is to know about them on armor ({@link #armorNotes}), and the sorted stat.
     */
    record Choice(ResourceLocation id, Component name, List<Component> traits, List<Component> notes, float value) {}

    private PlannerChoices() {}

    static List<Choice> list(HolderLookup.Provider registries, ToolAssemblyRecipes.Entry entry, Blueprint plan,
            int slot, Sort sort, String filter) {
        String query = filter.strip().toLowerCase(Locale.ROOT);
        List<Choice> list = new ArrayList<>();
        for (ResourceLocation id : Blueprint.materialsFor(registries, entry, slot)) {
            Component name = MaterialDisplay.name(registries, id);
            Material material = MaterialDisplay.lookup(registries, id).orElseThrow();
            List<ResourceLocation> traitIds = ForgeweaveTraits.canonical(ToolAssemblyRecipes.slotTraits(entry, slot, material));
            List<Component> traits = StationText.traits(null, traitIds);
            if (!matches(name, traits, query)) {
                continue;
            }
            float value = sort == Sort.NAME ? 0.0F
                    : plan.with(slot, id).check(registries).map(result -> sort.of(result.built())).orElse(0.0F);
            list.add(new Choice(id, name, traits, armorNotes(registries, entry, plan, slot, material, traitIds), value));
        }
        Comparator<Choice> byName = Comparator.comparing(choice -> choice.name().getString());
        list.sort(sort == Sort.NAME ? byName
                : Comparator.comparingDouble((Choice choice) -> -choice.value()).thenComparing(byName));
        return List.copyOf(list);
    }

    /**
     * For an armor part: what the part gives, the numbers {@code material} has for it, whether that is
     * worse than the plan's plating, then each of {@code traits} that does nothing on armor or that
     * another part of the plan gives already. Empty for a tool.
     */
    private static List<Component> armorNotes(HolderLookup.Provider registries, ToolAssemblyRecipes.Entry entry,
            Blueprint plan, int slot, Material material, List<ResourceLocation> traits) {
        if (entry.constants().category() != ToolConstants.Category.ARMOR) {
            return List.of();
        }
        List<Component> notes = new ArrayList<>();
        ToolConstants.Role role = entry.constants().parts().get(slot).role();
        notes.add(StationText.armorPartRole(role));
        notes.addAll(StationText.armorPartStats(entry.constants(), role, material));
        MaterialDisplay.lookup(registries, plan.materials().getFirst())
                .flatMap(plating -> StationText.worseThanPlating(entry.constants(), slot, material, plating))
                .ifPresent(notes::add);
        Set<ResourceLocation> elsewhere = new HashSet<>();
        for (int other = 0; other < entry.slotCount(); other++) {
            int at = other;
            if (other != slot) {
                MaterialDisplay.lookup(registries, plan.materials().get(other)).ifPresent(given -> elsewhere.addAll(
                        ForgeweaveTraits.canonical(ToolAssemblyRecipes.slotTraits(entry, at, given))));
            }
        }
        for (ResourceLocation trait : traits) {
            if (TraitSides.idleOnArmor(trait)) {
                notes.add(StationText.idleOnArmor(trait));
            } else if (elsewhere.contains(trait)) {
                notes.add(Component.translatable("gui.forgeweave.planner.trait_on_another_part", TraitFamilies.name(trait))
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        return notes;
    }

    /** Name or any trait the material grants in this slot, so "jagged" finds every jagged material. */
    private static boolean matches(Component name, List<Component> traits, String query) {
        return name.getString().toLowerCase(Locale.ROOT).contains(query)
                || traits.stream().anyMatch(trait -> trait.getString().toLowerCase(Locale.ROOT).contains(query));
    }
}
