package dev.gkissel.forgeweave.item;

import java.util.function.Consumer;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/**
 * The item {@code ForgeweaveTraits#DUSKSNARE} snares a mob into (issue #886), and the only way a
 * cage is ever obtained -- it is never crafted and never empty. Right-clicking a block lets the mob
 * back out at the clicked face with the NBT it was captured with, and <b>consumes</b> the cage:
 * one-shot rather than an emptied-and-reusable container, so there is no second, empty item state to
 * name, model or explain (an empty cage would do nothing anyway -- the snare makes filled ones, it
 * does not fill given ones).
 */
public class DuskCageItem extends Item {

    public DuskCageItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    /** Names the captive: by its own name if it has one, and by its kind if not. */
    @Override
    public Component getName(ItemStack stack) {
        CapturedMob captured = stack.get(ForgeweaveDataComponents.CAPTURED_MOB.get());
        return captured == null
                ? super.getName(stack)
                : Component.translatable("item.forgeweave.dusk_cage.filled",
                        captured.customName().<Component>map(Component::literal).orElseGet(captured::name));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(contents(stack).withStyle(ChatFormatting.GRAY));
    }

    /** The tooltip line. For a mob with its own name it says the kind as well, because the item name does not. */
    static MutableComponent contents(ItemStack stack) {
        CapturedMob captured = stack.get(ForgeweaveDataComponents.CAPTURED_MOB.get());
        if (captured == null) {
            return Component.translatable("tooltip.forgeweave.dusk_cage.empty");
        }
        return captured.customName()
                .map(name -> Component.translatable("tooltip.forgeweave.dusk_cage.named", captured.name(), name))
                .orElseGet(() -> Component.translatable("tooltip.forgeweave.dusk_cage", captured.name()));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        CapturedMob captured = stack.get(ForgeweaveDataComponents.CAPTURED_MOB.get());
        if (captured == null) {
            return InteractionResult.PASS;
        }
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        Vec3 pos = Vec3.atBottomCenterOf(context.getClickedPos().relative(context.getClickedFace()));
        float yRot = context.getPlayer() == null ? 0.0F : context.getPlayer().getYRot();
        if (captured.release(level, pos, yRot).isEmpty()) {
            return InteractionResult.FAIL;
        }
        stack.shrink(1);
        return InteractionResult.CONSUME;
    }
}
