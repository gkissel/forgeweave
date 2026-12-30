package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;

import net.minecraft.client.model.AgeableHierarchicalModel;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

import dev.gkissel.forgeweave.entity.HitPlace;
import dev.gkissel.forgeweave.mixin.AgeableListModelAccessor;

/**
 * The spot on a model where a thrown weapon is stuck (issue #1499): the part it struck, and the place and turn
 * on that part, so that it goes along when the part moves. It is worked out once, from the pose the model has
 * when the weapon is first drawn, by following the way the weapon was flying to the first cube near its path.
 *
 * <p>A model that does not tell its parts, a rabbit's or some other mod's, gets a place just inside its body
 * instead, which follows the mob but no limb.
 *
 * @param model what it was worked out for. Another model of the same mob needs its own
 * @param group the parts that move together for a baby, or {@code null} for a place on no part
 * @param path from the model down to the part
 * @param at the place on the part, in blocks
 * @param turn from the way the weapon was flying, +x, to the part's own axes
 * @param size how much larger the weapon must be drawn to have its own size on a small mob
 */
record StuckAnchor(EntityModel<?> model, @Nullable Group group, List<ModelPart> path, Vector3f at, Quaternionf turn, float size) {

    private static final Logger LOGGER = LogUtils.getLogger();
    /** Blocks along the weapon's way that are looked at. No mob is longer. */
    private static final float FAR = 32.0F;
    /** For a cube the way misses: blocks along it that are looked at, and between two points there. */
    private static final float LOOK = 3.0F;
    private static final float STEP = 0.125F;
    /** A block aside costs as much as this many straight on: a cow's belly is nearer than its far leg. */
    private static final float ASIDE = 3.0F;
    /** How far into a body without parts the weapon goes, as a share of its width. */
    private static final float INTO_BODY = 0.25F;

    /** Parts drawn one after the other, with what the model does to them all while it is young. */
    record Group(Iterable<ModelPart> parts, boolean head) {}

    /**
     * @param toBody what the renderer does to the model, seen from the mob ({@link HitPlace})
     * @param width the mob's hitbox
     */
    static StuckAnchor find(EntityModel<?> model, Matrix4f toBody, HitPlace place, float width) {
        Spot best = null;
        try {
            for (Group group : groups(model)) {
                PoseStack poseStack = new PoseStack();
                poseStack.mulPose(toBody);
                young(model, group, poseStack);
                for (ModelPart root : group.parts()) {
                    best = nearest(best, group, root, poseStack, place);
                }
            }
        } catch (RuntimeException e) { // Another mod's model may do anything here, and this is only a decoration.
            LOGGER.debug("Could not read the parts of {}", model.getClass().getName(), e);
            best = null;
        }
        if (best == null) {
            Vector3f inside = new Vector3f(place.along()).mul(width * INTO_BODY).add(place.at());
            return place(model, null, List.of(), toBody, new Matrix4f(toBody).invert().transformPosition(inside), place);
        }
        return place(model, best.group(), best.path(), best.toBody(), best.at(), place);
    }

    /** The groups a model draws its parts in, or none for one that does not tell. */
    private static List<Group> groups(EntityModel<?> model) {
        return switch (model) {
            case AgeableListModel<?> list -> {
                var parts = (AgeableListModelAccessor) list;
                yield List.of(new Group(parts.forgeweave$headParts(), true), new Group(parts.forgeweave$bodyParts(), false));
            }
            case AgeableHierarchicalModel<?> grows when grows.young -> List.of();
            case HierarchicalModel<?> tree -> List.of(new Group(List.of(tree.root()), false));
            case ListModel<?> list -> List.of(new Group(list.parts(), false));
            default -> List.of();
        };
    }

    /** What {@code AgeableListModel#renderToBuffer} does before it draws a baby's head or body. */
    private static void young(EntityModel<?> model, Group group, PoseStack poseStack) {
        if (!model.young || !(model instanceof AgeableListModel<?>)) {
            return;
        }
        var baby = (AgeableListModelAccessor) model;
        if (!group.head()) {
            float scale = 1.0F / baby.forgeweave$babyBodyScale();
            poseStack.scale(scale, scale, scale);
            poseStack.translate(0.0F, baby.forgeweave$bodyYOffset() / 16.0F, 0.0F);
            return;
        }
        if (baby.forgeweave$scaleHead()) {
            float scale = 1.5F / baby.forgeweave$babyHeadScale();
            poseStack.scale(scale, scale, scale);
        }
        poseStack.translate(0.0F, baby.forgeweave$babyYHeadOffset() / 16.0F, baby.forgeweave$babyZHeadOffset() / 16.0F);
    }

    /** A place on a cube, and how far the weapon would have to go for it. */
    private record Spot(Group group, List<ModelPart> path, Matrix4f toBody, Vector3f at, float cost) {}

    private static Spot nearest(@Nullable Spot known, Group group, ModelPart root, PoseStack poseStack, HitPlace place) {
        Spot[] best = {known};
        root.visit(poseStack, (pose, path, index, cube) -> {
            Matrix4f toBody = new Matrix4f(pose.pose());
            Matrix4f toPart = new Matrix4f(toBody).invert();
            Vector3f from = toPart.transformPosition(new Vector3f(place.along()).mul(-1.0F).add(place.at()));
            Vector3f way = toPart.transformDirection(new Vector3f(place.along()));
            Vector3f min = new Vector3f(cube.minX, cube.minY, cube.minZ).div(16.0F);
            Vector3f max = new Vector3f(cube.maxX, cube.maxY, cube.maxZ).div(16.0F);
            Spot spot = spot(group, toBody, from, way, min, max);
            if (best[0] == null || spot.cost() < best[0].cost()) {
                List<ModelPart> parts = visiblePath(root, path);
                if (parts != null) {
                    best[0] = new Spot(group, parts, toBody, spot.at(), spot.cost());
                }
            }
        });
        return best[0];
    }

    private static Spot spot(Group group, Matrix4f toBody, Vector3f from, Vector3f way, Vector3f min, Vector3f max) {
        float enter = 0.0F;
        float leave = FAR;
        for (int axis = 0; axis < 3; axis++) {
            float speed = way.get(axis);
            float low = min.get(axis) - from.get(axis);
            float high = max.get(axis) - from.get(axis);
            if (Math.abs(speed) < 1.0E-6F) {
                if (low > 0.0F || high < 0.0F) {
                    leave = -1.0F;
                }
                continue;
            }
            enter = Math.max(enter, Math.min(low / speed, high / speed));
            leave = Math.min(leave, Math.max(low / speed, high / speed));
        }
        if (enter <= leave) {
            return new Spot(group, List.of(), toBody, new Vector3f(way).mul(enter).add(from), enter);
        }
        Vector3f nearest = new Vector3f();
        float cost = Float.MAX_VALUE;
        for (float along = 0.0F; along <= LOOK; along += STEP) {
            Vector3f point = new Vector3f(way).mul(along).add(from);
            Vector3f onCube = new Vector3f(Mth.clamp(point.x, min.x, max.x), Mth.clamp(point.y, min.y, max.y), Mth.clamp(point.z, min.z, max.z));
            float aside = toBody.transformDirection(new Vector3f(onCube).sub(point)).length();
            if (along + aside * ASIDE < cost) {
                cost = along + aside * ASIDE;
                nearest = onCube;
            }
        }
        return new Spot(group, List.of(), toBody, nearest, cost);
    }

    /** The parts from {@code root} down to {@code path}, or {@code null} if one of them is not drawn. */
    @Nullable
    private static List<ModelPart> visiblePath(ModelPart root, String path) {
        List<ModelPart> parts = new ArrayList<>(List.of(root));
        for (String name : path.split("/")) {
            if (!name.isEmpty()) {
                parts.add(parts.getLast().getChild(name));
            }
        }
        return parts.getLast().skipDraw || parts.stream().anyMatch(part -> !part.visible) ? null : List.copyOf(parts);
    }

    private static StuckAnchor place(EntityModel<?> model, @Nullable Group group, List<ModelPart> path, Matrix4f toBody,
            Vector3f at, HitPlace place) {
        Vector3f way = place.along();
        // The frame an arrow is drawn in: +x is the way it flies and +y stays up.
        Quaternionf flight = Axis.YP.rotation((float) Mth.atan2(way.x, way.z) - Mth.HALF_PI)
                .mul(Axis.ZP.rotation((float) Mth.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z))));
        float size = (float) Math.cbrt(Math.abs(toBody.determinant3x3()));
        Quaternionf turn = toBody.getUnnormalizedRotation(new Quaternionf()).conjugate().mul(flight);
        return new StuckAnchor(model, group, path, at, turn, size < 1.0E-4F ? 1.0F : 1.0F / size);
    }

    /** From where the model is drawn to the spot, with +x the way the weapon was flying. */
    void apply(PoseStack poseStack) {
        if (group != null) {
            young(model, group, poseStack);
        }
        for (ModelPart part : path) {
            part.translateAndRotate(poseStack);
        }
        poseStack.translate(at.x, at.y, at.z);
        poseStack.mulPose(turn);
        poseStack.scale(size, size, size);
    }
}
