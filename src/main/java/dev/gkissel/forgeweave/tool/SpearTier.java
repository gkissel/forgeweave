package dev.gkissel.forgeweave.tool;

import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * What a spear's head is worth besides its damage (issue #1261): the numbers vanilla gives each of its
 * own spears, read off the same scale vanilla reads them off.
 *
 * <p>Vanilla's table is one row per tool material, and the rows line up with that material's attack
 * damage bonus: wood 0, stone and copper 1, iron 2, diamond 3, netherite 4. A Forgeweave spear's attack
 * stat lands on the same scale ({@link ToolConstants#SPEAR} takes 2 off the head's), so a head reads its
 * row straight from that stat, and a head between two rows gets the values between them. This is what
 * lets 200-odd materials and any datapack's have a charge without a table of their own.
 *
 * <p>Stone's and copper's rows differ a little in vanilla and share one here, halfway. Past netherite
 * the stab gets slower up to {@link #SLOWEST_COOLDOWN} and the charge keeps gaining
 * {@link #EXTRA_SPEED_DAMAGE} per point of attack. Everything else stops at netherite's value.
 *
 * <p>The 26.x ports can feed these numbers to vanilla's own spear components instead of
 * {@code combat.SpearAttack}.
 *
 * @param cooldown seconds between stabs
 * @param speedDamage charge damage per block per second of closing speed
 * @param delay ticks the spear has to be held before it can hit anything
 * @param dismountTicks ticks after {@code delay} during which a charge can unseat a rider
 * @param dismountSpeed blocks per second the holder has to do for that
 * @param knockbackTicks ticks after {@code delay} during which a charge knocks back
 * @param damageTicks ticks after {@code delay} during which a charge deals damage, the last to end
 */
public record SpearTier(float cooldown, float speedDamage, float delay, float dismountTicks, float dismountSpeed,
        float knockbackTicks, float damageTicks) {

    /** Blocks per second the holder has to do for a charge to knock back. Vanilla's, the same for every tier. */
    public static final double KNOCKBACK_SPEED = 5.1;
    /** Blocks per second holder and target have to close at for a charge to deal damage. Also vanilla's. */
    public static final double DAMAGE_SPEED = 4.6;

    /**
     * Netherite stops at 1.15 s. Letting a stronger head slow down a little more keeps a manyullyn spear
     * as far ahead of a netherite one as a manyullyn broadsword is of a netherite sword, about 30%.
     */
    private static final float SLOWEST_COOLDOWN = 1.35F;
    private static final float EXTRA_COOLDOWN = 0.1F;
    private static final float EXTRA_SPEED_DAMAGE = 0.125F;

    private static final SpearTier[] ROWS = {
            new SpearTier(0.65F, 0.7F, 15, 100, 14.0F, 200, 300),
            new SpearTier(0.8F, 0.82F, 13.5F, 85, 12.5F, 172.5F, 262.5F),
            new SpearTier(0.95F, 0.95F, 12, 50, 11.0F, 135, 225),
            new SpearTier(1.05F, 1.075F, 10, 60, 10.0F, 130, 200),
            new SpearTier(1.15F, 1.2F, 8, 50, 9.0F, 110, 175),
    };

    /** The row for a stack's own stat block, before modifiers, so sharpening a spear does not slow it down. */
    public static SpearTier of(ItemStack stack) {
        ToolStats.Stats stats = stack.get(ForgeweaveDataComponents.TOOL_STATS.get());
        return of(stats == null ? 0.0F : stats.attackDamage());
    }

    /** @param attack the spear's attack stat, vanilla's attack damage bonus */
    public static SpearTier of(float attack) {
        int top = ROWS.length - 1;
        float place = Mth.clamp(attack, 0.0F, top);
        int row = Math.min((int) place, top - 1);
        SpearTier tier = ROWS[row].towards(ROWS[row + 1], place - row);
        float extra = attack - top;
        return extra <= 0.0F ? tier : new SpearTier(
                Math.min(SLOWEST_COOLDOWN, tier.cooldown + extra * EXTRA_COOLDOWN),
                tier.speedDamage + extra * EXTRA_SPEED_DAMAGE,
                tier.delay, tier.dismountTicks, tier.dismountSpeed, tier.knockbackTicks, tier.damageTicks);
    }

    private SpearTier towards(SpearTier next, float part) {
        return new SpearTier(
                Mth.lerp(part, cooldown, next.cooldown),
                Mth.lerp(part, speedDamage, next.speedDamage),
                Mth.lerp(part, delay, next.delay),
                Mth.lerp(part, dismountTicks, next.dismountTicks),
                Mth.lerp(part, dismountSpeed, next.dismountSpeed),
                Mth.lerp(part, knockbackTicks, next.knockbackTicks),
                Mth.lerp(part, damageTicks, next.damageTicks));
    }
}
