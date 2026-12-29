package dev.gkissel.forgeweave.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * What a formed End Core breathes: a mote that drifts out of the mouth and shrinks away, in a green
 * between ender pearl and the pale heart of an eye of ender. It glows, so the core still reads as lit at
 * night. Vanilla's dragon breath picks its own purple and cannot be tinted.
 */
@OnlyIn(Dist.CLIENT)
public class EnderBreathParticle extends TextureSheetParticle {
    private static final float[] DEEP = {0.12F, 0.62F, 0.42F};
    private static final float[] PALE = {0.72F, 1.0F, 0.58F};
    private static final double DRIFT = 0.03;

    private final SpriteSet sprites;

    protected EnderBreathParticle(ClientLevel level, double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.friction = 0.95F;
        this.hasPhysics = false;
        this.xd = xSpeed + (this.random.nextDouble() - 0.5) * DRIFT;
        this.yd = ySpeed + this.random.nextDouble() * DRIFT / 2.0;
        this.zd = zSpeed + (this.random.nextDouble() - 0.5) * DRIFT;
        this.lifetime = 30 + this.random.nextInt(40);
        this.quadSize = 0.07F + this.random.nextFloat() * 0.05F;
        float shade = this.random.nextFloat();
        setColor(Mth.lerp(shade, DEEP[0], PALE[0]), Mth.lerp(shade, DEEP[1], PALE[1]), Mth.lerp(shade, DEEP[2], PALE[2]));
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) {
            setSpriteFromAge(this.sprites);
        }
    }

    @Override
    public int getLightColor(float partialTick) {
        return LightTexture.FULL_BRIGHT;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    @OnlyIn(Dist.CLIENT)
    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                double xSpeed, double ySpeed, double zSpeed) {
            return new EnderBreathParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, this.sprites);
        }
    }
}
