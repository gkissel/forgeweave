package dev.gkissel.forgeweave.item;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.client.StationText;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.ShippedMaterials;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;
import dev.gkissel.forgeweave.trait.TraitFamilies;

/** Issue #1349: a built item's Shift tooltip names the traits the item carries, part by part. */
class PartSectionTraitsTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void thePartSectionsNameExactlyTheTraitsOnTheStack() throws IOException {
        HolderLookup.Provider registries = ShippedMaterials.registries();
        Set<ResourceLocation> everyTrait = registries.lookupOrThrow(Material.REGISTRY).listElements()
                .flatMap(material -> material.value().traits().all().stream())
                .map(ForgeweaveTraits::canonical).collect(Collectors.toSet());
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            for (ResourceLocation material : Blueprint.materialsFor(registries, entry, 0)) {
                List<ResourceLocation> parts = new ArrayList<>();
                for (int slot = 0; slot < entry.slotCount(); slot++) {
                    parts.add(Blueprint.fitsSlot(registries, entry, slot, material) ? material
                            : Blueprint.materialsFor(registries, entry, slot).get(0));
                }
                ItemStack built = ToolAssemblyRecipes.assemble(registries, entry, parts).orElseThrow();
                List<Component> tooltip = new ArrayList<>();
                if (entry.constants().category() == ToolConstants.Category.ARMOR) {
                    ToolTooltip.appendArmor(built, registries, true, tooltip);
                } else {
                    ToolTooltip.append(built, registries, true, 1.0F, tooltip);
                }
                Set<ResourceLocation> named = new TreeSet<>();
                for (ResourceLocation trait : everyTrait) {
                    String heading = TraitFamilies.name(trait).getString() + ": ";
                    if (tooltip.stream().anyMatch(line -> line.getString().startsWith(heading))) {
                        named.add(trait);
                    }
                }
                assertEquals(new TreeSet<>(StationText.traitIdsOf(built)), named, entry.constants().id() + " in " + material);
            }
        }
    }
}
