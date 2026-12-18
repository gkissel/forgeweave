package dev.gkissel.forgeweave.item;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.Block;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The halberd (issue #1261): a Tool Forge polearm. It has its own item class for its reach, a plain
 * vanilla {@code entity_interaction_range} modifier that the server checks like any other. Its other
 * trick, {@link ForgeweaveInnates#PUNCTURE}, is an ordinary combat seam.
 */
public class HalberdItem extends MeleeWeaponItem {

    /** Added to a player's own 3 blocks, so 4 in all. */
    public static final double REACH_BONUS = 1.0;

    /** Not Far Reach's id, so the two add up instead of replacing each other. */
    private static final ResourceLocation REACH_ID =
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "halberd_reach");

    public HalberdItem(Properties properties, ToolConstants.Entry constants, List<TagKey<Block>> mineableBlocks,
            boolean weapon, @Nullable ForgeweaveInnates.Innate innate) {
        super(properties, constants, mineableBlocks, weapon, innate);
    }

    /** A Broken or unassembled halberd has no attributes at all, so it gets no reach either. */
    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        ItemAttributeModifiers modifiers = super.getDefaultAttributeModifiers(stack);
        if (modifiers.modifiers().isEmpty()) {
            return modifiers;
        }
        return modifiers.withModifierAdded(Attributes.ENTITY_INTERACTION_RANGE,
                new AttributeModifier(REACH_ID, REACH_BONUS, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND);
    }

    /** Vanilla's axe rule, as on every Forgeweave weapon, except that a Broken halberd loses it. */
    @Override
    public boolean canDisableShield(ItemStack stack, ItemStack shield, LivingEntity entity, LivingEntity attacker) {
        return !isBroken(stack) && super.canDisableShield(stack, shield, entity, attacker);
    }
}
