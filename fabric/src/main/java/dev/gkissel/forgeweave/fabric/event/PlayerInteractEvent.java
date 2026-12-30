package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** A player uses a hand on something. Client and server each post their own. */
public abstract class PlayerInteractEvent extends PlayerEvent implements ICancellableEvent {
    private final InteractionHand hand;
    private final BlockPos pos;
    private InteractionResult cancellationResult = InteractionResult.PASS;

    protected PlayerInteractEvent(Player player, InteractionHand hand, BlockPos pos) {
        super(player);
        this.hand = hand;
        this.pos = pos;
    }

    public InteractionHand getHand() {
        return hand;
    }

    public ItemStack getItemStack() {
        return getEntity().getItemInHand(hand);
    }

    public BlockPos getPos() {
        return pos;
    }

    public Level getLevel() {
        return getEntity().level();
    }

    /** What the click answers if this is canceled. */
    public InteractionResult getCancellationResult() {
        return cancellationResult;
    }

    public void setCancellationResult(InteractionResult result) {
        cancellationResult = result;
    }

    /** On a block. The block and the item in hand can each be left out of it. */
    public static final class RightClickBlock extends PlayerInteractEvent {
        private final BlockHitResult hit;
        private TriState useBlock = TriState.DEFAULT;
        private TriState useItem = TriState.DEFAULT;

        public RightClickBlock(Player player, InteractionHand hand, BlockHitResult hit) {
            super(player, hand, hit.getBlockPos());
            this.hit = hit;
        }

        public BlockHitResult getHitVec() {
            return hit;
        }

        public TriState getUseBlock() {
            return useBlock;
        }

        public void setUseBlock(TriState useBlock) {
            this.useBlock = useBlock;
        }

        public TriState getUseItem() {
            return useItem;
        }

        public void setUseItem(TriState useItem) {
            this.useItem = useItem;
        }
    }

    /** On nothing in particular. */
    public static final class RightClickItem extends PlayerInteractEvent {
        public RightClickItem(Player player, InteractionHand hand) {
            super(player, hand, player.blockPosition());
        }
    }

    /** On a place on an entity, which comes before the click on the entity as a whole. */
    public static final class EntityInteractSpecific extends PlayerInteractEvent {
        private final Entity target;

        public EntityInteractSpecific(Player player, InteractionHand hand, Entity target) {
            super(player, hand, target.blockPosition());
            this.target = target;
        }

        public Entity getTarget() {
            return target;
        }
    }

    /** On an entity. */
    public static final class EntityInteract extends PlayerInteractEvent {
        private final Entity target;

        public EntityInteract(Player player, InteractionHand hand, Entity target) {
            super(player, hand, target.blockPosition());
            this.target = target;
        }

        public Entity getTarget() {
            return target;
        }
    }
}
