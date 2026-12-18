package dev.gkissel.forgeweave.item;

import java.util.List;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The spear (issue #1261): a {@link MeleeWeaponItem} that reaches further than a sword.
 *
 * <p>The reach is vanilla's own {@code entity_interaction_range} attribute and nothing else, so the
 * client's crosshair pick, the server's check on the attack packet and every other mod that reads the
 * attribute agree on it. It is added on top of {@link ToolItem#getDefaultAttributeModifiers} rather
 * than stored on the stack, which is what takes it away while the spear is Broken: the superclass
 * answers {@code EMPTY} then, and there is nothing here to add to. It has an id of its own, so the
 * Far Reach modifier's bonus to the same attribute stacks with it.
 *
 * <p>It mines nothing, like vanilla's trident. Its close-range penalty and its charge bonus are
 * {@link ForgeweaveInnates#SPEAR_THRUST}, a combat seam like every other innate.
 */
public class SpearItem extends MeleeWeaponItem {

    /** Blocks added to the holder's entity interaction range, 3 for a survival player. */
    public static final double REACH_BONUS = 1.5;

    private static final AttributeModifier REACH = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "spear_reach"), REACH_BONUS,
            AttributeModifier.Operation.ADD_VALUE);

    public SpearItem(Properties properties) {
        super(properties, ToolConstants.SPEAR, List.of(), true, ForgeweaveInnates.SPEAR_THRUST);
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        ItemAttributeModifiers base = super.getDefaultAttributeModifiers(stack);
        return base.modifiers().isEmpty() ? base
                : base.withModifierAdded(Attributes.ENTITY_INTERACTION_RANGE, REACH, EquipmentSlotGroup.MAINHAND);
    }

    /** {@link ToolItem} ties this to the durability a hit costs; a spear is cheap to hit with but no axe. */
    @Override
    public boolean canDisableShield(ItemStack stack, ItemStack shield, LivingEntity entity, LivingEntity attacker) {
        return false;
    }
}
