package dev.gkissel.forgeweave.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Forgeweave's display preferences (docs/SCOPE.md M3.4-7 issue #276): upstream 1.12's {@code
 * clientside} config category, minus the options whose feature Forgeweave does not have. Each keeps
 * upstream's own default.
 *
 * <p>{@code temperatureCelsius} is gone (recorded deviation, issue #932): every displayed
 * temperature is now the same effective number the recipes use, with no unit toggle to display it
 * differently. See {@link dev.gkissel.forgeweave.client.TemperatureText}.
 *
 * <p>Registered as a {@code CLIENT}-type config ({@code Forgeweave#Forgeweave}), unlike the
 * gameplay {@link ForgeweaveConfig}: none of these change what the server does, so there is nothing
 * to sync and nothing that could desync -- they are per-player preferences about how the same
 * server state is drawn, and a {@code SERVER} config would wrongly let a server dictate them (and
 * would not even be loaded when the value is read in a main-menu creative search).
 *
 * <p>Because a {@code CLIENT} spec is never loaded on a dedicated server, these values must not be
 * read from any code path that runs there -- every read below sits behind a screen, a tooltip, or
 * the creative tab. That also means {@code runGameTestServer} cannot toggle them; their gates are
 * covered by unit tests that take the flag as a parameter instead (see the PR body).
 *
 * <p>The rule for changing a key in {@link ForgeweaveConfig}'s javadoc applies here too, but the
 * compat matrix never checks this file, because a dedicated server doesn't load it.
 */
public final class ForgeweaveClientConfig {
    public static final ModConfigSpec SPEC;

    /** Upstream {@code extraTooltips}: tools and parts show their detailed Shift tooltip. */
    public static final ModConfigSpec.BooleanValue EXTRA_TOOLTIPS;

    /**
     * Upstream {@code listAllPartMaterials}: the creative tab lists every material variant of every
     * tool part. With this off it lists one variant per part, which is upstream's own escape hatch
     * for how large that cartesian product gets.
     */
    public static final ModConfigSpec.BooleanValue LIST_ALL_PART_MATERIALS;

    /**
     * Upstream {@code listAllTables} (parity audit T75, issue #506): the creative tab lists a
     * retextured variant of the Stencil Table and Part Builder for every plank/log the crafting
     * station-table's own {@code RetexturedShapedRecipe} can key its {@code TEXTURE} component off
     * ({@code #minecraft:planks}, {@code #minecraft:logs} -- see {@code ForgeweaveRecipeProvider}).
     * With this off, only the plain (default-textured) block is listed, upstream's own escape hatch
     * for how large that variant list gets. The Crafting Station and Tool Station are unaffected:
     * upstream's own {@code getSubBlocks} never runs this expansion for either of them either (a
     * boring single entry for the Crafting Station, and the Tool Station's single {@code workbench}
     * ore-dict ingredient never had more than one match to begin with).
     */
    public static final ModConfigSpec.BooleanValue LIST_ALL_TABLE_VARIANTS;

    /**
     * Upstream {@code renderTableItems} (parity audit T75, issue #567 -- #506's leftover half): the
     * Crafting Station, Stencil Table, Part Builder and Tool Station draw whatever is sitting in
     * their input slots lying on their top, via {@link dev.gkissel.forgeweave.client.TableItemRenderer}.
     * With this off, a station renders bare no matter what it holds, upstream's own escape hatch for
     * players who find the extra geometry distracting or costly to render.
     */
    public static final ModConfigSpec.BooleanValue RENDER_TABLE_ITEMS;

    /**
     * Issue #723, Forgeweave's own (no upstream counterpart): which display block the three bows
     * are held with. {@link HeldBowPose#CLASSIC} is upstream 1.12's, {@link HeldBowPose#MODERN}
     * vanilla 1.21.1's; read once per frame by {@code ForgeweaveItemProperties#modernPose}, which
     * is how a change applies without a resource reload.
     */
    public static final ModConfigSpec.EnumValue<HeldBowPose> HELD_BOW_POSE;

    /**
     * Forgeweave's own (no upstream counterpart): whether the stations preview their result on
     * upstream 1.20's armor stand or on a copy of the player in their own skin. Read by
     * {@code StandPreview#open}, so a change applies the next time a station screen opens.
     */
    public static final ModConfigSpec.EnumValue<StationPreviewModel> STATION_PREVIEW_MODEL;

    /**
     * Issue #1112, Forgeweave's own (no upstream counterpart): whether a trait firing draws its
     * particle and plays its sound. Read only by
     * {@code dev.gkissel.forgeweave.trait.TraitFeedbackPayload}'s client-bound handler, which is why
     * the feedback rides a payload of ours rather than a vanilla particle broadcast -- a server has
     * no access to this value and a vanilla particle carries nothing a client could filter on. See
     * that class's javadoc.
     */
    public static final ModConfigSpec.BooleanValue TRAIT_FEEDBACK;

    /**
     * Forgeweave's own (no upstream counterpart): how much a player sees while a smeltery's walls take a
     * new tier. Read by {@code client.tierspread.MortarFlow} as each block changes, so it applies at once.
     */
    public static final ModConfigSpec.EnumValue<TierChangeAnimation> TIER_CHANGE_ANIMATION;

    /**
     * Forgeweave's own (no upstream counterpart): whether the mortar of a smeltery's blocks moves. Read by
     * {@code client.tierspread.IdleBricks} every tick, so it applies at once.
     */
    public static final ModConfigSpec.BooleanValue BRICK_ANIMATION;

    /**
     * Forgeweave's own (no upstream counterpart): whether the weapons that are thrown are drawn with an arm and
     * moves of their own ({@code client.throwing}). Read every frame. Off, they are held the way vanilla would.
     */
    public static final ModConfigSpec.BooleanValue THROW_ANIMATIONS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        EXTRA_TOOLTIPS = builder
                .comment("If true, tools and tool parts show additional info in their tooltips while Shift is held.")
                .define("extraTooltips", true);
        LIST_ALL_PART_MATERIALS = builder
                .comment("If true, all material variants of every tool part are listed in creative. Set to false to",
                        "list only the first material for each part.")
                .define("listAllPartMaterials", true);
        LIST_ALL_TABLE_VARIANTS = builder
                .comment("If true, a retextured variant of the Stencil Table and Part Builder is listed in creative",
                        "for every plank/log. Set to false to list only the default-textured block.")
                .define("listAllTables", true);
        RENDER_TABLE_ITEMS = builder
                .comment("If true, the Crafting Station, Stencil Table, Part Builder and Tool Station draw whatever",
                        "is in their input slots lying on their top. Set to false to render these stations bare.")
                .define("renderTableItems", true);
        HELD_BOW_POSE = builder
                .comment("How the shortbow, longbow and crossbow are held, in every draw state. CLASSIC is",
                        "the original 1.12-era pose; MODERN is vanilla 1.21.1's own bow/crossbow pose.")
                .defineEnum("heldBowPose", HeldBowPose.DEFAULT);
        STATION_PREVIEW_MODEL = builder
                .comment("What the Tool Station, Tool Forge and Modifier Worktable preview their result on.",
                        "ARMOR_STAND is an armor stand; PLAYER is your own character, in your skin.")
                .defineEnum("stationPreviewModel", StationPreviewModel.DEFAULT);
        TRAIT_FEEDBACK = builder
                .comment("If true, a trait firing draws a small particle and plays a quiet sound. Set to false to",
                        "see and hear nothing when a trait fires.")
                .define("traitFeedback", true);
        TIER_CHANGE_ANIMATION = builder
                .comment("What you see and hear while a smeltery's walls change to a new tier. FULL runs molten metal through the joints;",
                        "REDUCED fades each block to its new look, with no glow, sparks or sound;",
                        "OFF changes each block at once.")
                .defineEnum("tierChangeAnimation", TierChangeAnimation.DEFAULT);
        BRICK_ANIMATION = builder
                .comment("If true, the mortar of a smeltery's blocks glows and shimmers slowly, each tier in its own way.",
                        "Set to false for still blocks.")
                .define("brickAnimation", true);
        THROW_ANIMATIONS = builder
                .comment("If true, the trident, kunai, francisca and shuriken have animations of their own, and first person",
                        "shows the arm that holds them. Set to false to hold them the way vanilla would.")
                .define("throwAnimations", true);

        SPEC = builder.build();
    }

    private ForgeweaveClientConfig() {}
}
