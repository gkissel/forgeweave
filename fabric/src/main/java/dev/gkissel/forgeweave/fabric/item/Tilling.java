package dev.gkissel.forgeweave.fabric.item;

import java.util.function.Consumer;

import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * What tilling a block does, with the outcome in plain sight. Vanilla and Fabric API both make theirs with
 * {@code HoeItem.changeIntoState}, whose answer {@code HoeItemMixin} puts in one of these.
 *
 * @param drop what falls out of the block, if anything
 */
public record Tilling(BlockState result, @Nullable ItemLike drop, Consumer<UseOnContext> tilling) implements Consumer<UseOnContext> {
    @Override
    public void accept(UseOnContext context) {
        tilling.accept(context);
    }
}
