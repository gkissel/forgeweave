package dev.gkissel.forgeweave.item;

import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * The slime boots (issue #452, parity audit T21): upstream 1.12's {@code gadgets/item/ItemSlimeBoots}
 * plus {@code library/SlimeBounceHandler} (the latter in {@link SlimeBounceHandler}; NOTICE.md).
 * Landing in them from more than two blocks costs no fall damage and throws the wearer back up;
 * crouching through the landing cancels the bounce and takes a fifth of the damage instead.
 *
 * <p>Upstream's boots carry no armour, no toughness and no enchantability -- its
 * {@code getAttributeModifiers} returns an empty multimap on purpose ("all our armor values are 0,
 * causing a weird tooltip"), which this item reproduces by carrying no attribute modifiers at all:
 * since 1.21.2 armour is a plain item plus an {@code equippable} component, so there is no armour
 * material to contribute a zero-valued Armor modifier and its empty "When on Feet" header.
 *
 * <h2>Which side does what</h2>
 *
 * <p>Exactly upstream's split. {@link #onFall} runs on both: the client sets the rebound velocity
 * (player movement is client-authoritative, so this is the side that can), the server cancels the
 * fall damage. The rebound itself is handed to {@link SlimeBounceHandler}, upstream's own shared
 * class: it re-applies the velocity at the end of the tick, and the wearer keeps most of their
 * horizontal momentum for as long as they stay in the air. Since 26.4 the fall check comes after the
 * move that landed, when the ground has already stopped the wearer, so the impact speed is read off
 * that move ({@link #impactSpeed}).
 */
public class SlimeBootsItem extends Item {

    /**
     * Upstream's {@code ItemSlimeBoots.SLIME_MATERIAL} (no defense, no enchantability, no toughness),
     * reduced to what is left of an armour material since 1.21.2: the worn-texture asset. Its client
     * file {@code equipment/slime.json} names the one humanoid layer {@code forgeweave:derived/slime}
     * ({@link #SLIME_LAYER}), {@code derived} because derived art belongs in a {@code derived} folder
     * (CLAUDE.md).
     */
    public static final ResourceKey<EquipmentAsset> SLIME_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Forgeweave.MODID, "slime"));
    /** The worn layer's texture id ({@code textures/entity/equipment/humanoid/derived/slime.png}). */
    public static final Identifier SLIME_LAYER = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "derived/slime");

    /** Upstream's {@code event.getDistance() > 2}: shorter drops are left to vanilla. */
    private static final float MIN_BOUNCE_DISTANCE = 2.0F;
    /** Upstream's {@code motionY *= -0.9}: each rebound keeps nine tenths of the impact speed. */
    private static final double BOUNCE_RETENTION = -0.9;
    /** Upstream's {@code 0.91 + 0.04}: undoes most of one tick of air drag on the landing tick. */
    private static final double LANDING_DRAG_RELIEF = 0.95;
    /** Upstream's {@code event.setDamageMultiplier(0.2f)} for a crouched landing. */
    private static final float CROUCHED_DAMAGE_MULTIPLIER = 0.2F;
    public SlimeBootsItem(Properties properties) {
        super(properties.stacksTo(1).component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.FEET)
                .setEquipSound(SoundEvents.SLIME_BLOCK.placeSound().orElseThrow()).setAsset(SLIME_ASSET).build()));
    }

    /** Upstream's {@code item.tconstruct.slime_boots.tooltip}. */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        tooltip.accept(Component.translatable("tooltip.forgeweave.slime_boots").withStyle(ChatFormatting.GRAY));
    }

    /** The vertical speed {@code entity} was moving at when this tick's movement hit the ground. */
    public static double impactSpeed(LivingEntity entity) {
        return entity.finalMovementsThisTick.stream()
                .flatMap(movement -> movement.axisDependentOriginalMovement().stream())
                .mapToDouble(wanted -> wanted.y)
                .min().orElse(entity.getDeltaMovement().y);
    }

    /** Upstream's {@code ItemSlimeBoots#onFall}. */
    public static void onFall(LivingFallEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.getItemBySlot(EquipmentSlot.FEET).getItem() instanceof SlimeBootsItem)) {
            return;
        }

        boolean client = entity.level().isClientSide();
        if (!entity.isShiftKeyDown() && event.getDistance() > MIN_BOUNCE_DISTANCE) {
            event.setDamageMultiplier(0.0F);
            entity.resetFallDistance();
            if (client) {
                Vec3 movement = entity.getDeltaMovement();
                entity.setDeltaMovement(movement.x / LANDING_DRAG_RELIEF, impactSpeed(entity) * BOUNCE_RETENTION,
                        movement.z / LANDING_DRAG_RELIEF);
                entity.needsSync = true;
                entity.setOnGround(false);
            } else {
                // Upstream: "we don't care about previous cancels, since we just bounceeeee".
                event.setCanceled(true);
            }
            entity.playSound(SoundEvents.SLIME_SQUISH, 1.0F, 1.0F);
            if (entity instanceof Player player) {
                SlimeBounceHandler.addBounceHandler(player, entity.getDeltaMovement().y);
            }
        } else if (!client && entity.isShiftKeyDown()) {
            event.setDamageMultiplier(CROUCHED_DAMAGE_MULTIPLIER);
        }
    }
}
