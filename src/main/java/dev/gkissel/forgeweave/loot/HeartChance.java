package dev.gkissel.forgeweave.loot;

import java.util.Set;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.modifier.VitalHearts;

/**
 * {@code forgeweave:heart_chance}, the roll behind Vital's hearts (issue #1500). The chance sits in the
 * server config and not in the loot table because clients never get loot tables, and the recipe viewers
 * show it. A machine that kills as a fake player rolls nothing, so no farm runs without anybody there.
 */
public record HeartChance(VitalHearts heart) implements LootItemCondition {

    public static final DeferredRegister<LootItemConditionType> LOOT_CONDITIONS =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, Forgeweave.MODID);

    public static final MapCodec<HeartChance> CODEC =
            VitalHearts.CODEC.fieldOf("heart").xmap(HeartChance::new, HeartChance::heart);

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> TYPE =
            LOOT_CONDITIONS.register("heart_chance", () -> new LootItemConditionType(CODEC));

    @Override
    public LootItemConditionType getType() {
        return TYPE.get();
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.LAST_DAMAGE_PLAYER, LootContextParams.ATTACKING_ENTITY);
    }

    @Override
    public boolean test(LootContext context) {
        Player player = context.getParamOrNull(LootContextParams.LAST_DAMAGE_PLAYER);
        if (!VitalHearts.enabled() || player == null || player.isFakePlayer()) {
            return false;
        }
        int looting = context.getParamOrNull(LootContextParams.ATTACKING_ENTITY) instanceof LivingEntity killer
                ? EnchantmentHelper.getEnchantmentLevel(context.getLevel().registryAccess()
                        .lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING), killer) : 0;
        return context.getRandom().nextFloat() < heart.chance(looting);
    }
}
