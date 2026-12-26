package dev.gkissel.forgeweave.modifier;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ArmorPieceItem;

/**
 * What the Night Vision helmet modifier (issue #1495) puts on its wearer: vanilla's own effect, on the
 * wearer's client only. The effect does nothing but brighten that client's picture, so the server has no
 * part in it, and a potion the player drank stays there untouched: vanilla would merge the two into one
 * and lose the potion's time.
 *
 * <p>{@link #tick} works the state out again every tick from the worn helmet, so there is nothing to
 * save or to bring back after a death, a change of dimension or a relog.
 *
 * <p>Vanilla flashes the picture while 10 seconds or less are left, which {@link #endsWithin} alone
 * decides, so this answers no. A potion running out under the helmet is shown through an instance of
 * this class too, with the potion's own time, and goes back to a plain one with the helmet off.
 */
public final class WornNightVision extends MobEffectInstance {

    private final boolean potion;

    private WornNightVision() {
        super(MobEffects.NIGHT_VISION, INFINITE_DURATION, 0, false, false, false);
        this.potion = false;
    }

    private WornNightVision(MobEffectInstance potion) {
        super(potion);
        this.potion = true;
    }

    /** Whether this is the helmet's alone, with no potion behind it to show the player. */
    public boolean fromHelmetOnly() {
        return !potion;
    }

    @Override
    public boolean endsWithin(int ticks) {
        return false;
    }

    /** Gives {@code player} the effect while the helmet asks for it, and takes back only what this gave. */
    public static void tick(Player player) {
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        boolean worn = helmet.getItem() instanceof ArmorPieceItem
                && WornModifiers.complete(helmet, WornModifiers.NIGHT_VISION_ID);
        MobEffectInstance current = player.getEffect(MobEffects.NIGHT_VISION);
        if (worn && !(current instanceof WornNightVision)) {
            replace(player, current == null ? new WornNightVision() : new WornNightVision(current));
        } else if (!worn && current instanceof WornNightVision ours) {
            if (ours.potion) {
                replace(player, new MobEffectInstance(ours));
            } else {
                player.removeEffectNoUpdate(MobEffects.NIGHT_VISION);
            }
        }
    }

    /** Vanilla's own way to set an effect a server sent, which overwrites instead of merging. */
    private static void replace(LivingEntity player, MobEffectInstance effect) {
        player.forceAddEffect(effect, null);
    }
}
