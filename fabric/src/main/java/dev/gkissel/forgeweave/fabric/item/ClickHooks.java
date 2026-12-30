package dev.gkissel.forgeweave.fabric.item;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;

import dev.gkissel.forgeweave.fabric.event.NeoForge;
import dev.gkissel.forgeweave.fabric.event.PlayerInteractEvent;

/** The steps of a click on a block that the client and the server share. */
public final class ClickHooks {

    public static PlayerInteractEvent.RightClickBlock clickBlock(Player player, InteractionHand hand, BlockHitResult hit) {
        return NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, hand, hit));
    }

    public static InteractionResult useFirst(@Nullable PlayerInteractEvent.RightClickBlock click, ItemStack stack, UseOnContext context) {
        if (!ItemHooks.answers(stack) || click != null && click.getUseItem() == TriState.FALSE) {
            return InteractionResult.PASS;
        }
        return stack.getItem().onItemUseFirst(stack, context);
    }

    public static boolean skipBlock(@Nullable PlayerInteractEvent.RightClickBlock click, boolean skip) {
        return click == null ? skip : switch (click.getUseBlock()) {
            case TRUE -> false;
            case FALSE -> true;
            case DEFAULT -> skip;
        };
    }

    private ClickHooks() {}
}
