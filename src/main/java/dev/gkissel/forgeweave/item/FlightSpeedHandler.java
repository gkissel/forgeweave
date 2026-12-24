package dev.gkissel.forgeweave.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;
import dev.gkissel.forgeweave.trait.MovementBonus;

/**
 * Makes a worn {@link MovementBonus.Kind#FLYING_SPEED} bonus work for a player (gravitite's levity).
 * {@code minecraft:flying_speed} is a mob attribute: player flight reads {@code Abilities#getFlyingSpeed}
 * instead, so the bonus of every unbroken worn piece is added up and multiplied into that number.
 *
 * <p>Vanilla saves the flying speed with the player, so what was applied is saved beside it, in the same
 * file. Without that, a player who logs out in the armor would get the bonus a second time on return.
 * The speed is only touched when the bonus changes, and a speed another mod has set since then becomes
 * the new base rather than being overwritten.
 */
public final class FlightSpeedHandler {

    private static final String DATA = Forgeweave.MODID + ":flight_speed";
    private static final String BONUS = "bonus";
    private static final String BASE = "base";
    private static final String SET = "set";

    /** The summed flying speed bonus of the player's worn, unbroken pieces, as a fraction. */
    public static float bonus(Player player) {
        float bonus = 0.0F;
        for (EquipmentSlot slot : EquipmentSlotGroup.ARMOR) {
            ItemStack piece = player.getItemBySlot(slot);
            if (!(piece.getItem() instanceof ArmorPieceItem) || ToolItem.isBroken(piece)) {
                continue;
            }
            for (Trait trait : ForgeweaveTraits.of(piece)) {
                if (trait instanceof MovementBonus movement && movement.kind() == MovementBonus.Kind.FLYING_SPEED) {
                    bonus += movement.magnitude();
                }
            }
        }
        return bonus;
    }

    public static void onPlayerTickPost(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) {
            return; // the abilities packet carries the speed over
        }
        CompoundTag applied = player.getPersistentData().getCompoundOrEmpty(DATA);
        float bonus = bonus(player);
        if (bonus == applied.getFloatOr(BONUS, 0.0F)) {
            return;
        }
        Abilities abilities = player.getAbilities();
        float current = abilities.getFlyingSpeed();
        float base = applied.getFloatOr(SET, Float.NaN) == current ? applied.getFloatOr(BASE, current) : current;
        float speed = base * (1.0F + bonus);
        abilities.setFlyingSpeed(speed);
        if (bonus == 0.0F) {
            player.getPersistentData().remove(DATA);
        } else {
            CompoundTag data = new CompoundTag();
            data.putFloat(BONUS, bonus);
            data.putFloat(BASE, base);
            data.putFloat(SET, speed);
            player.getPersistentData().put(DATA, data);
        }
        player.onUpdateAbilities();
    }

    private FlightSpeedHandler() {}
}
