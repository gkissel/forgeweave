package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntUnaryOperator;

import javax.annotation.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.QuadTransformers;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.BowItem;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.item.SpearItem;
import dev.gkissel.forgeweave.item.TridentItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.Fortification;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ModifierArt;
import dev.gkissel.forgeweave.tool.ToolArt;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolMaterials;

/**
 * Renders what a tool's item model draws on top of its own layers: applied modifiers as overlay
 * layers (issue #257) and a bow's nocked ammo (T52, issue #483) -- upstream 1.12's {@code
 * BakedToolModel#addModifierQuads} and {@code BakedBowModel#addExtraQuads} adapted to NeoForge's
 * baked-model pipeline. The two live together here for upstream's own reason: they are two extra
 * quad lists appended by one baked model, resolved from one stack at one moment, and the ammo has to
 * know which draw stage the modifier overlays resolved to.
 *
 * <p><b>Upstream behavior, mirrored here:</b> every modifier on the tool that has overlay art
 * renders, in application order, with <b>no cap</b> -- upstream walks the whole base modifiers tag
 * list and appends quads for each id its {@code modifierParts} map knows ({@code
 * addModifierQuads}); a modifier without art simply draws nothing. Forgeweave's own marks ({@link
 * ModifierArt#hasMark}) draw after the upstream overlays, which are large and would hide them, and on
 * the solid shield they are painted on its surface ({@link #surfaceQuads}). Every overlay is untinted
 * (upstream bakes it through a plain {@code ItemLayerModel} retexture) <b>except</b> fortification
 * (T70, issue #501): upstream's {@code ModFortify#hasTexturePerMaterial} bakes that one overlay
 * through {@code MaterialModel} instead, tinted to the fortifying material's color -- see
 * {@code ForgeweaveItemColors#FORTIFICATION_TINT_INDEX} and {@code #fortificationTint}.
 *
 * <p><b>Mechanism:</b> the tools' generated {@code item/handheld} layer models stay untouched;
 * {@link ModelEvent.ModifyBakingResult} wraps each tool's baked model so its {@link ItemOverrides}
 * resolve per stack -- the same seam vanilla uses for bow pull states, and the least invasive hook
 * over the existing generated models. A stack with overlay-bearing modifiers resolves to a cached
 * composed model whose unculled quad list is the tool's own quads plus one baked sprite layer per
 * modifier ({@link UnbakedGeometryHelper#createUnbakedItemElements}, the same quads a model JSON
 * layer would bake to). The overlay sprites are stitched by the existing {@code derived/tools}
 * directory atlas source ({@code assets/minecraft/atlases/blocks.json}), which walks its
 * subdirectories, and the marks by the {@code tools} one.
 *
 * <p>Every non-armor tool selects a baked finish sprite for each material layer before modifiers
 * are added. Loose part items use the same finishes. Unknown materials, broken tools and the Legacy
 * resource pack keep their normal tint and model art.
 *
 * <p><b>Z-fighting:</b> upstream scales every modifier layer up slightly in depth so it always sits
 * above the tool's own layers ({@code ModifierModel#bakeModels}, {@code s = 0.025}); the {@link
 * #OVERLAY_DEPTH_STATE} scale reproduces that (vanilla applies model-state transforms about the
 * block center, so a bare z-scale is upstream's translate-plus-scale in one). As upstream, all
 * overlays share the one transform: two overlapping overlay pixels resolve by draw order, which is
 * application order.
 *
 * <p><b>The nocked ammo</b> is the ammo item's <em>own baked model</em>, moved to the spot
 * {@link ToolArt#ammoPosition} names -- upstream wraps it in a Mantle {@code TRSRBakedModel} and
 * appends its quads, and {@link #nockedQuads} is that transform (rotation about the item's centre,
 * then the offset, which is what Mantle's {@code blockCenterToCorner} amounts to). It draws last, so
 * an arrow lies over both the tool and its overlays.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModifierOverlayModels {

    /** Upstream {@code ModifierModel#bakeModels}'s {@code s}: how much deeper the overlay box is. */
    private static final float OVERLAY_DEPTH_GROWTH = 0.025f;

    /** See the class javadoc; {@code ModelState}'s uv-lock default is untouched. */
    private static final ModelState OVERLAY_DEPTH_STATE = new ModelState() {
        private final Transformation transformation =
                new Transformation(null, null, new Vector3f(1.0f, 1.0f, 1.0f + OVERLAY_DEPTH_GROWTH), null);

        @Override
        public Transformation getRotation() {
            return transformation;
        }
    };

    /**
     * Composed models by (tool model, overlay list), so a frame re-render is a map hit -- upstream
     * cached the same way ({@code BakedToolModel}'s Guava cache). Cleared on every rebake, since
     * cached quads hold sprites of the previous atlas.
     */
    private static final Map<CacheKey, BakedModel> COMPOSED = new ConcurrentHashMap<>();
    private static final Map<FinishKey, BakedModel> FINISHED = new ConcurrentHashMap<>();
    private static final Map<PartFinishKey, BakedModel> FINISHED_PARTS = new ConcurrentHashMap<>();
    /** The in-hand shape of a spear's or trident's icon model, by that model. */
    private static final Map<BakedModel, BakedModel> HELD = new ConcurrentHashMap<>();
    private static final Map<BakedModel, BakedModel> LONG_SHAFTS = new ConcurrentHashMap<>();

    private record FinishKey(BakedModel base, String tool, List<ResourceLocation> materials, int stage) {}
    private record PartFinishKey(BakedModel base, String part, ResourceLocation material) {}

    /**
     * {@code ammo} is the ammo's <em>resolved model</em> rather than the stack (upstream keys on
     * item + meta + NBT), and {@code ammoTint} the colour that model's quads are baked in --
     * together they are everything about the ammo stack the composed quads can still vary by, since
     * {@link #nockedQuads} resolves the tint at bake time and clears the index (#600).
     * {@code stage} carries the ammo's position, which {@code base} alone does not -- a bow's model
     * is one instance per item, not per draw stage.
     *
     * <p>ponytail: {@code ammoTint} is tint index 0's colour only -- every vanilla arrow that
     * carries a colour at all (the tipped one) carries it there, and vanilla's own handler answers
     * {@code -1} for every higher index. Widen it to the full index list if a modded arrow ever
     * varies a second tinted layer independently.
     */
    private record CacheKey(BakedModel base, List<TintedOverlay> overlays, @Nullable BakedModel ammo, int stage,
            int ammoTint) {}

    /**
     * One overlay sprite plus the tint index its quad bakes at -- {@code -1} (untinted) for every
     * overlay except fortification's, which bakes at {@code ForgeweaveItemColors#FORTIFICATION_TINT_INDEX}
     * (T70, issue #501). Caching the composed model by this pair rather than the sprite alone is
     * still safe with a shared cache across different fortifying materials: the tint index is all a
     * baked quad ever carries, the actual color is resolved live from the rendered stack by the
     * registered {@code ItemColor} every frame (the same reason a shared dyed-leather or
     * stained-glass-pane model recolors correctly per stack), so two fortifications sharing a tool's
     * overlay sprite share one cache entry and still render each other's color correctly.
     */
    private record TintedOverlay(ResourceLocation sprite, int tint, boolean mark) {}

    @SubscribeEvent
    static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        COMPOSED.clear();
        FINISHED.clear();
        FINISHED_PARTS.clear();
        HELD.clear();
        LONG_SHAFTS.clear();
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            ModelResourceLocation key =
                    ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(entry.tool().get()));
            BakedModel base = event.getModels().get(key);
            if (base != null) {
                event.getModels().put(key, new OverlayAwareModel(base, entry.constants().id()));
            }
        }
        for (var item : BuiltInRegistries.ITEM) {
            if (!(item instanceof PartItem)) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals(Forgeweave.MODID)) {
                continue;
            }
            ModelResourceLocation key = ModelResourceLocation.inventory(id);
            BakedModel base = event.getModels().get(key);
            if (base != null) {
                event.getModels().put(key, new PartFinishAwareModel(base, id.getPath()));
            }
        }
    }

    /**
     * The wrapper every tool model gets: identical to the tool's own model until its overrides
     * resolve a stack that carries overlay-bearing modifiers.
     */
    private static final class OverlayAwareModel extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level,
                    @Nullable LivingEntity entity, int seed) {
                // The tool's own model JSON carries overrides of its own -- the Broken one (issue
                // #284) -- so resolve those first and overlay whichever model they picked. Returning
                // originalModel unconditionally here is what would swallow them.
                BakedModel resolved = originalModel.getOverrides().resolve(originalModel, stack, level, entity, seed);
                if (resolved == null) {
                    resolved = originalModel;
                }
                int shaft = ToolArt.heldShaftPixels(tool);
                BakedModel icon = dress(resolved, stack, level, entity);
                return shaft == 0 ? icon : new HeldShaftModel(icon,
                        dress(LONG_SHAFTS.computeIfAbsent(resolved, base -> longShaftModel(base, shaft)), stack, level, entity));
            }

            /** {@code resolved} in its materials' finishes, with its modifiers and nocked ammo on top. */
            private BakedModel dress(BakedModel resolved, ItemStack stack, @Nullable ClientLevel level,
                    @Nullable LivingEntity entity) {
                int stage = drawStage(tool, stack, entity);
                resolved = materialFinish(tool, resolved, stack, stage);
                List<TintedOverlay> overlays = overlaySprites(tool, stack, stage);
                ItemStack ammo = nockedAmmo(tool, stack, entity, stage);
                BakedModel ammoModel = ammo.isEmpty() ? null
                        : Minecraft.getInstance().getItemRenderer().getModel(ammo, level, entity, 0);
                if (!overlays.isEmpty() || ammoModel != null) {
                    BakedModel base = resolved;
                    float[] ammoPosition = ToolArt.ammoPosition(tool, stage);
                    boolean solid = tool.equals(ToolConstants.SHIELD.id());
                    resolved = COMPOSED.computeIfAbsent(new CacheKey(base, overlays, ammoModel, stage, ammoColor(ammo, 0)),
                            cacheKey -> compose(base, overlays, ammoModel, ammo, ammoPosition, solid));
                }
                if (stack.getItem() instanceof TridentItem) { // #1326
                    return TridentHeldModel.inHand(resolved, HELD.computeIfAbsent(resolved, TridentHeldModel::of),
                            entity, stack);
                }
                // #1261: a spear is longer in the hand than on its icon.
                return stack.getItem() instanceof SpearItem
                        ? SpearHeldModel.inHand(resolved, HELD.computeIfAbsent(resolved, SpearHeldModel::lengthen), entity)
                        : resolved;
            }
        };
        private final String tool;

        OverlayAwareModel(BakedModel original, String tool) {
            super(original);
            this.tool = tool;
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    /** The icon everywhere but in a hand, where it swaps to the same tool with a longer shaft (issue #1261). */
    private static final class HeldShaftModel extends BakedModelWrapper<BakedModel> {
        private final BakedModel held;

        HeldShaftModel(BakedModel icon, BakedModel held) {
            super(icon);
            this.held = held;
        }

        @Override
        public ItemOverrides getOverrides() {
            return ItemOverrides.EMPTY; // Already resolved, as in compose below.
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
            BakedModel shown = switch (context) {
                case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> held;
                default -> originalModel;
            };
            return shown.applyTransform(context, poseStack, leftHand);
        }
    }

    private static BakedModel longShaftModel(BakedModel base, int pixels) {
        return finishedQuadsModel(base, withLongShaft(base.getQuads(null, null, RandomSource.create(0L)), pixels));
    }

    /**
     * {@code quads} plus a copy of the handle layer, the model's layer 0, moved {@code pixels} down the
     * sprite's diagonal. The copy keeps its tint index, so it takes the handle's finish like the
     * original. It is a hair thicker so that it wins over the icon's butt cap where the two overlap.
     */
    static List<BakedQuad> withLongShaft(List<BakedQuad> quads, int pixels) {
        float step = -pixels / 16.0f;
        Transformation down = new Transformation(new Matrix4f()
                .translation(step, step, 0.5f)
                .scale(1.0f, 1.0f, 1.0f + OVERLAY_DEPTH_GROWTH / 2)
                .translate(0.0f, 0.0f, -0.5f));
        List<BakedQuad> all = new ArrayList<>(quads);
        all.addAll(QuadTransformers.applying(down)
                .process(quads.stream().filter(quad -> quad.getTintIndex() == 0).toList()));
        return all;
    }

    private static BakedModel materialFinish(String tool, BakedModel base, ItemStack stack, int stage) {
        if (tool.equals("helmet") || tool.equals("chestplate") || tool.equals("leggings") || tool.equals("boots")
                || tool.startsWith("heavy_")) {
            return base;
        }
        if (ToolItem.isBroken(stack)) {
            return base;
        }
        if (legacySelected()) {
            return base;
        }
        ToolMaterials materials = stack.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        if (materials == null) {
            return base;
        }
        return FINISHED.computeIfAbsent(new FinishKey(base, tool, List.copyOf(materials.parts()), stage),
                key -> finishedModel(key.base(), key.tool(), key.materials(), key.stage()));
    }

    /** Whether the Legacy art set is on. It keeps the flat tint of the art it brings back. */
    static boolean legacySelected() {
        return Minecraft.getInstance().getResourcePackRepository().getSelectedIds().stream()
                .anyMatch(id -> id.contains("forgeweave") && id.contains("legacy"));
    }

    private static BakedModel finishedModel(BakedModel base, String tool, List<ResourceLocation> materials, int stage) {
        ToolAssemblyRecipes.Entry entry = ToolAssemblyRecipes.ENTRIES.stream()
                .filter(candidate -> candidate.constants().id().equals(tool)).findFirst().orElse(null);
        if (entry == null) {
            return base;
        }
        List<Integer> slots = ToolArt.layerSlots(entry.constants().parts());
        List<String> layers = ToolArt.layers(entry.constants().parts());
        List<BakedQuad> quads = new ArrayList<>();
        for (BakedQuad quad : base.getQuads(null, null, RandomSource.create(0L))) {
            int index = quad.getTintIndex();
            if (index < 0 || index >= slots.size() || slots.get(index) >= materials.size()) {
                quads.add(quad);
                continue;
            }
            ResourceLocation material = materials.get(slots.get(index));
            if (!material.getNamespace().equals(Forgeweave.MODID)) {
                quads.add(quad);
                continue;
            }
            ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID,
                    "material_finishes/" + tool + "/" + material.getPath() + "/" + layers.get(index)
                            + (stage > 0 ? "_draw" + stage : ""));
            TextureAtlasSprite target = blockAtlasSprite(texture);
            quads.add(target.contents().name().equals(MissingTextureAtlasSprite.getLocation())
                    ? quad : remapFinish(quad, target));
        }
        return finishedQuadsModel(base, quads);
    }

    private static final class PartFinishAwareModel extends BakedModelWrapper<BakedModel> {
        private final String part;
        private final ItemOverrides overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level,
                    @Nullable LivingEntity entity, int seed) {
                BakedModel resolved = originalModel.getOverrides().resolve(originalModel, stack, level, entity, seed);
                if (resolved == null) {
                    resolved = originalModel;
                }
                ResourceLocation material = stack.get(ForgeweaveDataComponents.MATERIAL.get());
                if (material == null || !material.getNamespace().equals(Forgeweave.MODID) || legacySelected()) {
                    return resolved;
                }
                BakedModel base = resolved;
                return FINISHED_PARTS.computeIfAbsent(new PartFinishKey(base, part, material),
                        key -> finishedPartModel(key.base(), key.part(), key.material()));
            }
        };

        private PartFinishAwareModel(BakedModel base, String part) {
            super(base);
            this.part = part;
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    private static BakedModel finishedPartModel(BakedModel base, String part, ResourceLocation material) {
        ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID,
                "material_finishes/parts/" + material.getPath() + "/" + part);
        TextureAtlasSprite target = blockAtlasSprite(texture);
        if (target.contents().name().equals(MissingTextureAtlasSprite.getLocation())) {
            return base;
        }
        List<BakedQuad> quads = new ArrayList<>();
        for (BakedQuad quad : base.getQuads(null, null, RandomSource.create(0L))) {
            quads.add(quad.getTintIndex() == 0 ? remapFinish(quad, target) : quad);
        }
        return finishedQuadsModel(base, quads);
    }

    private static BakedModel finishedQuadsModel(BakedModel base, List<BakedQuad> quads) {
        List<BakedQuad> baked = List.copyOf(quads);
        return new BakedModelWrapper<>(base) {
            @Override
            public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
                return side == null ? baked : super.getQuads(state, side, rand);
            }

            @Override
            public ItemOverrides getOverrides() {
                return ItemOverrides.EMPTY;
            }

            @Override
            public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
                super.applyTransform(context, poseStack, leftHand);
                return this;
            }

            @Override
            public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
                return List.of(this);
            }
        };
    }

    private static BakedQuad remapFinish(BakedQuad quad, TextureAtlasSprite target) {
        TextureAtlasSprite source = quad.getSprite();
        int[] vertices = quad.getVertices().clone();
        for (int vertex = 0; vertex < 4; vertex++) {
            int offset = vertex * IQuadTransformer.STRIDE + IQuadTransformer.UV0;
            float u = Float.intBitsToFloat(vertices[offset]);
            float v = Float.intBitsToFloat(vertices[offset + 1]);
            float u01 = (u - source.getU0()) / (source.getU1() - source.getU0());
            float v01 = (v - source.getV0()) / (source.getV1() - source.getV0());
            vertices[offset] = Float.floatToRawIntBits(target.getU0() + u01 * (target.getU1() - target.getU0()));
            vertices[offset + 1] = Float.floatToRawIntBits(target.getV0() + v01 * (target.getV1() - target.getV0()));
        }
        return new BakedQuad(vertices, -1, quad.getDirection(), target, quad.isShade(), quad.hasAmbientOcclusion());
    }

    /**
     * The overlay sprites {@code stack}'s modifiers draw, in application order (upstream's own
     * order: the base modifiers tag list is append-only), the marks after the rest. A sprite missing
     * from the atlas is skipped defensively, as upstream skips ids its {@code modifierParts} map lacks --
     * {@code ModifierArtTest} and {@code ModifierMarksTest} make that unreachable for shipped modifiers.
     */
    private static List<TintedOverlay> overlaySprites(String tool, ItemStack stack, int stage) {
        if (stack.getOrDefault(ForgeweaveDataComponents.HIDE_MODIFIER_VISUALS.get(), false)) {
            return List.of();
        }
        List<TintedOverlay> overlays = List.of();
        int marks = 0;
        for (ModifierEntry entry : ForgeweaveModifiers.of(stack)) {
            String texture = ModifierArt.overlay(tool, entry.id(), stage,
                    ForgeweaveModifiers.displayLevel(entry.id(), entry.level()));
            if (texture == null) {
                continue;
            }
            ResourceLocation sprite = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, texture);
            if (blockAtlasSprite(sprite).contents().name().equals(MissingTextureAtlasSprite.getLocation())) {
                continue;
            }
            if (overlays.isEmpty()) {
                overlays = new ArrayList<>(2);
            }
            int tint = Fortification.isFortification(entry.id()) ? ForgeweaveItemColors.FORTIFICATION_TINT_INDEX : -1;
            TintedOverlay overlay = new TintedOverlay(sprite, tint, ModifierArt.hasMark(tool, entry.id()));
            if (overlay.mark()) {
                overlays.add(overlay);
                marks++;
            } else {
                overlays.add(overlays.size() - marks, overlay);
            }
        }
        return overlays;
    }

    /**
     * Which pull stage's overlay art {@code stack} draws (M3.5 issue #400), 0 for "not drawn" --
     * upstream's {@code modifier_suffix}, which its own model loader resolves at the same moment it
     * resolves the draw-stage <em>layers</em>. The two have to agree, so this reads the same two item
     * properties the model's {@code overrides} do rather than the stack's state directly.
     */
    private static int drawStage(String tool, ItemStack stack, @Nullable LivingEntity entity) {
        if (ToolArt.hasLoadedState(tool) && ForgeweaveItemProperties.loaded(stack) > 0.0f) {
            return ToolArt.LOADED_STAGE;
        }
        return ForgeweaveItemProperties.pulling(stack, entity) > 0.0f
                ? ToolArt.drawStage(tool, ForgeweaveItemProperties.pull(stack, entity))
                : 0;
    }

    /**
     * The ammo {@code stack} draws nocked (T52, issue #483), or empty where nothing is nocked:
     * upstream's {@code IAmmoUser#getAmmoToRender}, guarded by whether this tool has an
     * {@code ammoPosition} in this state at all -- an undrawn bow has none (#600), nor does a
     * crossbow being cranked, nor any melee tool ever.
     */
    private static ItemStack nockedAmmo(String tool, ItemStack stack, @Nullable LivingEntity entity, int stage) {
        if (ToolArt.ammoPosition(tool, stage) == null || !(stack.getItem() instanceof BowItem bow)) {
            return ItemStack.EMPTY;
        }
        return bow.ammoToRender(stack, entity);
    }

    /**
     * What vanilla's own {@code ItemColors} handler answers for {@code ammo}'s tint index -- the
     * potion's colour for a tipped arrow, {@code -1} (white) for a plain or spectral one, and
     * whatever a modded arrow registered for itself. Forced opaque, because unlike the renderer
     * (which takes alpha from elsewhere) a vertex colour with alpha 0 draws nothing (#8).
     */
    private static int ammoColor(ItemStack ammo, int tintIndex) {
        return ammo.isEmpty() ? -1
                : FastColor.ARGB32.opaque(Minecraft.getInstance().getItemColors().getColor(ammo, tintIndex));
    }

    /**
     * The ammo's quads moved into place: upstream's {@code TRSRBakedModel(ammoModel, pos, rot, 1f)},
     * whose transform Mantle applies about the item's centre rather than its corner -- without that
     * the ammo's {@code rot [0, 180, 0]} would swing it clean out of the model.
     *
     * <p>The tint <em>index</em> has to be dropped, which upstream had no need to do: Forgeweave
     * tints a tool's layers per material ({@code ForgeweaveItemColors#toolMaterialTint}) where
     * upstream stitched a sprite per material, and an arrow's own quads carry tint index 0 -- which
     * on the composed bow means "the first limb" -- so left alone they would come out limb-coloured.
     * Dropping it without resolving it first is what made every tipped arrow render as the plain
     * white one (#600), so {@code ammoColors} is asked what the index meant and the answer is baked
     * into the quad's vertex colours, which the renderer multiplies by an untinted quad's implicit
     * white. {@link CacheKey} carries that colour, so two potions do not share one composed model.
     */
    static List<BakedQuad> nockedQuads(List<BakedQuad> ammoQuads, float[] position, IntUnaryOperator ammoColors) {
        Transformation transformation = new Transformation(new Matrix4f()
                .translation(0.5f, 0.5f, 0.5f)
                .translate(position[0], position[1], position[2])
                .rotateXYZ((float) Math.toRadians(position[3]), (float) Math.toRadians(position[4]),
                        (float) Math.toRadians(position[5]))
                .translate(-0.5f, -0.5f, -0.5f));
        List<BakedQuad> placed = QuadTransformers.applying(transformation).process(ammoQuads);
        List<BakedQuad> baked = new ArrayList<>(placed.size());
        for (BakedQuad quad : placed) {
            if (quad.isTinted()) {
                QuadTransformers.applyingColor(ammoColors.applyAsInt(quad.getTintIndex())).processInPlace(quad);
            }
            baked.add(new BakedQuad(quad.getVertices(), -1, quad.getDirection(), quad.getSprite(),
                    quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return baked;
    }

    /**
     * The tool's own quads, one baked layer per overlay (untinted at -1, except fortification's at
     * {@code ForgeweaveItemColors#FORTIFICATION_TINT_INDEX} -- see {@link TintedOverlay}), then the
     * nocked ammo on top.
     */
    private static BakedModel compose(BakedModel base, List<TintedOverlay> overlays, @Nullable BakedModel ammo,
            ItemStack ammoStack, @Nullable float[] ammoPosition, boolean solid) {
        List<BakedQuad> own = base.getQuads(null, null, RandomSource.create(0L));
        List<BakedQuad> quads = new ArrayList<>(own);
        for (TintedOverlay overlay : overlays) {
            TextureAtlasSprite sprite = blockAtlasSprite(overlay.sprite());
            if (solid) {
                quads.addAll(surfaceQuads(own, sprite));
                continue;
            }
            // The part layers' own material tint must never bleed into an untinted (-1) overlay.
            List<BakedQuad> layer = UnbakedGeometryHelper.bakeElements(
                    UnbakedGeometryHelper.createUnbakedItemElements(overlay.tint(), sprite),
                    material -> sprite, OVERLAY_DEPTH_STATE);
            // Many marks reach the tool's outline, where their side faces lie in the tool's own.
            quads.addAll(overlay.mark() ? layer.stream().map(quad -> lifted(quad, EDGE_LIFT)).toList() : layer);
        }
        if (ammo != null && ammoPosition != null) {
            quads.addAll(nockedQuads(ammo.getQuads(null, null, RandomSource.create(0L)), ammoPosition,
                    tintIndex -> ammoColor(ammoStack, tintIndex)));
        }
        List<BakedQuad> composedQuads = List.copyOf(quads);
        return new BakedModelWrapper<>(base) {
            @Override
            public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
                return side == null ? composedQuads : super.getQuads(state, side, rand);
            }

            @Override
            public ItemOverrides getOverrides() {
                return ItemOverrides.EMPTY; // Already resolved; there is nothing further to resolve.
            }

            // BakedModelWrapper delegates these two to the *original* model object, which would drop
            // the overlay quads the moment the renderer follows the returned model.
            @Override
            public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
                super.applyTransform(context, poseStack, leftHand);
                return this;
            }

            @Override
            public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
                return List.of(this);
            }
        };
    }

    /** How far a mark floats over the shield's surface, in blocks. */
    private static final float SURFACE_LIFT = 0.002f;
    /** How far a mark on a flat tool stands out from the faces it shares with the tool, in blocks. */
    private static final float EDGE_LIFT = 0.0008f;

    /**
     * {@code sprite} painted on a solid model instead of laid over it as a flat layer, which would end
     * up inside the shield's rim and boss. Every face but the back ones is copied with the sprite in
     * place of its own texture, a hair further out. Faces that would show no pixel are left out.
     */
    static List<BakedQuad> surfaceQuads(List<BakedQuad> model, TextureAtlasSprite sprite) {
        List<BakedQuad> quads = new ArrayList<>();
        for (BakedQuad quad : model) {
            if (quad.getDirection() == Direction.NORTH) {
                continue;
            }
            BakedQuad painted = remapFinish(quad, sprite);
            if (!showsAPixel(painted, sprite)) {
                continue;
            }
            quads.add(lifted(painted, SURFACE_LIFT));
        }
        return quads;
    }

    /** {@code quad} moved {@code distance} blocks the way it faces, so it does not flicker against what it covers. */
    private static BakedQuad lifted(BakedQuad quad, float distance) {
        Vector3f offset = quad.getDirection().step().mul(distance);
        return QuadTransformers.applying(new Transformation(offset, null, null, null)).process(quad);
    }

    private static boolean showsAPixel(BakedQuad quad, TextureAtlasSprite sprite) {
        float minU = Float.MAX_VALUE;
        float minV = Float.MAX_VALUE;
        float maxU = -Float.MAX_VALUE;
        float maxV = -Float.MAX_VALUE;
        for (int vertex = 0; vertex < 4; vertex++) {
            int offset = vertex * IQuadTransformer.STRIDE + IQuadTransformer.UV0;
            float u = Float.intBitsToFloat(quad.getVertices()[offset]);
            float v = Float.intBitsToFloat(quad.getVertices()[offset + 1]);
            minU = Math.min(minU, u);
            maxU = Math.max(maxU, u);
            minV = Math.min(minV, v);
            maxV = Math.max(maxV, v);
        }
        int width = sprite.contents().width();
        int height = sprite.contents().height();
        // Rounded, because baking pulls a face's texture corners in by a fraction of a pixel.
        int left = Math.round((minU - sprite.getU0()) / (sprite.getU1() - sprite.getU0()) * width);
        int right = Math.round((maxU - sprite.getU0()) / (sprite.getU1() - sprite.getU0()) * width);
        int top = Math.round((minV - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) * height);
        int bottom = Math.round((maxV - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) * height);
        for (int y = Math.max(0, top); y < Math.min(height, bottom); y++) {
            for (int x = Math.max(0, left); x < Math.min(width, right); x++) {
                if (!sprite.contents().isTransparent(0, x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    static TextureAtlasSprite blockAtlasSprite(ResourceLocation sprite) {
        return Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS).getSprite(sprite);
    }

    private ModifierOverlayModels() {}
}
