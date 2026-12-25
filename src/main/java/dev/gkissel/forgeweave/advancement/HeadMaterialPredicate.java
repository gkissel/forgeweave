package dev.gkissel.forgeweave.advancement;

import java.util.List;

import com.mojang.serialization.Codec;

import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.predicates.DataComponentPredicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemInstance;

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
 *
 * <p>26.1 turned item sub-predicates into predicates over components alone. {@code ItemPredicate} still
 * hands over the item it tests, which is where the slot roles come from.
 */
public record HeadMaterialPredicate(Identifier material) implements DataComponentPredicate {

    public static final Codec<HeadMaterialPredicate> CODEC =
            Identifier.CODEC.xmap(HeadMaterialPredicate::new, HeadMaterialPredicate::material);

    public static final DeferredRegister<DataComponentPredicate.Type<?>> TYPES =
            DeferredRegister.create(Registries.DATA_COMPONENT_PREDICATE_TYPE, Forgeweave.MODID);

    public static final DeferredHolder<DataComponentPredicate.Type<?>, DataComponentPredicate.Type<HeadMaterialPredicate>> TYPE =
            TYPES.register("head_material", () -> new DataComponentPredicate.ConcreteType<>(CODEC));

    @Override
    public boolean matches(DataComponentGetter components) {
        ToolMaterials materials = components.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        if (materials == null || !(components instanceof ItemInstance stack)) {
            return false;
        }
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            if (stack.is(entry.tool().get())) {
                return hasHead(entry.constants().parts(), materials.parts());
            }
        }
        return false;
    }

    private boolean hasHead(List<ToolConstants.PartSlot> slots, List<Identifier> materials) {
        for (int i = 0; i < Math.min(slots.size(), materials.size()); i++) {
            if (slots.get(i).role() == ToolConstants.Role.HEAD && materials.get(i).equals(material)) {
                return true;
            }
        }
        return false;
    }
}
