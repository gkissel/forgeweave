package dev.gkissel.forgeweave.client.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.math.Quadrant;
import com.mojang.math.Transformation;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.KineticWeapon;

import net.neoforged.neoforge.client.model.quad.QuadTransforms;

/**
 * The spear in a hand (issue #1261): the icon, with {@link #EXTRA_PIXELS} more pixels of shaft. Vanilla
 * draws its spear twice, a 16x16 icon and a 32x32 picture for the hand. Our textures stay at 16x16, and a
 * diagonal shaft repeats itself, so the hand gets the same length from geometry instead: the butt end moves
 * out along the diagonal and the shaft's own pixels fill the gap.
 *
 * <p>Everything else on the icon stays where it is on the spear. That is what makes the material finishes,
 * the Broken head and the modifier overlays right in the hand with no art of their own.
 *
 * <p>A shaft made from a texture that is not a diagonal would come out broken, but every art set's is: the
 * tool diagonal is the rule the whole set is drawn on.
 */
final class SpearHeldModel {

    /**
     * Pixels of shaft added, a multiple of the shaft's 2-pixel pattern. 30 pixels in all, against the 32
     * of vanilla's, at the same pixel size.
     */
    static final int EXTRA_PIXELS = 14;
    /** Diagonal pixels, counted from the butt corner: the end cap, then one repeat of the pattern. */
    private static final int CAP = 4;
    private static final int PATTERN = 4;
    private static final int SPRITE = 16;

    /** {@code icon}'s quads with the shaft drawn out, centered on the item like any other model. */
    static List<BakedQuad> lengthen(List<BakedQuad> icon) {
        List<BakedQuad> quads = new ArrayList<>();
        BakedQuad.MaterialInfo shaft = null;
        for (BakedQuad quad : icon) {
            if (quad.materialInfo().sprite().contents().name().getPath().endsWith("handle")) {
                shaft = quad.materialInfo();
            } else {
                quads.add(quad);
            }
        }
        if (shaft != null) {
            addShaft(quads, shaft);
        }
        float centered = EXTRA_PIXELS / 2.0F / SPRITE;
        Transformation move = new Transformation(new Vector3f(centered, centered, 0.0F), null, null, null);
        return quads.stream().map(quad -> QuadTransforms.applyTransformation(quad, move)).toList();
    }

    /** Where a pixel of the lengthened shaft is, counted from the icon's top left, and what it looks like. */
    private record Pixel(int x, int y) {}

    private static void addShaft(List<BakedQuad> quads, BakedQuad.MaterialInfo material) {
        SpriteContents sprite = material.sprite().contents();
        int scale = Math.max(1, sprite.width() / SPRITE); // A resource pack may draw the shaft finer.
        int size = SPRITE * scale;
        Map<Pixel, Pixel> shaft = new HashMap<>();
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                if (sprite.isTransparent(0, x, y)) {
                    continue;
                }
                Pixel source = new Pixel(x, y);
                int along = (x + size - 1 - y) / scale;
                int out = along < CAP ? EXTRA_PIXELS * scale : 0;
                shaft.put(new Pixel(x - out, y + out), source);
                if (along >= CAP && along < CAP + PATTERN) {
                    for (int step = PATTERN / 2; step <= EXTRA_PIXELS; step += PATTERN / 2) {
                        shaft.put(new Pixel(x - step * scale, y + step * scale), source);
                    }
                }
            }
        }
        float unit = (float) SPRITE / size;
        shaft.forEach((at, source) -> {
            for (Direction side : Direction.values()) {
                // Up is a lower y in the texture. A side another pixel covers is never seen.
                if (side.getAxis() == Direction.Axis.Z
                        || !shaft.containsKey(new Pixel(at.x() + side.getStepX(), at.y() - side.getStepY()))) {
                    quads.add(face(material, at, source, unit, side));
                }
            }
        });
    }

    /** One side of one pixel, as deep as vanilla makes a flat item. */
    private static BakedQuad face(BakedQuad.MaterialInfo material, Pixel at, Pixel source, float unit, Direction side) {
        return FaceBakery.bakeQuad(ForgeweaveQuads.NO_INTERNING,
                new Vector3f(at.x() * unit, SPRITE - (at.y() + 1) * unit, 7.5F),
                new Vector3f((at.x() + 1) * unit, SPRITE - at.y() * unit, 8.5F),
                new CuboidFace.UVs(source.x() * unit, source.y() * unit, (source.x() + 1) * unit,
                        (source.y() + 1) * unit),
                Quadrant.R0, material, side, BlockModelRotation.IDENTITY, null);
    }

    /** Vanilla turns a tired spear's blade back upright over this many ticks. */
    private static final int TIRING_TICKS = 20;
    /** In first person the blade turns at once, this far into raising the spear. */
    private static final float FIRST_PERSON_ROLL_START = 0.5F;
    private static final float FIRST_PERSON_ROLL_END = 0.55F;
    /** Where on the hand's own X and Z the two views turn the spear around. */
    private static final float FIRST_PERSON_PIVOT_X = 0.15F;
    private static final float THIRD_PERSON_PIVOT_Z = 0.125F;

    /**
     * {@code model}, turned so the blade stays upright while {@code holder} charges. Vanilla's charge rolls
     * the spear a quarter turn around its shaft, which lays a blade flat, and that roll is the last turn it
     * makes before the item's own display transform. So the same turn backwards, around the same point,
     * takes out the roll and nothing else of the animation. At rest, in a stab and when Broken there is no
     * roll to take out and {@code model} comes back as it is.
     */
    static Matrix4fc upright(Matrix4fc model, ItemTransform display, ItemDisplayContext context, ItemStack stack,
            @Nullable LivingEntity holder) {
        KineticWeapon charge = stack.get(DataComponents.KINETIC_WEAPON);
        if (charge == null || holder == null || !holder.isUsingItem()) {
            return model;
        }
        boolean left = context.leftHand();
        boolean usesLeft = (holder.getUsedItemHand() == InteractionHand.MAIN_HAND) == (holder.getMainArm() == HumanoidArm.LEFT);
        if (left != usesLeft) {
            return model;
        }
        Minecraft minecraft = Minecraft.getInstance();
        float partialTick = holder.level().tickRateManager().isEntityFrozen(holder) ? 1.0F
                : minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Matrix4f counter = counterRoll(charge, holder.getTicksUsingItem(partialTick), context.firstPerson(), left);
        PoseStack.Pose pose = new PoseStack().last();
        display.apply(left, pose);
        Matrix4f displayed = pose.pose();
        return new Matrix4f(displayed).invert().mul(counter).mul(displayed).mul(model);
    }

    /** The turn that undoes vanilla's roll, in the space of the hand, {@code ticks} into a charge. */
    static Matrix4f counterRoll(KineticWeapon charge, float ticks, boolean firstPerson, boolean left) {
        float time = firstPerson ? ticks - 1.0F : ticks; // The first-person view runs a tick behind.
        int delay = charge.delayTicks();
        int tired = delay + charge.dismountConditions().map(KineticWeapon.Condition::maxDurationTicks).orElse(0);
        float raised = progress(time, 0.0F, delay);
        float rolled = firstPerson ? progress(raised, FIRST_PERSON_ROLL_START, FIRST_PERSON_ROLL_END) : raised;
        float quarterTurns = rolled - progress(time, tired - TIRING_TICKS, tired);
        int side = left ? -1 : 1;
        return new Matrix4f().rotateAround(Axis.YP.rotationDegrees(-90.0F * side * quarterTurns),
                firstPerson ? side * FIRST_PERSON_PIVOT_X : 0.0F, 0.0F, firstPerson ? 0.0F : THIRD_PERSON_PIVOT_Z);
    }

    private static float progress(float value, float start, float end) {
        return Math.clamp(Mth.inverseLerp(value, start, end), 0.0F, 1.0F);
    }

    private SpearHeldModel() {}
}
