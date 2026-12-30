package dev.gkissel.forgeweave.tool;

import java.util.function.Supplier;

import com.mojang.serialization.Codec;

import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.combat.DamageDebt;
import dev.gkissel.forgeweave.item.CrossbowItem;
import dev.gkissel.forgeweave.trait.WielderState;

/** Data attachments Forgeweave hangs off entities. Registered in {@code Forgeweave}. */
public final class ForgeweaveAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Forgeweave.MODID);

    /**
     * The melee damage ledger every damaged {@code LivingEntity} carries (docs/SCOPE.md M7, D-M7-4;
     * issue #919) -- see {@link DamageXpLedger}. Serialized with the entity, so the mob may be saved,
     * unloaded and reloaded between the hit and the death without losing what it owes; empty ledgers
     * are skipped, which is every entity in the world that has never been hit with a Forgeweave tool.
     */
    public static final Supplier<AttachmentType<DamageXpLedger>> DAMAGE_XP =
            ATTACHMENT_TYPES.register("damage_xp", () -> AttachmentType.builder(DamageXpLedger::new)
                    .serialize(DamageXpLedger.MAP_CODEC, ledger -> !ledger.isEmpty())
                    .build());

    /**
     * How hard a launcher was drawn for the arrow that carries this, 0 to 1 (issue #1600), read through
     * {@code Shot#drawPower}. Only a shot below full draw has it, so an arrow without it, such as one
     * saved before this existed, counts as fully drawn.
     */
    public static final Supplier<AttachmentType<Float>> DRAW_POWER =
            ATTACHMENT_TYPES.register("draw_power", () -> AttachmentType.builder(() -> 1.0F)
                    .serialize(Codec.floatRange(0.0F, 1.0F).fieldOf("power"))
                    .build());

    /** A player's crossbow crank on the server. Not saved, and gone with the player on death and logout. */
    public static final Supplier<AttachmentType<CrossbowItem.Crank>> CROSSBOW_CRANK =
            ATTACHMENT_TYPES.register("crossbow_crank", () -> AttachmentType.builder(CrossbowItem.Crank::new).build());

    /** What the wielder's tool traits have saved up (issue #1735). Not saved. */
    public static final Supplier<AttachmentType<WielderState>> WIELDER_STATE =
            ATTACHMENT_TYPES.register("wielder_state", () -> AttachmentType.builder(WielderState::new).build());

    /** The delayed part of the blows an entity took (issue #1735). Saved, so a relog does not clear it. */
    public static final Supplier<AttachmentType<DamageDebt>> DAMAGE_DEBT =
            ATTACHMENT_TYPES.register("damage_debt", () -> AttachmentType.builder(() -> new DamageDebt())
                    .serialize(DamageDebt.MAP_CODEC, debt -> !debt.isEmpty())
                    .build());

    /** The game time {@code LowHealthBurst} is ready again at (issue #1735). Saved, so a relog does not ready it. */
    public static final Supplier<AttachmentType<Long>> BURST_READY_AT =
            ATTACHMENT_TYPES.register("burst_ready_at", () -> AttachmentType.builder(() -> 0L)
                    .serialize(Codec.LONG.fieldOf("time"))
                    .build());

    private ForgeweaveAttachments() {}
}
