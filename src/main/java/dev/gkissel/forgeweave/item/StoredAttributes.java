package dev.gkissel.forgeweave.item;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * What another mod finds when it reads {@link DataComponents#ATTRIBUTE_MODIFIERS} off a stack of ours.
 *
 * <p>Our tools and armor store no such component. They work their attributes out from the stack each time
 * ({@link ToolItem#getDefaultAttributeModifiers}), which {@link ItemStack#getAttributeModifiers()} asks for.
 * A mod that reads the component itself would find the empty one every item has, and take a broadsword for a bare
 * hand. {@code mixin.DataComponentHolderMixin} answers such a read with the modifiers of that moment.
 *
 * <p>Nothing is written to the stack, so saves, sync, stacking and a Broken tool's repair don't change. The game
 * doesn't see this answer either: {@code mixin.ItemStackExtensionMixin} keeps
 * {@link ItemStack#getAttributeModifiers()} on what is really stored, so no modifier can count twice.
 */
public final class StoredAttributes {

    /**
     * {@code stored}, or this stack's own modifiers when it is one of ours and nothing is stored.
     *
     * <p>Without the reach on entities: Better Combat takes a reach it finds here for the weapon's whole
     * reach and drops the bonus of its weapon file, so a scythe with Far Reach would lose half a block.
     */
    @Nullable
    public static ItemAttributeModifiers seen(ItemStack stack, @Nullable ItemAttributeModifiers stored) {
        if (stored != null && !stored.modifiers().isEmpty()) {
            return stored;
        }
        if (!isOurs(stack)) {
            return stored;
        }
        ItemAttributeModifiers own = stack.getItem().getDefaultAttributeModifiers(stack);
        if (own.modifiers().isEmpty()) {
            return stored;
        }
        return new ItemAttributeModifiers(own.modifiers().stream()
                .filter(entry -> !entry.attribute().is(Attributes.ENTITY_INTERACTION_RANGE)).toList(),
                stored == null || stored.showInTooltip());
    }

    /**
     * What to store when {@code value} is set on a stack. A mod that puts back what it read, such as vanilla's
     * {@code toggle_tooltips} loot function, would fix today's numbers on the tool for good. Only its tooltip
     * choice is kept then.
     */
    @Nullable
    public static ItemAttributeModifiers toStore(ItemStack stack, @Nullable ItemAttributeModifiers value) {
        if (value == null || value.modifiers().isEmpty()) {
            return value;
        }
        ItemAttributeModifiers seen = seen(stack, null);
        return seen != null && seen.modifiers().equals(value.modifiers())
                ? ItemAttributeModifiers.EMPTY.withTooltip(value.showInTooltip()) : value;
    }

    /** Whether this stack works its attributes out instead of storing them. */
    public static boolean isOurs(ItemStack stack) {
        return stack.getItem() instanceof ToolItem || stack.getItem() instanceof ArmorPieceItem;
    }

    private StoredAttributes() {}
}
