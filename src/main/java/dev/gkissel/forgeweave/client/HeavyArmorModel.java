package dev.gkissel.forgeweave.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.monster.zombie.ZombieVillagerModel;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * The heavy set's worn silhouette: vanilla's armor mesh plus a crest, brow and bevor on the helmet,
 * pauldrons and a breastplate slab on the chest, hip and knee plates on the leggings, and cuffs,
 * greaves and sabatons on the boots.
 *
 * <p>Every added box is a child of the vanilla part it sits on, so the pivots and the poses stay
 * vanilla's. 26.1 gives each slot a mesh of its own, so a mixed set draws only the plates of the
 * pieces that are heavy. The base boxes are included rather than drawn by the original model because
 * a piece is drawn with one model.
 *
 * <p>26.1 also poses a model at the moment it draws, long after the armor layer asked for it. So this
 * keeps the model it stands in for, and {@link #setupAnim} poses that one and copies the result. That
 * is how a zombie's raised arms, an armor stand's pose and a husk's scale reach the added plates.
 *
 * <p>The boxes sample the same 64x32 sheets, in the hat area and the gaps that every vanilla trim
 * pattern leaves blank, so a trim shows on the armor and not on the added plates. That is also why
 * the hat box itself is dropped. {@code scripts/generate_heavy_armor_art.py} paints those areas.
 *
 * <p>Sizes end in tenths on purpose: no added face may share a plane with a face of the base mesh,
 * light or heavy, or the two would z-fight. Nothing is added to the back, where capes and elytra hang.
 *
 * <p>The geometry comes from code and is baked once for the life of the client. One instance wraps it
 * per draw, around the wearer's model; instances share the parts because each is posed and drawn
 * before the next.
 */
public final class HeavyArmorModel extends HumanoidModel<HumanoidRenderState> {
    /**
     * Vanilla's 1.0, plus what piglins get (their head is exactly as wide as a 1.0 helmet, so that
     * one would z-fight). One model for every wearer, and the difference is too small to see.
     */
    private static final float OUTER = 1.02F;
    /** What {@code ZombieVillagerModel#createArmorLayer} adds to the body so the robe stays inside it. */
    private static final float ROBE_CLEARANCE = 0.1F;
    /** Vanilla's leggings inflation. */
    private static final float INNER = 0.5F;
    /** {@code ZombieVillagerModel#createArmorLayer} puts the helmet two pixels up, on the taller head. */
    private static final float VILLAGER_HEAD_RAISE = 2.0F;

    private static final ArmorModelSet<ModelPart> PARTS = layers().map(LayerDefinition::bakeRoot);

    private final HumanoidModel<?> wearer;

    /** The plates for a piece worn in {@code slot}, following {@code wearer}, the armor model it replaces. */
    HeavyArmorModel(EquipmentSlot slot, HumanoidModel<?> wearer) {
        super(PARTS.get(slot));
        this.wearer = wearer;
    }

    /** The original was picked for this very render state, so its state type fits. */
    @SuppressWarnings("unchecked")
    @Override
    public void setupAnim(HumanoidRenderState state) {
        resetPose();
        ((HumanoidModel<HumanoidRenderState>) wearer).setupAnim(state);
        follow(wearer.root(), root());
        follow(wearer.head, head);
        follow(wearer.body, body);
        follow(wearer.rightArm, rightArm);
        follow(wearer.leftArm, leftArm);
        follow(wearer.rightLeg, rightLeg);
        follow(wearer.leftLeg, leftLeg);
        if (wearer instanceof ZombieVillagerModel<?>) {
            head.y -= VILLAGER_HEAD_RAISE * head.yScale;
        }
    }

    private static void follow(ModelPart from, ModelPart to) {
        to.loadPose(from.storePose());
        to.visible = from.visible;
    }

    /** One mesh per slot: the leggings over the {@code humanoid_leggings} sheets, the rest over {@code humanoid}. */
    static ArmorModelSet<LayerDefinition> layers() {
        ArmorModelSet<MeshDefinition> meshes =
                createArmorMeshSet(new CubeDeformation(INNER), new CubeDeformation(OUTER));

        PartDefinition head = meshes.head().getRoot().getChild("head");
        head.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        head.addOrReplaceChild("heavy_helmet", CubeListBuilder.create()
                .texOffs(32, 2).addBox(-1.0F, -11.2F, -4.0F, 2.0F, 2.0F, 8.0F, grow(0.1F, 0.1F, 0.7F))
                .texOffs(29, 1).addBox(-4.0F, -6.9F, -5.7F, 8.0F, 2.0F, 1.0F, grow(1.5F, 0.0F, 0.1F))
                .texOffs(36, 13).addBox(-3.0F, -3.1F, -5.9F, 6.0F, 4.0F, 1.0F, grow(0.4F, 0.2F, 0.2F)),
                PartPose.ZERO);

        PartDefinition chest = meshes.chest().getRoot();
        chest.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 16)
                .addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(OUTER + ROBE_CLEARANCE)), PartPose.ZERO)
                .addOrReplaceChild("heavy_chestplate", CubeListBuilder.create()
                .texOffs(29, 1).addBox(-4.0F, 2.1F, -3.5F, 8.0F, 5.0F, 1.0F, grow(0.4F, 0.6F, 0.3F)), PartPose.ZERO);
        chest.getChild("right_arm").addOrReplaceChild("heavy_pauldron",
                pauldron(CubeListBuilder.create(), -5.2F), PartPose.ZERO);
        chest.getChild("left_arm").addOrReplaceChild("heavy_pauldron",
                pauldron(CubeListBuilder.create().mirror(), 0.2F), PartPose.ZERO);

        PartDefinition legs = meshes.legs().getRoot();
        legs.getChild("right_leg").addOrReplaceChild("heavy_leggings",
                leg(CubeListBuilder.create(), -3.5F), PartPose.ZERO);
        legs.getChild("left_leg").addOrReplaceChild("heavy_leggings",
                leg(CubeListBuilder.create().mirror(), 2.5F), PartPose.ZERO);

        PartDefinition feet = meshes.feet().getRoot();
        feet.getChild("right_leg").addOrReplaceChild("heavy_boot", boot(CubeListBuilder.create()), PartPose.ZERO);
        feet.getChild("left_leg").addOrReplaceChild("heavy_boot", boot(CubeListBuilder.create().mirror()), PartPose.ZERO);

        return meshes.map(mesh -> LayerDefinition.create(mesh, 64, 32));
    }

    /** A shoulder dome with a second, narrower plate showing below it; {@code x} is its low edge. */
    private static CubeListBuilder pauldron(CubeListBuilder cubes, float x) {
        return cubes
                .texOffs(42, 0).addBox(x, -3.8F, -3.0F, 5.0F, 4.0F, 6.0F, grow(0.3F, 0.4F, 0.6F))
                .texOffs(42, 0).addBox(x, 0.6F, -3.0F, 5.0F, 2.0F, 6.0F, grow(0.0F, 0.2F, 0.3F));
    }

    /** A flared cuff, a shin plate and a foot plate that stops short of the ground. */
    private static CubeListBuilder boot(CubeListBuilder cubes) {
        return cubes
                .texOffs(48, 10).addBox(-2.0F, 4.6F, -2.0F, 4.0F, 2.0F, 4.0F, grow(1.4F, 0.1F, 1.4F))
                .texOffs(53, 0).addBox(-2.0F, 6.0F, -3.4F, 4.0F, 5.0F, 1.0F, grow(0.2F, 0.0F, 0.2F))
                .texOffs(48, 10).addBox(-2.0F, 10.2F, -3.0F, 4.0F, 2.0F, 4.0F, grow(1.2F, 0.1F, 1.3F));
    }

    /** A knee cop in front and a hip plate on the outside of the thigh; {@code hip} is its low edge. */
    private static CubeListBuilder leg(CubeListBuilder cubes, float hip) {
        return cubes
                .texOffs(32, 0).addBox(-2.0F, 2.9F, -3.5F, 4.0F, 3.0F, 2.0F, grow(0.3F, 0.0F, 0.25F))
                .texOffs(44, 0).addBox(hip, -0.3F, -2.0F, 1.0F, 5.0F, 4.0F, grow(0.2F, 0.0F, 0.6F));
    }

    private static CubeDeformation grow(float x, float y, float z) {
        return new CubeDeformation(x, y, z);
    }
}
