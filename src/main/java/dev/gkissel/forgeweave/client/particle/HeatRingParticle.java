package dev.gkissel.forgeweave.client.particle;

import org.joml.Quaternionf;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticleGroupRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import dev.gkissel.forgeweave.particle.ForgeweaveParticles;

/** {@link ForgeweaveParticles#HEAT_RING}: eight frames of a ring opening flat over the ground, lit from both sides. */
public class HeatRingParticle extends SingleQuadParticle {

    private static final int FRAMES = 8;
    private static final int LIFETIME = 9;

    /** A group of its own, because vanilla's hides a particle whose centre is out of view, such as under the player. */
    public static final ParticleRenderType GROUP = new ParticleRenderType("FORGEWEAVE_HEAT_RINGS", "FWH");

    private final SpriteSet sprites;

    HeatRingParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, float radius) {
        super(level, x, y, z, sprites.get(0, FRAMES - 1));
        this.sprites = sprites;
        this.quadSize = radius;
        this.lifetime = LIFETIME;
        this.hasPhysics = false;
        this.setBoundingBox(this.getBoundingBox().inflate(radius, 0.0, radius));
    }

    @Override
    public void tick() {
        if (++this.age >= this.lifetime) {
            this.remove();
        }
    }

    @Override
    protected int getLightCoords(float partialTick) {
        return LightCoordsUtil.FULL_BRIGHT;
    }

    @Override
    protected SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.TRANSLUCENT;
    }

    @Override
    public ParticleRenderType getGroup() {
        return GROUP;
    }

    @Override
    protected void extractRotatedQuad(QuadParticleRenderState state, Quaternionf rotation, float x, float y, float z,
            float partialTicks) {
        this.setSprite(this.sprites.get(
                Math.min(FRAMES - 1, (int) ((this.age + partialTicks) / this.lifetime * FRAMES)), FRAMES - 1));
        for (int side = -1; side <= 1; side += 2) {
            Quaternionf flat = new Quaternionf().rotationX(side * Mth.HALF_PI);
            state.add(this.getLayer(), x, y, z, flat.x, flat.y, flat.z, flat.w, this.getQuadSize(partialTicks),
                    this.getU0(), this.getU1(), this.getV0(), this.getV1(),
                    ARGB.colorFromFloat(this.alpha, this.rCol, this.gCol, this.bCol), this.getLightCoords(partialTicks));
        }
    }

    /** Registered for {@link #GROUP} by {@link ForgeweaveParticleProviders}. */
    public static class Group extends ParticleGroup<HeatRingParticle> {
        private final QuadParticleRenderState state = new QuadParticleRenderState();

        public Group(ParticleEngine engine) {
            super(engine);
        }

        @Override
        public ParticleGroupRenderState extractRenderState(Frustum frustum, Camera camera, float partialTickTime) {
            for (HeatRingParticle particle : this.particles) {
                if (frustum.isVisible(particle.getBoundingBox())) {
                    particle.extract(this.state, camera, partialTickTime);
                }
            }
            return this.state;
        }
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                double radius, double unusedY, double unusedZ, RandomSource random) {
            return new HeatRingParticle(level, x, y, z, this.sprites, (float) radius);
        }
    }
}
