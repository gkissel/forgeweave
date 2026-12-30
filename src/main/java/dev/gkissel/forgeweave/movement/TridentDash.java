package dev.gkissel.forgeweave.movement;

import java.util.Map;

import com.google.common.collect.MapMaker;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.item.TridentItem;

/**
 * The Riptide modifier's dash (issue #1326). In water or rain it is as strong as vanilla's. Dry, it carries
 * half as far, only starts from the ground, costs {@link #HUNGER} hunger and rests for {@link #REST_TICKS}
 * ticks, so it is a leap and not a way to fly.
 *
 * <p>The player's own client moves them, as in vanilla, and the server runs the same code for the cost and
 * for everybody else. Whoever it runs into takes the damage of a throw, as with vanilla's. Whatever
 * Depth Strider does to a swimmer waits until the spin is over.
 */
public final class TridentDash {

    /** Blocks of a fall after a dash that do not hurt. */
    public static final float SAFE_FALL = 14.0F;
    public static final int REST_TICKS = 60;
    public static final int HUNGER = 1;
    /** Vanilla's speeds, in blocks per tick: 1.5 at level 1 and 0.75 more for each level after. */
    private static final float SPEED = 1.5F;
    private static final float SPEED_PER_LEVEL = 0.75F;
    /** The share of that speed that carries half as far through the air. */
    private static final float DRY = 0.53F;
    private static final int SPIN_TICKS = 20;
    /** Vanilla lifts a dash that starts on the ground this far off it. */
    private static final double LIFT = 1.2;

    private static final AttributeModifier NO_DRAG = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "trident_dash"), -1.0,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    /**
     * Who has not landed yet since a dash. By identity: a player on the client and the same one on the
     * server are equal to a map, and here they are two.
     */
    private static final Map<Player, Spin> DASHES = new MapMaker().weakKeys().makeMap();

    /**
     * How far along the spin of a dash is. Only the server knows for sure ({@code isAutoSpinAttack}). The
     * client that moves the player hears of it a few ticks later, and until then takes the spin for granted.
     * It hears of the end late too, so a dash right after another starts with the last one's spin still on.
     */
    static final class Spin {
        private final int began;
        private boolean last;
        private boolean confirmed;
        private boolean over;

        /** @param last whether what {@code isAutoSpinAttack} says is still about the dash before this one */
        Spin(int began, boolean last) {
            this.began = began;
            this.last = last;
        }

        /** @param now the player's own ticks, and {@code spinning} what {@code isAutoSpinAttack} says in this one */
        boolean isOn(int now, boolean spinning) {
            last &= spinning;
            confirmed |= spinning && !last;
            over |= confirmed && !spinning || now - began > SPIN_TICKS;
            return !over;
        }
    }

    public static boolean canDash(Player player, ItemStack trident) {
        if (ToolItem.isBroken(trident)) {
            return false;
        }
        if (player.isPassenger()) {
            return false; // It would push the player and leave the mount.
        }
        return player.isInWaterOrRain() || player.onGround() && !player.isFallFlying()
                && (player.hasInfiniteMaterials() || player.getFoodData().getFoodLevel() >= HUNGER);
    }

    /** On both sides, when the wound-up trident is let go. */
    public static void dash(Player player, ItemStack trident, int level) {
        if (!canDash(player, trident)) {
            return;
        }
        boolean dry = !player.isInWaterOrRain();
        float speed = (SPEED + SPEED_PER_LEVEL * (level - 1)) * (dry ? DRY : 1.0F);
        float damage = ((TridentItem) trident.getItem()).throwDamage(trident);
        if (!player.level().isClientSide) {
            trident.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
            player.awardStat(Stats.ITEM_USED.get(trident.getItem()));
            if (dry && !player.hasInfiniteMaterials()) {
                FoodData food = player.getFoodData();
                food.setFoodLevel(food.getFoodLevel() - HUNGER);
                food.setSaturation(Math.min(food.getSaturationLevel(), food.getFoodLevel()));
            }
        }
        if (dry) {
            player.getCooldowns().addCooldown(trident.getItem(), REST_TICKS);
        }
        Vec3 push = player.getLookAngle().scale(speed);
        player.push(push.x, push.y, push.z);
        boolean last = player.level().isClientSide && player.isAutoSpinAttack();
        player.startAutoSpinAttack(SPIN_TICKS, damage, trident);
        Spin spin = new Spin(player.tickCount, last);
        spin.isOn(player.tickCount, player.isAutoSpinAttack()); // The server knows at once.
        DASHES.put(player, spin);
        if (player.onGround()) {
            player.move(MoverType.SELF, new Vec3(0.0, LIFT, 0.0));
        }
        Holder<SoundEvent> sound = level >= 3 ? SoundEvents.TRIDENT_RIPTIDE_3
                : level == 2 ? SoundEvents.TRIDENT_RIPTIDE_2 : SoundEvents.TRIDENT_RIPTIDE_1;
        player.level().playSound(null, player, sound.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    private static void onTick(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        Spin spin = DASHES.get(player);
        AttributeInstance efficiency = player.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY);
        boolean spinning = spin != null && spin.isOn(player.tickCount, player.isAutoSpinAttack());
        if (efficiency != null && spinning != efficiency.hasModifier(NO_DRAG.id())) {
            if (spinning) {
                efficiency.addTransientModifier(NO_DRAG);
            } else {
                efficiency.removeModifier(NO_DRAG.id());
            }
        }
        boolean down = player.onGround() || player.isInWater() || player.onClimbable() || player.isPassenger()
                || player.isFallFlying();
        if (spin != null && !spinning && down) {
            DASHES.remove(player);
        }
    }

    private static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof Player player && DASHES.containsKey(player)) {
            event.setDistance(Math.max(0.0F, event.getDistance() - SAFE_FALL));
        }
    }

    public static void register(IEventBus bus) {
        bus.addListener(TridentDash::onTick);
        bus.addListener(TridentDash::onFall);
    }

    private TridentDash() {}
}
