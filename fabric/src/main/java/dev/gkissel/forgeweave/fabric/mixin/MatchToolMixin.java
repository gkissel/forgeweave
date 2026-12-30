package dev.gkissel.forgeweave.fabric.mixin;

import java.util.Optional;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.MatchTool;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.event.NeoForge;
import dev.gkissel.forgeweave.fabric.item.ItemAbilities;
import dev.gkissel.forgeweave.fabric.item.ItemHooks;

/**
 * Lets a tool that cuts like shears get what shears get. NeoForge rewrites vanilla's loot tables for this;
 * here a table that asks for shears by name is asked again with a pair of them, and that works for the
 * tables of other mods too. The same goes for a table that asks for an enchantment.
 */
@Mixin(MatchTool.class)
abstract class MatchToolMixin {
    @Shadow
    public abstract Optional<ItemPredicate> predicate();

    /** What a modifier grants counts for drops too, though the stack does not store it. */
    @ModifyExpressionValue(method = "test(Lnet/minecraft/world/level/storage/loot/LootContext;)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/loot/LootContext;getParamOrNull(Lnet/minecraft/world/level/storage/loot/parameters/LootContextParam;)Ljava/lang/Object;"))
    private Object forgeweave$grantedEnchantments(Object tool) {
        return tool instanceof ItemStack stack ? ItemHooks.withAllEnchantments(stack) : tool;
    }

    @ModifyReturnValue(method = "test(Lnet/minecraft/world/level/storage/loot/LootContext;)Z", at = @At("RETURN"))
    private boolean forgeweave$shears(boolean matches, LootContext context) {
        if (matches || predicate().isEmpty()) {
            return matches;
        }
        ItemStack tool = context.getParamOrNull(LootContextParams.TOOL);
        return tool != null && ItemHooks.answers(tool)
                && predicate().get().items().map(items -> items.contains(Items.SHEARS.builtInRegistryHolder())).orElse(false)
                && tool.canPerformAction(ItemAbilities.SHEARS_DIG)
                && predicate().get().test(Items.SHEARS.getDefaultInstance());
    }
}
