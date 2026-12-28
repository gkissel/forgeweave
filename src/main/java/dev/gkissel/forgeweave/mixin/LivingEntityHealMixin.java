package dev.gkissel.forgeweave.mixin;

import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * Lets Grievous Wound and Mendward count for natural healing. Minecraft 26.4 heals from food, from feeding
 * a mob and over time through a method of its own, and NeoForge only posts {@code LivingHealEvent} for the
 * other one.
 *
 * <p>If NeoForge starts posting it here too, both would apply. {@code NaturalHealingGameTests} fails then,
 * and this mixin can go.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityHealMixin {

    @ModifyVariable(method = "healNaturally", at = @At("HEAD"), argsOnly = true)
    private float forgeweave$woundsAndMendward(float amount) {
        return ForgeweaveTraits.healing((LivingEntity) (Object) this, amount);
    }
}
