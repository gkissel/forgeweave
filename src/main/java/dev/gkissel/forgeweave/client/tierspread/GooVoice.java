package dev.gkissel.forgeweave.client.tierspread;

import java.util.List;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;

import dev.gkissel.forgeweave.block.SmelteryCore;

/** What each tier's goo sounds like. All of them are vanilla's own sounds, slowed down and quiet. */
enum GooVoice {
    /** Mud and stone. */
    STANDARD(List.of(new Note(SoundEvents.MUD_BREAK, 0.9F, 0.5F, 0.5F), new Note(SoundEvents.STONE_PLACE, 0.6F, 0.5F, 0.5F)),
            List.of(new Note(SoundEvents.MUD_STEP, 0.45F, 0.5F, 0.7F), new Note(SoundEvents.PACKED_MUD_PLACE, 0.3F, 0.5F, 0.7F)),
            List.of(new Note(SoundEvents.MUD_PLACE, 0.25F, 0.5F, 0.65F), new Note(SoundEvents.DECORATED_POT_STEP, 0.25F, 0.5F, 0.7F)),
            List.of(new Note(SoundEvents.STONE_HIT, 0.25F, 0.6F, 0.85F), new Note(SoundEvents.GRAVEL_HIT, 0.2F, 0.6F, 0.8F)),
            List.of(new Note(SoundEvents.MUD_BREAK, 0.8F, 0.5F, 0.5F), new Note(SoundEvents.STONE_PLACE, 0.5F, 0.5F, 0.5F)),
            List.of(new Note(SoundEvents.MUD_STEP, 0.4F, 0.6F, 0.85F), new Note(SoundEvents.PACKED_MUD_PLACE, 0.2F, 0.6F, 0.8F)),
            List.of(new Note(SoundEvents.STONE_PLACE, 0.4F, 0.7F, 0.95F), new Note(SoundEvents.MUD_BRICKS_PLACE, 0.45F, 0.7F, 0.95F))),
    /** Thick lava, with a hiss as it cools. */
    NETHER(List.of(new Note(SoundEvents.MAGMA_CUBE_SQUISH, 0.7F, 0.55F, 0.55F), new Note(SoundEvents.BUCKET_EMPTY_LAVA, 0.6F, 0.6F, 0.6F)),
            List.of(new Note(SoundEvents.MAGMA_CUBE_SQUISH_SMALL, 0.35F, 0.5F, 0.75F), new Note(SoundEvents.LAVA_POP, 0.35F, 0.5F, 0.7F)),
            List.of(new Note(SoundEvents.LAVA_POP, 0.45F, 0.55F, 1.0F), new Note(SoundEvents.LAVA_AMBIENT, 0.25F, 0.6F, 0.8F)),
            List.of(new Note(SoundEvents.LAVA_EXTINGUISH, 0.05F, 1.2F, 1.6F), new Note(SoundEvents.LAVA_POP, 0.3F, 0.5F, 0.6F)),
            List.of(new Note(SoundEvents.BUCKET_EMPTY_LAVA, 0.6F, 0.7F, 0.7F)),
            List.of(new Note(SoundEvents.LAVA_AMBIENT, 0.3F, 0.8F, 1.1F), new Note(SoundEvents.LAVA_POP, 0.3F, 0.6F, 0.9F)),
            List.of(new Note(SoundEvents.NETHER_BRICKS_PLACE, 0.45F, 0.7F, 0.95F))),
    /** Crystal ringing far off, and something growing. */
    END(List.of(new Note(SoundEvents.CHORUS_FLOWER_GROW, 0.8F, 0.6F, 0.6F), new Note(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.7F, 0.6F, 0.6F)),
            List.of(new Note(SoundEvents.CHORUS_FLOWER_GROW, 0.3F, 0.9F, 1.4F), new Note(SoundEvents.SLIME_SQUISH_SMALL, 0.14F, 1.2F, 1.5F)),
            List.of(new Note(SoundEvents.AMETHYST_BLOCK_CHIME, 0.4F, 0.5F, 0.9F)),
            List.of(new Note(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.25F, 0.8F, 1.2F), new Note(SoundEvents.AMETHYST_BLOCK_CHIME, 0.3F, 0.9F, 1.3F)),
            List.of(new Note(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8F, 0.6F, 0.6F)),
            List.of(new Note(SoundEvents.AMETHYST_BLOCK_CHIME, 0.35F, 0.6F, 1.1F), new Note(SoundEvents.CHORUS_FLOWER_GROW, 0.12F, 1.0F, 1.5F)),
            List.of(new Note(SoundEvents.AMETHYST_CLUSTER_PLACE, 0.4F, 0.7F, 1.0F), new Note(SoundEvents.CALCITE_PLACE, 0.4F, 0.7F, 0.9F))),
    /** Sculk spreading, over a slow heartbeat. */
    DEEP(List.of(new Note(SoundEvents.SCULK_CATALYST_BLOOM, 0.8F, 0.6F, 0.6F), new Note(SoundEvents.SCULK_BLOCK_BREAK, 0.8F, 0.5F, 0.5F)),
            List.of(new Note(SoundEvents.SCULK_BLOCK_SPREAD, 0.4F, 0.5F, 0.7F), new Note(SoundEvents.SCULK_BLOCK_STEP, 0.4F, 0.5F, 0.65F)),
            List.of(new Note(SoundEvents.SCULK_BLOCK_CHARGE, 0.35F, 0.5F, 0.7F), new Note(SoundEvents.SCULK_CLICKING, 0.15F, 0.5F, 0.6F)),
            List.of(new Note(SoundEvents.SCULK_BLOCK_HIT, 0.3F, 0.5F, 0.65F)),
            List.of(new Note(SoundEvents.SCULK_CATALYST_BLOOM, 0.7F, 0.6F, 0.6F)),
            List.of(new Note(SoundEvents.SCULK_BLOCK_SPREAD, 0.35F, 0.6F, 0.9F), new Note(SoundEvents.SCULK_VEIN_STEP, 0.4F, 0.5F, 0.7F)),
            List.of(new Note(SoundEvents.DEEPSLATE_BRICKS_PLACE, 0.45F, 0.6F, 0.8F)));

    /** A sound, how loud, and between which two pitches. */
    record Note(SoundEvent sound, float volume, float low, float high) {
        float pitch(RandomSource random) {
            return low + (high - low) * random.nextFloat();
        }
    }

    /** All together, as the goo wells out of the core. */
    final List<Note> welling;
    /** One of these now and then, by what the goo is doing: coming over a block, lying on it, or running off. */
    final List<Note> creeping;
    final List<Note> bubbling;
    final List<Note> drying;

    /** For the mortar: all together as it leaves the core, now and then while it runs, and when bricks change. */
    final List<Note> starting;
    final List<Note> running;
    final List<Note> setting;

    GooVoice(List<Note> welling, List<Note> creeping, List<Note> bubbling, List<Note> drying, List<Note> starting, List<Note> running,
            List<Note> setting) {
        this.welling = welling;
        this.creeping = creeping;
        this.bubbling = bubbling;
        this.drying = drying;
        this.starting = starting;
        this.running = running;
        this.setting = setting;
    }

    static GooVoice of(SmelteryCore tier) {
        return switch (tier) {
            case STANDARD -> STANDARD;
            case NETHER -> NETHER;
            case END -> END;
            case DEEP -> DEEP;
        };
    }
}
