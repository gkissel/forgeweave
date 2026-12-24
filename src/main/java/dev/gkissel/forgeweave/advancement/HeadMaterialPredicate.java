package dev.gkissel.forgeweave.advancement;

import java.util.List;

import com.mojang.serialization.Codec;

import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolMaterials;

/**
 * An item predicate for "a tool with a head of this material", so the two head steps of the mining
 * ladder can stay on vanilla's {@code inventory_changed} trigger: {@code "predicates":
 * {"forgeweave:head_material": "forgeweave:iron"}}. Vanilla's own component predicate compares the
 * whole {@link ToolMaterials}, handle and binding included.
 *
 * <p>Only {@link ToolConstants.Role#HEAD} slots count. A bow's limb and an armor piece's plating are
 * also {@link ToolMaterials#head()}, but nobody would call either a head.
 */
public record HeadMaterialPredicate(ResourceLocation material) implements ItemSubPredicate {

    public static final Codec<HeadMaterialPredicate> CODEC =
            ResourceLocation.CODEC.xmap(HeadMaterialPredicate::new, HeadMaterialPredicate::material);

    public static final DeferredRegister<ItemSubPredicate.Type<?>> TYPES =
            DeferredRegister.create(Registries.ITEM_SUB_PREDICATE_TYPE, Forgeweave.MODID);

    public static final DeferredHolder<ItemSubPredicate.Type<?>, ItemSubPredicate.Type<HeadMaterialPredicate>> TYPE =
            TYPES.register("head_material", () -> new ItemSubPredicate.Type<>(CODEC));

    @Override
    public boolean matches(ItemStack stack) {
        ToolMaterials materials = stack.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        if (materials == null) {
            return false;
        }
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            if (stack.is(entry.tool().get())) {
                return hasHead(entry.constants().parts(), materials.parts());
            }
        }
        return false;
    }

    private boolean hasHead(List<ToolConstants.PartSlot> slots, List<ResourceLocation> materials) {
        for (int i = 0; i < Math.min(slots.size(), materials.size()); i++) {
            if (slots.get(i).role() == ToolConstants.Role.HEAD && materials.get(i).equals(material)) {
                return true;
            }
        }
        return false;
    }
}
