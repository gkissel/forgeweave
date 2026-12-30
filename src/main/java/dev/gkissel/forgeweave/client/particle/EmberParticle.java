package dev.gkissel.forgeweave.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** One glowing pixel that rises from a smeltery's fire, wavers, cools through three colors and shrinks away. */
@OnlyIn(Dist.CLIENT)
public class EmberParticle extends TextureSheetParticle {
    /** Half a pixel of a block's texture. */
    private static final float SIZE = 1 / 32F;

    private final int[] colors;
    private final float phase = random.nextFloat() * Mth.TWO_PI;
    private final float size = SIZE * (0.7F + random.nextFloat() * 0.5F);

    protected EmberParticle(ClientLevel level, double x, double y, double z, double dx, double dz, int[] colors) {
        super(level, x, y, z);
        this.colors = colors;
        xd = dx;
        yd = 0.012 + random.nextDouble() * 0.012;
        zd = dz;
        lifetime = 24 + random.nextInt(22);
        hasPhysics = false;
        cool();
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        yd += 0.0007;
        double sway = Mth.sin(age * 0.22F + phase) * 0.0035;
        move(xd + sway, yd, zd + sway);
        xd *= 0.94;
        zd *= 0.94;
        cool();
    }

    private void cool() {
        float at = 2F * age / lifetime;
        int color = at < 1 ? FastColor.ARGB32.lerp(at, colors[0], colors[1]) : FastColor.ARGB32.lerp(Math.min(at - 1, 1), colors[1], colors[2]);
        setColor(FastColor.ARGB32.red(color) / 255F, FastColor.ARGB32.green(color) / 255F, FastColor.ARGB32.blue(color) / 255F);
    }

    /** Grows in and shrinks out, so that no ember appears or goes at once. */
    @Override
    public float getQuadSize(float partial) {
        float now = age + partial;
        return size * Mth.clamp(Math.min(now / 4, (lifetime - now) / 10), 0, 1);
    }

    @Override
    protected int getLightColor(float partial) {
        return 0xF000F0;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    @OnlyIn(Dist.CLIENT)
    public record Provider(SpriteSet sprites, int... colors) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            EmberParticle ember = new EmberParticle(level, x, y, z, dx, dz, colors);
            ember.pickSprite(sprites);
            return ember;
        }
    }
}
