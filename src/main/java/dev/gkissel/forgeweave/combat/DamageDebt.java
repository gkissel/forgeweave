package dev.gkissel.forgeweave.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.tool.ForgeweaveAttachments;
import dev.gkissel.forgeweave.trait.DelayDamage;

/**
 * The part of past blows that {@link DelayDamage} held back and that still has to arrive.
 *
 * <p>It is on the wearer and not on the armor, and it is saved with them: taking the piece off, changing
 * dimension or leaving the game does not make it go away. Dying does, and so does a totem: all of the debt
 * goes with it, or it would only buy the seconds until the next payment. A payment is damage of its own type,
 * which has been through armor once already and skips it, and {@code CombatSeams} keeps every trait out
 * of it. Absorption takes it first, as with any damage.
 *
 * <p>A payment the wearer cannot be hurt by yet, such as right after joining, waits.
 */
public final class DamageDebt {

    public static final ResourceKey<DamageType> DELAYED = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "delayed"));

    /** One payment a second. */
    public static final int PAYMENT_TICKS = 20;
    /** How many payments in a row may fail before the debt is dropped, for a wearer nothing can hurt. */
    private static final int MAX_FAILED = 60;

    /** What one blow still owes: {@code amount} over {@code payments} more payments. */
    private record Part(float amount, int payments) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.FLOAT.fieldOf("amount").forGetter(Part::amount),
                Codec.INT.fieldOf("payments").forGetter(Part::payments)).apply(instance, Part::new));
    }

    public static final Codec<DamageDebt> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Part.CODEC.listOf().fieldOf("parts").forGetter(debt -> List.copyOf(debt.parts)),
            UUIDUtil.CODEC.optionalFieldOf("attacker").forGetter(debt -> Optional.ofNullable(debt.attacker)))
            .apply(instance, DamageDebt::new));

    private final List<Part> parts;
    @Nullable
    private UUID attacker;
    private int untilPayment = PAYMENT_TICKS;
    private int failed;

    public DamageDebt() {
        this(List.of(), Optional.empty());
    }

    private DamageDebt(List<Part> parts, Optional<UUID> attacker) {
        this.parts = new ArrayList<>(parts);
        this.attacker = attacker.orElse(null);
    }

    public boolean isEmpty() {
        return parts.isEmpty();
    }

    /** Everything that still has to arrive. */
    public float total() {
        float total = 0.0F;
        for (Part part : parts) {
            total += part.amount();
        }
        return total;
    }

    /** Holds {@code amount} of a blow back for {@code ticks}. The last attacker gets the credit for a death. */
    public static void owe(LivingEntity wearer, float amount, int ticks, @Nullable Entity attacker) {
        DamageDebt debt = wearer.getData(ForgeweaveAttachments.DAMAGE_DEBT.get());
        if (debt.isEmpty()) {
            debt.untilPayment = PAYMENT_TICKS;
            debt.failed = 0;
        }
        debt.parts.add(new Part(amount, Math.max(1, Mth.ceil((float) ticks / PAYMENT_TICKS))));
        debt.attacker = attacker == null ? debt.attacker : attacker.getUUID();
    }

    /** Registered on the game event bus in {@code Forgeweave}. */
    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof LivingEntity wearer && wearer.level() instanceof ServerLevel level) {
            wearer.getExistingData(ForgeweaveAttachments.DAMAGE_DEBT.get()).ifPresent(debt -> debt.tick(wearer, level));
        }
    }

    /** Registered at the lowest priority in {@code Forgeweave}, for a totem that nobody stopped. */
    public static void onUseTotem(LivingUseTotemEvent event) {
        event.getEntity().getExistingData(ForgeweaveAttachments.DAMAGE_DEBT.get()).ifPresent(debt -> debt.parts.clear());
    }

    private void tick(LivingEntity wearer, ServerLevel level) {
        if (parts.isEmpty() || --untilPayment > 0) {
            return;
        }
        untilPayment = PAYMENT_TICKS;
        float due = 0.0F;
        for (Part part : parts) {
            due += part.amount() / part.payments();
        }
        if (wearer.isDeadOrDying() || wearer instanceof Player player && player.getAbilities().invulnerable) {
            parts.clear();
        } else if (pay(wearer, level, due)) {
            failed = 0;
            settlePayment();
        } else if (++failed >= MAX_FAILED) {
            parts.clear();
        }
    }

    private boolean pay(LivingEntity wearer, ServerLevel level, float due) {
        var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DELAYED);
        Entity credited = attacker == null ? null : level.getEntity(attacker);
        // Without the credit if that is what stops it: PvP switched off in the meantime.
        return credited != null && SecondaryDamage.deal(wearer, new DamageSource(type, null, credited), due)
                || SecondaryDamage.deal(wearer, new DamageSource(type), due);
    }

    private void settlePayment() {
        List<Part> left = new ArrayList<>();
        for (Part part : parts) {
            if (part.payments() > 1) {
                left.add(new Part(part.amount() - part.amount() / part.payments(), part.payments() - 1));
            }
        }
        parts.clear();
        parts.addAll(left);
    }
}
