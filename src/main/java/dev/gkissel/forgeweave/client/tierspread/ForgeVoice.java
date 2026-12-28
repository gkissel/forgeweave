package dev.gkissel.forgeweave.client.tierspread;

import java.util.List;

import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;

import dev.gkissel.forgeweave.block.SmelteryCore;

/**
 * What it sounds like when a tier's bricks are recast: a foundry, nothing wet. All of them are vanilla's own
 * sounds, slowed down and quiet.
 */
enum ForgeVoice {
    /** A plain furnace, an anvil and stone. */
    STANDARD(List.of(new Note(SoundEvents.FIRE_AMBIENT, 0.8F, 0.5F, 0.5F), new Note(SoundEvents.IRON_DOOR_OPEN, 0.25F, 0.5F, 0.5F)),
            List.of(new Note(SoundEvents.FURNACE_FIRE_CRACKLE, 0.7F, 0.6F, 0.85F), new Note(SoundEvents.CAMPFIRE_CRACKLE, 0.5F, 0.6F, 0.8F)),
            List.of(Note.placing("anvil", 0.07F, 0.9F, 1.2F), new Note(SoundEvents.SMITHING_TABLE_USE, 0.12F, 0.7F, 0.9F)),
            List.of(new Note(SoundEvents.FIRE_EXTINGUISH, 0.09F, 0.9F, 1.3F)), List.of(Note.placing("stone", 0.4F, 0.6F, 0.85F)),
            List.of(new Note(SoundEvents.ANVIL_USE, 0.35F, 0.9F, 0.9F))),
    /** Lava's low roar and a heavy hammer. */
    NETHER(List.of(new Note(SoundEvents.FIRECHARGE_USE, 0.5F, 0.5F, 0.5F), new Note(SoundEvents.LAVA_AMBIENT, 0.7F, 0.5F, 0.5F)),
            List.of(new Note(SoundEvents.LAVA_AMBIENT, 0.35F, 0.5F, 0.6F), new Note(SoundEvents.BLASTFURNACE_FIRE_CRACKLE, 0.8F, 0.55F, 0.75F)),
            List.of(new Note(SoundEvents.ANVIL_LAND, 0.06F, 0.6F, 0.8F), Note.placing("netherite_block", 0.3F, 0.6F, 0.8F)),
            List.of(new Note(SoundEvents.LAVA_EXTINGUISH, 0.07F, 0.8F, 1.1F)), List.of(Note.placing("nether_bricks", 0.45F, 0.6F, 0.85F)),
            List.of(new Note(SoundEvents.ANVIL_LAND, 0.3F, 0.55F, 0.55F), new Note(SoundEvents.FIRECHARGE_USE, 0.25F, 0.5F, 0.5F))),
    /** Thin, high metal that rings on, and cold fire. */
    END(List.of(new Note(SoundEvents.DRAGON_FIREBALL_EXPLODE, 0.2F, 1.4F, 1.4F), new Note(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.7F, 0.6F, 0.6F)),
            List.of(new Note(SoundEvents.BLAZE_BURN, 0.35F, 1.3F, 1.7F), new Note(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.3F, 0.7F, 1.0F)),
            List.of(Note.placing("chain", 0.25F, 1.3F, 1.7F), new Note(SoundEvents.AMETHYST_BLOCK_CHIME, 0.35F, 0.7F, 1.2F)),
            List.of(new Note(SoundEvents.CANDLE_EXTINGUISH, 0.6F, 0.6F, 0.9F)), List.of(Note.placing("calcite", 0.45F, 0.6F, 0.85F)),
            List.of(new Note(SoundEvents.END_PORTAL_FRAME_FILL, 0.7F, 0.8F, 0.8F))),
    /** Soul fire in a deep hall, and a bell far below. */
    DEEP(List.of(new Note(SoundEvents.SOUL_ESCAPE.value(), 0.9F, 0.5F, 0.5F), new Note(SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.3F, 0.5F, 0.5F)),
            List.of(new Note(SoundEvents.SOUL_ESCAPE.value(), 0.45F, 0.5F, 0.75F), new Note(SoundEvents.BEACON_AMBIENT, 0.3F, 0.5F, 0.6F)),
            List.of(new Note(SoundEvents.BELL_BLOCK, 0.07F, 0.5F, 0.65F), Note.placing("heavy_core", 0.4F, 0.5F, 0.7F)),
            List.of(new Note(SoundEvents.GENERIC_EXTINGUISH_FIRE, 0.07F, 0.5F, 0.7F)), List.of(Note.placing("deepslate_bricks", 0.45F, 0.5F, 0.75F)),
            List.of(new Note(SoundEvents.BELL_BLOCK, 0.6F, 0.5F, 0.5F), new Note(SoundEvents.BELL_RESONATE, 0.4F, 0.5F, 0.5F)));

    /** A sound, how loud, and between which two pitches. */
    record Note(SoundEvent sound, float volume, float low, float high) {
        /** The sound of placing a vanilla block, by its name. */
        private static Note placing(String block, float volume, float low, float high) {
            return new Note(SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block." + block + ".place")), volume, low, high);
        }

        float pitch(RandomSource random) {
            return low + (high - low) * random.nextFloat();
        }
    }

    /** All together, as the metal leaves the core, and when the last brick has set. */
    final List<Note> pouring;
    final List<Note> done;
    /** One of these now and then: metal running, a brick at its hottest, cooling, and set. */
    final List<Note> running;
    final List<Note> ringing;
    final List<Note> hissing;
    final List<Note> setting;

    ForgeVoice(List<Note> pouring, List<Note> running, List<Note> ringing, List<Note> hissing, List<Note> setting, List<Note> done) {
        this.pouring = pouring;
        this.running = running;
        this.ringing = ringing;
        this.hissing = hissing;
        this.setting = setting;
        this.done = done;
    }

    static ForgeVoice of(SmelteryCore tier) {
        return switch (tier) {
            case STANDARD -> STANDARD;
            case NETHER -> NETHER;
            case END -> END;
            case DEEP -> DEEP;
        };
    }
}
