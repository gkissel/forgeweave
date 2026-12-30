package dev.gkissel.forgeweave.client.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import dev.gkissel.forgeweave.particle.ForgeweaveParticles;

/** {@link ForgeweaveParticles#HEAT_RING}: eight frames of a ring opening flat over the ground, lit from both sides. */
@OnlyIn(Dist.CLIENT)
public class HeatRingParticle extends TextureSheetParticle {

    private static final int FRAMES = 8;
    private static final int LIFETIME = 9;

    private final SpriteSet sprites;

    HeatRingParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, float radius) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.quadSize = radius;
        this.lifetime = LIFETIME;
        this.hasPhysics = false;
        this.setBoundingBox(this.getBoundingBox().inflate(radius, 0.0, radius)); // or it is culled by its centre
        this.setSprite(sprites.get(0, FRAMES - 1));
    }

    @Override
    public void tick() {
        if (++this.age >= this.lifetime) {
            this.remove();
        }
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        int frame = Math.min(FRAMES - 1, (int) ((this.age + partialTicks) / this.lifetime * FRAMES));
        this.setSprite(this.sprites.get(frame, FRAMES - 1));
        Vec3 eye = camera.getPosition();
        float cx = (float) (this.x - eye.x);
        float cy = (float) (this.y - eye.y);
        float cz = (float) (this.z - eye.z);
        for (int side = -1; side <= 1; side += 2) {
            corner(buffer, cx, cy, cz, -1, -side, getU0(), side > 0 ? getV0() : getV1());
            corner(buffer, cx, cy, cz, -1, side, getU0(), side > 0 ? getV1() : getV0());
            corner(buffer, cx, cy, cz, 1, side, getU1(), side > 0 ? getV1() : getV0());
            corner(buffer, cx, cy, cz, 1, -side, getU1(), side > 0 ? getV0() : getV1());
        }
    }

    private void corner(VertexConsumer buffer, float cx, float cy, float cz, int dx, int dz, float u, float v) {
        buffer.addVertex(cx + dx * this.quadSize, cy, cz + dz * this.quadSize).setUv(u, v)
                .setColor(this.rCol, this.gCol, this.bCol, this.alpha).setLight(LightTexture.FULL_BRIGHT);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @OnlyIn(Dist.CLIENT)
    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                double radius, double unusedY, double unusedZ) {
            return new HeatRingParticle(level, x, y, z, sprites, (float) radius);
        }
    }
}
