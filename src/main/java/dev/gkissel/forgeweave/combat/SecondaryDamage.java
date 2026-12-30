package dev.gkissel.forgeweave.combat;

import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.api.modifier.Modifier;

/**
 * A secondary hit riding on a blow (a trait's true damage, a bleed tick, a thorns reflect), dealt
 * past the target's invulnerability window without disturbing it -- upstream 1.12
 * {@code Modifier#attackEntitySecondary(ignoreInvulv = true)} (issue #701).
 *
 * <p>Two things vanilla's {@code LivingEntity#hurt} sets on every landed hit are put back:
 * {@code invulnerableTime}, so the secondary neither opens nor extends a window, and
 * {@code lastHurt}, the amount the current window already absorbed, which every follow-up blow
 * inside the window is compared against ({@code amount <= lastHurt} is swallowed; otherwise only
 * the difference lands). Left at the secondary's own small number, a spam-clicked swing at 20%
 * strength came out above it, landed the difference, fired the tool's on-hit seams again, which
 * dealt the secondary again -- damage on every click, no invulnerability frames at all. Upstream's
 * {@code living.lastDamage += oldLastDamage} is the fix, mirrored here.
 */
public final class SecondaryDamage {

    private SecondaryDamage() {}

    /** @return whether the hit landed ({@code LivingEntity#hurt}'s own answer) */
    public static boolean deal(LivingEntity target, DamageSource source, float amount) {
        int invulnerableTime = target.invulnerableTime;
        float lastHurt = target.lastHurt;
        target.invulnerableTime = 0;
        boolean hit = target.level() instanceof ServerLevel level && target.hurtServer(level, source, amount);
        target.invulnerableTime = invulnerableTime;
        if (hit) {
            target.lastHurt += lastHurt;
        }
        return hit;
    }

    /**
     * {@code source} as {@code author}'s doing. Nothing carried it, so it pushes nobody away from the author and
     * runs none of the traits of what the author holds. It is a side effect, so it turns no calm mob against
     * the author ({@code PiglinMixin} sees to the one that would). The death message stays the one {@code source} has.
     */
    public static DamageSource creditedTo(@Nullable LivingEntity author, DamageSource source) {
        return new Credited(source, author);
    }

    /** Whether {@code source} is a side effect from {@link #creditedTo}, for a mob that looks at the author by itself. */
    public static boolean isSideEffect(DamageSource source) {
        return source instanceof Credited;
    }

    private static final class Credited extends DamageSource {
        private final DamageSource source;

        Credited(DamageSource source, @Nullable LivingEntity author) {
            super(source.typeHolder(), null, author);
            this.source = source;
        }

        @Override
        public Component getLocalizedDeathMessage(LivingEntity dead) {
            return source.getLocalizedDeathMessage(dead);
        }

        @Override
        public boolean is(TagKey<DamageType> tag) {
            return tag == DamageTypeTags.NO_ANGER || super.is(tag);
        }
    }
}
