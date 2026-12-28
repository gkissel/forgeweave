package dev.gkissel.forgeweave.compat.apotheosis;

import java.util.List;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/** Stands in for the root project's class while Apotheosis has no Fabric build. Nothing here is ever asked. */
final class ApotheosisGemBonuses implements ApotheosisSockets.Bridge {
    @Override
    public boolean canSeat(ItemStack target, ItemStack gem) {
        return false;
    }

    @Override
    public List<ApotheosisSockets.AttributeGrant> attributeGrants(ItemStack stack) {
        return List.of();
    }

    @Override
    public float durabilityFraction(ItemStack stack) {
        return 0.0F;
    }

    @Override
    public float protection(ItemStack stack, DamageSource source) {
        return 0.0F;
    }

    @Override
    public float reduceDamage(ItemStack stack, DamageSource source, LivingEntity defender, float amount) {
        return amount;
    }

    @Override
    public void afterAttack(ItemStack stack, LivingEntity attacker, @Nullable Entity target) {}

    @Override
    public void afterHurt(ItemStack stack, LivingEntity defender, DamageSource source) {}
}
