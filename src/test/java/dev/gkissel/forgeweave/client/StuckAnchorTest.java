package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;

import dev.gkissel.forgeweave.entity.HitPlace;

/** Where on a model a thrown weapon sticks (issue #1499), on a creeper that looks along +z. */
class StuckAnchorTest {
    private static final float WIDTH = 0.6F;
    private static final Vector3f BACKWARDS = new Vector3f(0.0F, 0.0F, -1.0F);

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final ModelPart root = CreeperModel.createBodyLayer(CubeDeformation.NONE).bakeRoot();
    private final CreeperModel<?> creeper = new CreeperModel<>(root);

    private static Matrix4f toBody(float size) {
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.scale(size, size, size);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        return poseStack.last().pose();
    }

    private static Matrix4f drawn(StuckAnchor anchor, float size) {
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(toBody(size));
        anchor.apply(poseStack);
        return poseStack.last().pose();
    }

    private static HitPlace front(float x, float y) {
        return new HitPlace(new Vector3f(x, y, WIDTH / 2.0F), BACKWARDS);
    }

    @Test
    void itSticksInThePartInItsWay() {
        assertSame(root.getChild("head"), StuckAnchor.find(creeper, toBody(1.0F), front(0.0F, 1.4F), WIDTH).path().getLast());
        assertSame(root.getChild("body"), StuckAnchor.find(creeper, toBody(1.0F), front(0.0F, 0.7F), WIDTH).path().getLast());
        StuckAnchor leg = StuckAnchor.find(creeper, toBody(1.0F), front(0.1F, 0.2F), WIDTH);
        ModelPart left = root.getChild("left_front_leg");
        assertSame(left, leg.path().getLast(), "a mob's left is at +x when it looks along +z");
        Vector3f at = drawn(leg, 1.0F).getTranslation(new Vector3f());
        assertEquals(0.1F, at.x, 1.0E-3F);
        assertEquals(0.2F, at.y, 1.0E-2F);
        assertTrue(at.z > 0.0F && at.z < 0.4F, "on the front of the leg, got " + at.z);
    }

    /** +x is the way it flew and +y is up, at the size it has in the world, however small the mob is drawn. */
    @Test
    void itKeepsItsWayAndItsSize() {
        for (float size : new float[] {0.5F, 1.0F, 4.0F}) {
            Matrix4f drawn = drawn(StuckAnchor.find(creeper, toBody(size), new HitPlace(new Vector3f(0.0F, 0.7F * size, 1.0F), BACKWARDS), WIDTH), size);
            near(BACKWARDS, drawn.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F)));
            near(new Vector3f(0.0F, 1.0F, 0.0F), drawn.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)));
        }
    }

    @Test
    void itGoesAlongWithThePart() {
        StuckAnchor leg = StuckAnchor.find(creeper, toBody(1.0F), front(0.1F, 0.1F), WIDTH);
        Vector3f before = drawn(leg, 1.0F).getTranslation(new Vector3f());
        root.getChild("left_front_leg").xRot = 0.8F;
        assertTrue(drawn(leg, 1.0F).getTranslation(new Vector3f()).distance(before) > 0.1F);
    }

    /** A way past every cube ends on the nearest one, and a part that is not drawn holds nothing. */
    @Test
    void itFindsTheNearestPart() {
        assertSame(root.getChild("head"), StuckAnchor.find(creeper, toBody(1.0F), front(0.29F, 1.68F), WIDTH).path().getLast());
        root.getChild("head").visible = false;
        assertFalse(StuckAnchor.find(creeper, toBody(1.0F), front(0.0F, 1.4F), WIDTH).path().contains(root.getChild("head")));
    }

    /** Other mods' models: one that tells no parts, and one that fails when it is asked. */
    @Test
    void anUnknownModelGetsAPlaceInItsBody() {
        for (EntityModel<Entity> model : java.util.List.of(new Unknown(), new Broken())) {
            StuckAnchor anchor = StuckAnchor.find(model, toBody(1.0F), front(0.0F, 1.0F), WIDTH);
            assertNull(anchor.group());
            near(new Vector3f(0.0F, 1.0F, WIDTH / 4.0F), drawn(anchor, 1.0F).getTranslation(new Vector3f()));
        }
    }

    private static void near(Vector3f expected, Vector3f actual) {
        assertTrue(expected.distance(actual) < 1.0E-3F, "expected " + expected + ", got " + actual);
    }

    private static class Unknown extends EntityModel<Entity> {
        @Override
        public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch) {}

        @Override
        public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int color) {}
    }

    private static final class Broken extends net.minecraft.client.model.ListModel<Entity> {
        @Override
        public Iterable<ModelPart> parts() {
            throw new IllegalStateException("not while it is asked here");
        }

        @Override
        public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch) {}
    }
}
