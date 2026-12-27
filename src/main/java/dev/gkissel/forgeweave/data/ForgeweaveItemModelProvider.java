package dev.gkissel.forgeweave.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.ItemModelOutput;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.data.models.model.ModelInstance;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.data.models.model.TextureSlot;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.RangeSelectItemModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;

import net.neoforged.neoforge.client.model.generators.template.ExtendedModelTemplateBuilder;
import net.neoforged.neoforge.client.model.item.DynamicFluidContainerModel;
import net.neoforged.neoforge.registries.DeferredItem;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.client.ForgeweaveItemProperties;
import dev.gkissel.forgeweave.client.model.PartItemModel;
import dev.gkissel.forgeweave.client.model.ToolItemModel;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.BlueprintItem;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.material.MaterialForm;
import dev.gkissel.forgeweave.material.MaterialForms;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.tool.ToolArt;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.trackb.TrackBAlloy;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * Item models for every Forgeweave item (docs/adr/0002): a plain {@code minecraft:item/generated}
 * model per item, except the assembled tools, which parent {@code minecraft:item/handheld} for their
 * held-render transforms (issue #217 -- see {@link #TOOL_MODEL_PARENT}).
 *
 * <p>Part patterns (issue #43) are single-layer now: each is a committed static composite PNG under
 * {@code textures/derived/item/pattern_<part>.png} (the part's silhouette darkened onto the pattern
 * base -- see {@code scripts/generate_pattern_textures.py} and NOTICE.md), replacing the old
 * two-layer "pattern base + faint greyscale overlay" look. The blank pattern has no part to etch, so
 * it stays the plain base texture.
 *
 * <p>Tools (issue #10, reworked by issue #43) use dedicated per-tool layer art positioned for the
 * assembled item -- {@code <root>/tools/<tool>_{handle,head,binding}.png}, the root being whichever
 * of {@code textures/derived/} or {@code textures/} {@code ToolArt#layer} picks -- rather than
 * the standalone part sprites (those are centered for a loose inventory item, not an assembled
 * tool). Layer order matches upstream 1.12's own tool models ({@code models/item/tools/*.tcon.json}:
 * layer0 = handle, layer1 = head, layer2 = binding); {@code ForgeweaveItemColors#toolMaterialTint}'s
 * tintIndex-to-material mapping matches this order, not {@code ToolMaterials}'s field order.
 *
 * <p>26.1 also needs a client item ({@code items/<item>.json}) per item, written here beside each
 * model: {@code forgeweave:tool} for the tools, {@code forgeweave:part} for the parts, NeoForge's
 * {@code neoforge:fluid_container} for the buckets, and a plain model reference for the rest. Not a
 * data provider of its own: {@link ForgeweaveBlockStateProvider} is the one 26.1 {@code
 * ModelProvider} and runs this half, since that provider checks every item has a client item.
 */
public final class ForgeweaveItemModelProvider {
    /** {@code ForgeweaveItems#BLUE_SLIME_SPAWN_EGG}'s two 1.21.1 egg colours (#451), the template's layer0 and layer1. */
    private static final int BLUE_SLIME_EGG_BACKGROUND = 0x47eff5;
    private static final int BLUE_SLIME_EGG_HIGHLIGHT = 0xacfff4;

    private final ItemModelOutput items;
    private final BiConsumer<Identifier, ModelInstance> models;

    ForgeweaveItemModelProvider(ItemModelGenerators generators) {
        this.items = generators.itemModelOutput;
        this.models = generators.modelOutput;
    }

    /** Every non-block item's models and client item; {@code ForgeweaveBlockStateProvider} runs this. */
    void registerModels() {
        // The guide book (issue #273), art derived from upstream 1.12's items/book.png (NOTICE.md).
        singleLayerModel(ForgeweaveItems.GUIDE_BOOK, derivedItem("guide_book"));
        blueprint();
        // The Dusk Cage (issue #886): original art, no upstream equivalent to derive from -- a
        // procedural sprite under the standard item texture folder, scripts/generate_dusk_cage_texture.py.
        singleLayerModel(ForgeweaveItems.DUSK_CAGE, itemTexture("dusk_cage"));
        singleLayerModel(ForgeweaveItems.PATTERN_BLANK, derivedItem("pattern"));
        singleLayerModel(ForgeweaveItems.PATTERN_PICKAXE_HEAD, derivedItem("pattern_pickaxe_head"));
        singleLayerModel(ForgeweaveItems.PATTERN_SHOVEL_HEAD, derivedItem("pattern_shovel_head"));
        singleLayerModel(ForgeweaveItems.PATTERN_AXE_HEAD, derivedItem("pattern_axe_head"));
        singleLayerModel(ForgeweaveItems.PATTERN_TOOL_BINDING, derivedItem("pattern_tool_binding"));
        singleLayerModel(ForgeweaveItems.PATTERN_TOOL_HANDLE, derivedItem("pattern_tool_handle"));

        singleLayerModel(ForgeweaveItems.PART_PICKAXE_HEAD, derivedItem("pickaxe_head"));
        singleLayerModel(ForgeweaveItems.PART_SHOVEL_HEAD, derivedItem("shovel_head"));
        singleLayerModel(ForgeweaveItems.PART_AXE_HEAD, derivedItem("axe_head"));
        singleLayerModel(ForgeweaveItems.PART_TOOL_BINDING, derivedItem("tool_binding"));
        singleLayerModel(ForgeweaveItems.PART_TOOL_HANDLE, derivedItem("tool_handle"));
        singleLayerModel(ForgeweaveItems.SHARD, derivedItem("shard"));

        // The Wooden Hopper (docs/SCOPE.md M5, issue #822): a flat derived sprite, matching both
        // vanilla's own hopper item and upstream 1.12's items/wooden_hopper.png (NOTICE.md), not the
        // 3D block model -- see ForgeweaveBlockStateProvider's own wooden hopper block models.
        singleLayerModel(ForgeweaveItems.WOODEN_HOPPER, derivedItem("wooden_hopper"));
        // The small gadgets: upstream's item models are flat sprites of the block texture, and the
        // stone rod a handheld one (NOTICE.md). The punji sticks use their block model.
        singleLayerModel(ForgeweaveItems.STONE_TORCH, modLoc("derived/block/stone_torch"));
        singleLayerModel(ForgeweaveItems.STONE_LADDER, modLoc("derived/block/stone_ladder"));
        singleLayerModel(ForgeweaveItems.WOODEN_RAIL, modLoc("derived/block/wooden_rail"));
        items.accept(ForgeweaveItems.STONE_STICK.get(), ItemModelUtils.plainModel(layerModel(
                ForgeweaveItems.STONE_STICK.getId().getPath(), "item/handheld", List.of(derivedItem("stone_stick")), null)));

        // M3 tool parts + patterns (docs/SCOPE.md M3 issue #151). All patterns are composited PNGs
        // (scripts/generate_pattern_textures.py, same algorithm as the five above). Every part's base
        // texture is a straight upstream port under derived/item/ (issue #198: vein_hammer_head,
        // curved_blade and katana_blade used to be freshly-authored exceptions living under the plain
        // item/ folder; scripts/derive_m3_weapon_art.py replaced all three with derived art).
        singleLayerModel(ForgeweaveItems.PATTERN_SWORD_BLADE, derivedItem("pattern_sword_blade"));
        singleLayerModel(ForgeweaveItems.PATTERN_WIDE_GUARD, derivedItem("pattern_wide_guard"));
        singleLayerModel(ForgeweaveItems.PATTERN_HAND_GUARD, derivedItem("pattern_hand_guard"));
        singleLayerModel(ForgeweaveItems.PATTERN_CROSS_GUARD, derivedItem("pattern_cross_guard"));
        singleLayerModel(ForgeweaveItems.PATTERN_SIGN_PLATE, derivedItem("pattern_sign_plate"));
        singleLayerModel(ForgeweaveItems.PATTERN_PAN, derivedItem("pattern_pan"));
        singleLayerModel(ForgeweaveItems.PATTERN_KNIFE_BLADE, derivedItem("pattern_knife_blade"));
        singleLayerModel(ForgeweaveItems.PATTERN_LARGE_SWORD_BLADE, derivedItem("pattern_large_sword_blade"));
        singleLayerModel(ForgeweaveItems.PATTERN_TOUGH_TOOL_ROD, derivedItem("pattern_tough_tool_rod"));
        singleLayerModel(ForgeweaveItems.PATTERN_TOUGH_BINDING, derivedItem("pattern_tough_binding"));
        singleLayerModel(ForgeweaveItems.PATTERN_LARGE_PLATE, derivedItem("pattern_large_plate"));
        singleLayerModel(ForgeweaveItems.PATTERN_HAMMER_HEAD, derivedItem("pattern_hammer_head"));
        singleLayerModel(ForgeweaveItems.PATTERN_EXCAVATOR_HEAD, derivedItem("pattern_excavator_head"));
        singleLayerModel(ForgeweaveItems.PATTERN_SCYTHE_HEAD, derivedItem("pattern_scythe_head"));
        singleLayerModel(ForgeweaveItems.PATTERN_KAMA_HEAD, derivedItem("pattern_kama_head"));
        singleLayerModel(ForgeweaveItems.PATTERN_BROAD_AXE_HEAD, derivedItem("pattern_broad_axe_head"));
        singleLayerModel(ForgeweaveItems.PATTERN_VEIN_HAMMER_HEAD, derivedItem("pattern_vein_hammer_head"));
        singleLayerModel(ForgeweaveItems.PATTERN_WAR_MACE_HEAD, derivedItem("pattern_war_mace_head"));
        singleLayerModel(ForgeweaveItems.PATTERN_CURVED_BLADE, derivedItem("pattern_curved_blade"));
        singleLayerModel(ForgeweaveItems.PATTERN_KATANA_BLADE, derivedItem("pattern_katana_blade"));
        singleLayerModel(ForgeweaveItems.PATTERN_GLAIVE_BLADE, derivedItem("pattern_glaive_blade"));
        singleLayerModel(ForgeweaveItems.PATTERN_BOW_LIMB, derivedItem("pattern_bow_limb"));
        singleLayerModel(ForgeweaveItems.PATTERN_BOW_STRING, derivedItem("pattern_bow_string"));
        singleLayerModel(ForgeweaveItems.PATTERN_ARROW_HEAD, derivedItem("pattern_arrow_head"));
        singleLayerModel(ForgeweaveItems.PATTERN_ARROW_SHAFT, derivedItem("pattern_arrow_shaft"));
        singleLayerModel(ForgeweaveItems.PATTERN_FLETCHING, derivedItem("pattern_fletching"));
        singleLayerModel(ForgeweaveItems.PATTERN_PLATING_HELMET, derivedItem("pattern_plating_helmet")); // #677
        singleLayerModel(ForgeweaveItems.PATTERN_PLATING_CHESTPLATE, derivedItem("pattern_plating_chestplate"));
        singleLayerModel(ForgeweaveItems.PATTERN_PLATING_LEGGINGS, derivedItem("pattern_plating_leggings"));
        singleLayerModel(ForgeweaveItems.PATTERN_PLATING_BOOTS, derivedItem("pattern_plating_boots"));
        singleLayerModel(ForgeweaveItems.PATTERN_MAILLE, derivedItem("pattern_maille"));
        singleLayerModel(ForgeweaveItems.PATTERN_SHARPENING_KIT, derivedItem("pattern_sharpening_kit"));
        singleLayerModel(ForgeweaveItems.PATTERN_SHARD, derivedItem("pattern_shard"));

        singleLayerModel(ForgeweaveItems.PART_SWORD_BLADE, derivedItem("sword_blade"));
        singleLayerModel(ForgeweaveItems.PART_WIDE_GUARD, derivedItem("wide_guard"));
        singleLayerModel(ForgeweaveItems.PART_HAND_GUARD, derivedItem("hand_guard"));
        singleLayerModel(ForgeweaveItems.PART_CROSS_GUARD, derivedItem("cross_guard"));
        singleLayerModel(ForgeweaveItems.PART_SIGN_PLATE, derivedItem("sign_plate"));
        singleLayerModel(ForgeweaveItems.PART_PAN, derivedItem("pan"));
        singleLayerModel(ForgeweaveItems.PART_KNIFE_BLADE, derivedItem("knife_blade"));
        singleLayerModel(ForgeweaveItems.PART_LARGE_SWORD_BLADE, derivedItem("large_sword_blade"));
        singleLayerModel(ForgeweaveItems.PART_TOUGH_TOOL_ROD, derivedItem("tough_tool_rod"));
        singleLayerModel(ForgeweaveItems.PART_TOUGH_BINDING, derivedItem("tough_binding"));
        singleLayerModel(ForgeweaveItems.PART_LARGE_PLATE, derivedItem("large_plate"));
        singleLayerModel(ForgeweaveItems.PART_HAMMER_HEAD, derivedItem("hammer_head"));
        singleLayerModel(ForgeweaveItems.PART_EXCAVATOR_HEAD, derivedItem("excavator_head"));
        singleLayerModel(ForgeweaveItems.PART_SCYTHE_HEAD, derivedItem("scythe_head"));
        singleLayerModel(ForgeweaveItems.PART_KAMA_HEAD, derivedItem("kama_head"));
        singleLayerModel(ForgeweaveItems.PART_BROAD_AXE_HEAD, derivedItem("broad_axe_head"));
        // #161: derived from the clone's hammer head with a minimal reshape (issue #198's decision:
        // no freshly-authored art -- scripts/derive_warmace_art.py, NOTICE.md).
        singleLayerModel(ForgeweaveItems.PART_WAR_MACE_HEAD, derivedItem("war_mace_head"));
        // #198: vein_hammer_head, curved_blade and katana_blade all used to be freshly-authored
        // exceptions living under the plain item/ folder (no upstream counterpart was found for any
        // of the three). scripts/derive_m3_weapon_art.py replaced them: vein_hammer_head reuses the
        // already-derived tool-layer pixels (NOTICE.md), and curved_blade is 1.12's own cutlass
        // blade -- #279 found the curved shape #198 thought was missing, in the art of a tool
        // upstream never registered (the battleaxe's situation exactly).
        singleLayerModel(ForgeweaveItems.PART_VEIN_HAMMER_HEAD, derivedItem("vein_hammer_head"));
        // #375: curved_blade is Spartan Weaponry's saber blade now, not 1.12's cutlass blade.
        // Spartan Weaponry ships no scimitar (verified across every branch of the repository), so
        // the maintainer decision on #375 signs off on the saber -- its only curved single-edged
        // sword -- as the donor explicitly, rather than substituting one silently.
        singleLayerModel(ForgeweaveItems.PART_CURVED_BLADE, derivedItem("curved_blade"));
        // #375: the katana blade is derived art again, and back under derived/item/ with a
        // NOTICE.md row. Neither Tinkers' clone has a katana shape -- #198's stand-in (the large
        // sword blade, copied unchanged) failed playtest 0.3.2 for wearing the cleaver's
        // silhouette, and #279 authored one from scratch instead -- so the maintainer decision on
        // #375 sourced it from a third mod, Spartan Weaponry, under Apache-2.0 rather than MIT
        // (licenses/APACHE-2.0-SpartanWeaponry.txt, scripts/derive_spartan_blade_art.py). The
        // katana's guard and grip layers stay authored; ToolArt#ORIGINAL_ART routes per layer now.
        singleLayerModel(ForgeweaveItems.PART_KATANA_BLADE, derivedItem("katana_blade"));
        // #1261: original art, so under textures/item/ rather than derived/item/.
        singleLayerModel(ForgeweaveItems.PART_GLAIVE_BLADE, itemTexture("glaive_blade"));
        // #393: both bow parts are straight upstream copies (NOTICE.md). The limb is upstream's own
        // shortbow limb sprite -- bow_limb.tmat.json names items/shortbow/limb_bottom as its layer0,
        // since upstream draws the part item from the assembled bow's bottom limb rather than
        // shipping a separate part sprite for it.
        singleLayerModel(ForgeweaveItems.PART_BOW_LIMB, derivedItem("bow_limb"));
        singleLayerModel(ForgeweaveItems.PART_BOW_STRING, derivedItem("bow_string"));
        // #626: all three arrow parts are straight upstream copies (NOTICE.md). The shaft's sprite
        // is upstream's items/arrow/shaft.png -- arrow_shaft.tmat.json names it as its layer0, the
        // same assembled-tool-layer reuse the bow limb's model does -- while the head and fletching
        // have dedicated items/parts/ sprites.
        singleLayerModel(ForgeweaveItems.PART_ARROW_HEAD, derivedItem("arrow_head"));
        singleLayerModel(ForgeweaveItems.PART_ARROW_SHAFT, derivedItem("arrow_shaft"));
        singleLayerModel(ForgeweaveItems.PART_FLETCHING, derivedItem("fletching"));
        // #677: the 1.20 clone's grayscale plating/maille part sprites (scripts/derive_armor_part_art.py,
        // NOTICE.md), tinted per material like every other PartItem.
        singleLayerModel(ForgeweaveItems.PART_PLATING_HELMET, derivedItem("plating_helmet"));
        singleLayerModel(ForgeweaveItems.PART_PLATING_CHESTPLATE, derivedItem("plating_chestplate"));
        singleLayerModel(ForgeweaveItems.PART_PLATING_LEGGINGS, derivedItem("plating_leggings"));
        singleLayerModel(ForgeweaveItems.PART_PLATING_BOOTS, derivedItem("plating_boots"));
        singleLayerModel(ForgeweaveItems.PART_MAILLE, derivedItem("maille"));
        // #271: the sharpening kit's own art, copied straight from the clone (NOTICE.md). Tinted per
        // material by ForgeweaveItemColors like every other PartItem, which is why only the grey base
        // is ported and not upstream's three per-material overrides beside it.
        singleLayerModel(ForgeweaveItems.PART_SHARPENING_KIT, derivedItem("sharpening_kit"));

        // Seared brick (docs/SCOPE.md M2 issue #93). Grout is a block now (issue #129); its item
        // model is the standard block-item parent generated by ForgeweaveBlockStateProvider's
        // cubeAllBlock, not a flat single-layer model like this one.
        singleLayerModel(ForgeweaveItems.SEARED_BRICK, derivedItem("seared_brick"));

        // #502 (T71 parity audit): mud brick, upstream's other "materials" meta item (NOTICE.md).
        // Mud brick block's item model is the standard block-item parent generated by
        // ForgeweaveBlockStateProvider's cubeAllBlock, same as grout/graveyard soil above it.
        singleLayerModel(ForgeweaveItems.MUD_BRICK, derivedItem("mud_brick"));

        // #100/#140 -- casting (docs/SCOPE.md M2 issue #100; art fix issue #140). The ingot and nugget
        // casts have their own upstream sprite. The five part casts are pre-composited, single-layer
        // PNGs (scripts/generate_cast_textures.py): the blank cast base with a transparent hole
        // punched in the part's silhouette and a darkened bevel rim around it, matching upstream's
        // gold-cast-with-a-mold-cavity look (upstream instead composites this at texture-stitch time
        // via CustomTextureCreator/CastTexture -- see NOTICE.md). Neither the base nor the part shape
        // is tinted: a cast has no material.
        singleLayerModel(ForgeweaveItems.CAST_INGOT, derivedItem("cast_ingot"));
        singleLayerModel(ForgeweaveItems.CAST_NUGGET, derivedItem("cast_nugget"));
        // #272 -- the other two upstream CastCustom metas ported the same way (own upstream sprite).
        singleLayerModel(ForgeweaveItems.CAST_GEM, derivedItem("cast_gem"));
        singleLayerModel(ForgeweaveItems.CAST_PLATE, derivedItem("cast_plate"));
        singleLayerModel(ForgeweaveItems.CAST_GEAR, derivedItem("cast_gear"));
        singleLayerModel(ForgeweaveItems.CAST_PICKAXE_HEAD, derivedItem("cast_pickaxe_head"));
        singleLayerModel(ForgeweaveItems.CAST_SHOVEL_HEAD, derivedItem("cast_shovel_head"));
        singleLayerModel(ForgeweaveItems.CAST_AXE_HEAD, derivedItem("cast_axe_head"));
        singleLayerModel(ForgeweaveItems.CAST_TOOL_BINDING, derivedItem("cast_tool_binding"));
        singleLayerModel(ForgeweaveItems.CAST_TOOL_HANDLE, derivedItem("cast_tool_handle"));

        // #222 -- the M3 roster's own casts, same composited-PNG treatment as the five above
        // (scripts/generate_cast_textures.py, extended; NOTICE.md).
        singleLayerModel(ForgeweaveItems.CAST_SWORD_BLADE, derivedItem("cast_sword_blade"));
        singleLayerModel(ForgeweaveItems.CAST_WIDE_GUARD, derivedItem("cast_wide_guard"));
        singleLayerModel(ForgeweaveItems.CAST_HAND_GUARD, derivedItem("cast_hand_guard"));
        singleLayerModel(ForgeweaveItems.CAST_CROSS_GUARD, derivedItem("cast_cross_guard"));
        singleLayerModel(ForgeweaveItems.CAST_SIGN_PLATE, derivedItem("cast_sign_plate"));
        singleLayerModel(ForgeweaveItems.CAST_PAN, derivedItem("cast_pan"));
        singleLayerModel(ForgeweaveItems.CAST_KNIFE_BLADE, derivedItem("cast_knife_blade"));
        singleLayerModel(ForgeweaveItems.CAST_LARGE_SWORD_BLADE, derivedItem("cast_large_sword_blade"));
        singleLayerModel(ForgeweaveItems.CAST_TOUGH_TOOL_ROD, derivedItem("cast_tough_tool_rod"));
        singleLayerModel(ForgeweaveItems.CAST_TOUGH_BINDING, derivedItem("cast_tough_binding"));
        singleLayerModel(ForgeweaveItems.CAST_LARGE_PLATE, derivedItem("cast_large_plate"));
        singleLayerModel(ForgeweaveItems.CAST_HAMMER_HEAD, derivedItem("cast_hammer_head"));
        singleLayerModel(ForgeweaveItems.CAST_EXCAVATOR_HEAD, derivedItem("cast_excavator_head"));
        singleLayerModel(ForgeweaveItems.CAST_SCYTHE_HEAD, derivedItem("cast_scythe_head"));
        singleLayerModel(ForgeweaveItems.CAST_KAMA_HEAD, derivedItem("cast_kama_head"));
        singleLayerModel(ForgeweaveItems.CAST_BROAD_AXE_HEAD, derivedItem("cast_broad_axe_head"));
        singleLayerModel(ForgeweaveItems.CAST_VEIN_HAMMER_HEAD, derivedItem("cast_vein_hammer_head"));
        singleLayerModel(ForgeweaveItems.CAST_WAR_MACE_HEAD, derivedItem("cast_war_mace_head"));
        singleLayerModel(ForgeweaveItems.CAST_CURVED_BLADE, derivedItem("cast_curved_blade"));
        singleLayerModel(ForgeweaveItems.CAST_KATANA_BLADE, derivedItem("cast_katana_blade"));
        singleLayerModel(ForgeweaveItems.CAST_GLAIVE_BLADE, derivedItem("cast_glaive_blade"));
        singleLayerModel(ForgeweaveItems.CAST_BOW_LIMB, derivedItem("cast_bow_limb"));
        singleLayerModel(ForgeweaveItems.CAST_ARROW_HEAD, derivedItem("cast_arrow_head")); // #626
        singleLayerModel(ForgeweaveItems.CAST_PLATING_HELMET, derivedItem("cast_plating_helmet")); // #677
        singleLayerModel(ForgeweaveItems.CAST_PLATING_CHESTPLATE, derivedItem("cast_plating_chestplate"));
        singleLayerModel(ForgeweaveItems.CAST_PLATING_LEGGINGS, derivedItem("cast_plating_leggings"));
        singleLayerModel(ForgeweaveItems.CAST_PLATING_BOOTS, derivedItem("cast_plating_boots"));
        singleLayerModel(ForgeweaveItems.CAST_MAILLE, derivedItem("cast_maille"));
        singleLayerModel(ForgeweaveItems.CAST_SHARPENING_KIT, derivedItem("cast_sharpening_kit"));
        // #471/T40
        singleLayerModel(ForgeweaveItems.CAST_SHARD, derivedItem("cast_shard"));

        // #292 -- one clay counterpart per cast above, the same single-layer model against the
        // mauve-tinted copy of that cast's sprite (scripts/generate_clay_cast_textures.py; upstream
        // instead re-bakes the gold model with a colour multiplier at load time, NOTICE.md).
        ForgeweaveItems.CLAY_CASTS.forEach((cast, clay) -> singleLayerModel(clay, derivedItem("clay_" + cast)));

        // Every assemblable tool, straight off the station's own table: one model layer per part, so a
        // two-part M3 weapon gets two layers and a three-part one gets three, and no tool can be
        // registered without a model or vice versa. #1066 narrowed the walk to ToolAssemblyRecipes'
        // built-in half -- a tool another mod registered ships its own art in its own namespace
        // (ToolArt#layerTexture), and generating a Forgeweave model for it would claim art Forgeweave
        // has no business owning.
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.BUILT_IN) {
            // #679: a plate armor piece is the same maille-behind-plating layer stack (ToolArt#layers)
            // with the same broken-plating override, over the flat item/generated -- it is worn, not held.
            String parent = entry.constants().category() == ToolConstants.Category.ARMOR ? "item/generated"
                    : entry.constants() == ToolConstants.SHIELD ? SHIELD_MODEL_PARENT
                    : TOOL_MODEL_PARENT;
            toolModel(entry.tool(), entry.constants().id(), ToolArt.layers(entry.constants().parts()), parent);
        }

        // The M3 station tools (issue #156) come out of that same loop; their textures are upstream
        // tools/tools/{Mattock,Kama}.java's own (NOTICE.md), with layer0/1/2 matching each tool's
        // .tcon.json exactly -- the mattock's "binding" layer is its back.png (the shovel side drawn
        // behind the axe head, it has no binding part at all), and the kama's handle layer reuses the
        // pickaxe's handle texture, upstream's own choice (kama.tcon.json has no kama/handle.png).

        // #159's two come out of the same loop as well. The battleaxe's four layers are upstream's
        // own handle/backhead/fronthead/binding (scripts/generate_battleaxe_head.py -- NOTICE.md).
        // The scimitar's three used to be freshly authored under textures/tools/; issue #198 replaced
        // them with derived art under textures/derived/tools/ (scripts/derive_m3_weapon_art.py,
        // NOTICE.md) -- same for the dagger's two, and #375 re-sourced the scimitar's head layer
        // again, to Spartan Weaponry's saber blade. The katana's three went the other way at #279 --
        // back to freshly authored under textures/tools/ -- and #375 split them: its head layer is
        // derived from Spartan Weaponry now, its binding and handle stay authored. That split is why
        // ToolArt#ORIGINAL_ART is keyed by "<tool>_<layer>" rather than by tool.

        // #157's five large harvest tools come out of the same loop. Their layer names are the
        // role-derived ones ToolArt#layers produces, mapped from upstream's own layerN-draws-partN
        // convention: the hammer's back/front plates are its second and third HEAD slots, the
        // scythe's "accessory" is its second HANDLE. NOTICE.md carries a row per file.

        // Modifier reagents (docs/SCOPE.md M2 issue #107), each a straight upstream texture port
        // (NOTICE.md): moss.png, mending_moss.png, reinforcement.png, silky_cloth.png, silky_jewel.png
        // and -- for the extra-slot item -- skull_char_gold.png, which is what upstream's own
        // materials.json blockstate points the creative_modifier variant at.
        singleLayerModel(ForgeweaveItems.MOSS, derivedItem("moss"));
        singleLayerModel(ForgeweaveItems.MENDING_MOSS, derivedItem("mending_moss"));
        singleLayerModel(ForgeweaveItems.REINFORCED_PLATE, derivedItem("reinforced_plate"));
        singleLayerModel(ForgeweaveItems.SILKY_CLOTH, derivedItem("silky_cloth"));
        singleLayerModel(ForgeweaveItems.SILKY_JEWEL, derivedItem("silky_jewel"));
        singleLayerModel(ForgeweaveItems.EXTRA_MODIFIER, derivedItem("extra_modifier"));
        // #429 -- necrotic bone, the same straight upstream port (materials/necrotic_bone.png).
        singleLayerModel(ForgeweaveItems.NECROTIC_BONE, derivedItem("necrotic_bone"));

        // #438 -- the two expanders, straight upstream texture ports like the six above
        // (materials/expander_w.png, materials/expander_h.png; NOTICE.md).
        singleLayerModel(ForgeweaveItems.EXPANDER_W, derivedItem("expander_w"));
        singleLayerModel(ForgeweaveItems.EXPANDER_H, derivedItem("expander_h"));

        // #103 -- metal materials (docs/SCOPE.md M2 issue #103). Cobalt/ardite/manyullyn ingots and
        // nuggets are straight upstream texture ports (NOTICE.md); rose gold's are a recoloured
        // derivation of upstream's manyullyn art (NOTICE.md, no 1.12 counterpart otherwise). Raw
        // cobalt/ardite have no upstream art to derive from (1.12 predates raw ores), so per issue
        // #140 they are vanilla recolors instead (raw_gold/netherite_scrap, NOTICE.md). Manyullyn and
        // rose gold are alloys made only in the smeltery, so they have no raw form (issue #911).
        // All four live under the standard item texture folder either way.
        singleLayerModel(ForgeweaveItems.INGOT_COBALT, derivedItem("cobalt_ingot"));
        singleLayerModel(ForgeweaveItems.NUGGET_COBALT, derivedItem("cobalt_nugget"));
        singleLayerModel(ForgeweaveItems.RAW_COBALT, itemTexture("raw_cobalt"));
        singleLayerModel(ForgeweaveItems.INGOT_ARDITE, derivedItem("ardite_ingot"));
        singleLayerModel(ForgeweaveItems.NUGGET_ARDITE, derivedItem("ardite_nugget"));
        singleLayerModel(ForgeweaveItems.RAW_ARDITE, itemTexture("raw_ardite"));
        singleLayerModel(ForgeweaveItems.NAHUATL_BOARD, itemTexture("nahuatl_board")); // #727
        // #903 -- brimspar's crystal, vanilla-derived art under the standard item texture folder
        // (scripts/generate_track_b_ore_textures.py). Its ore block item model comes from
        // ForgeweaveBlockStateProvider's cubeAllBlockOriginal, same as every other block item.
        singleLayerModel(ForgeweaveItems.BRIMSPAR_CRYSTAL, itemTexture("brimspar_crystal"));

        // #839 -- Track B's ore family (M6 epic #824): ingot/nugget/raw item icons, all original,
        // procedurally-generated art under the standard item texture folder (not derived/) --
        // scripts/generate_track_b_ore_textures.py. Ore/storage/raw-block item models come from
        // ForgeweaveBlockStateProvider's simpleBlockWithItem instead, same as every other block item.
        for (TrackBOre ore : TrackBOre.ALL) {
            singleLayerModel(ForgeweaveItems.trackBIngot(ore.id()), itemTexture(ore.ingotId()));
            singleLayerModel(ForgeweaveItems.trackBNugget(ore.id()), itemTexture(ore.nuggetId()));
            // #929 -- fulmenite has no raw item (TrackBOre#dropsCrystal); its crystal takes the raw
            // item's place, same standard-item-texture-folder treatment as brimspar's crystal above.
            if (ore.dropsCrystal()) {
                singleLayerModel(ForgeweaveItems.trackBCrystal(ore.id()), itemTexture(ore.crystalItemId()));
            } else {
                singleLayerModel(ForgeweaveItems.trackBRawItem(ore.id()), itemTexture(ore.rawItemId()));
            }
        }

        // #840 -- Track B's 18 alloy tool materials' ingot/nugget icons, same original,
        // procedurally-generated art (scripts/generate_track_b_alloy_textures.py). Block item models
        // come from ForgeweaveBlockStateProvider's cubeAllBlockOriginal instead, same as the ore family.
        for (TrackBAlloy alloy : TrackBAlloy.ALL) {
            singleLayerModel(ForgeweaveItems.trackBAlloyIngot(alloy.id()), itemTexture(alloy.ingotId()));
            singleLayerModel(ForgeweaveItems.trackBAlloyNugget(alloy.id()), itemTexture(alloy.nuggetId()));
        }
        // #992 -- the material forms D-M8-6 adds (dust ladder plus the plate family), one generated
        // sprite per material and form under the standard item texture folder
        // (scripts/generate_material_forms.py, vanilla-donor recolors like the two families above).
        for (MaterialForms.FormedMaterial material : MaterialForms.ALL) {
            for (MaterialForm form : material.forms()) {
                String id = form.itemId(material.id());
                singleLayerModel(ForgeweaveItems.materialForm(material.id(), form), itemTexture(id));
            }
        }

        // #946 -- the fusion catalyst, original art from scripts/generate_weldheart_texture.py.
        singleLayerModel(ForgeweaveItems.WELDHEART, itemTexture("weldheart"));
        singleLayerModel(ForgeweaveItems.INGOT_MANYULLYN, derivedItem("manyullyn_ingot"));
        singleLayerModel(ForgeweaveItems.NUGGET_MANYULLYN, derivedItem("manyullyn_nugget"));
        singleLayerModel(ForgeweaveItems.INGOT_ROSE_GOLD, derivedItem("rose_gold_ingot"));
        singleLayerModel(ForgeweaveItems.NUGGET_ROSE_GOLD, derivedItem("rose_gold_nugget"));
        // #234 -- steel (M3.2), recolor-of-manyullyn derivations like rose gold's (NOTICE.md).
        singleLayerModel(ForgeweaveItems.INGOT_STEEL, derivedItem("steel_ingot"));
        singleLayerModel(ForgeweaveItems.NUGGET_STEEL, derivedItem("steel_nugget"));

        // #843 (closes #180) -- queen's slime and hepatizon (the 1.20-branch material gap): same
        // recolor-of-manyullyn treatment as rose gold/steel above (scripts/recolor_raw_ore.py, no
        // upstream art to derive since neither material has 1.12-generation art).
        singleLayerModel(ForgeweaveItems.INGOT_QUEENS_SLIME, derivedItem("queens_slime_ingot"));
        singleLayerModel(ForgeweaveItems.NUGGET_QUEENS_SLIME, derivedItem("queens_slime_nugget"));
        singleLayerModel(ForgeweaveItems.INGOT_HEPATIZON, derivedItem("hepatizon_ingot"));
        singleLayerModel(ForgeweaveItems.NUGGET_HEPATIZON, derivedItem("hepatizon_nugget"));

        // #232 -- slime crystals and knightslime (docs/SCOPE.md M3.2): straight upstream texture
        // ports, slimecrystal_{green,blue,magma} and ingot/nugget_knightslime (NOTICE.md).
        singleLayerModel(ForgeweaveItems.GREEN_SLIME_CRYSTAL, derivedItem("green_slime_crystal"));
        singleLayerModel(ForgeweaveItems.BLUE_SLIME_CRYSTAL, derivedItem("blue_slime_crystal"));
        singleLayerModel(ForgeweaveItems.MAGMA_SLIME_CRYSTAL, derivedItem("magma_slime_crystal"));
        // #635 (parity audit T57) -- the five coloured slime balls, upstream's
        // items/materials/slimeball_*.png ports (NOTICE.md).
        for (ForgeweaveItems.SlimeBall ball : ForgeweaveItems.slimeBalls()) {
            singleLayerModel(ball.item(), derivedItem(ball.colour().id() + "_slime_ball"));
        }
        // #649 (parity audit T57) -- the five slime drops, upstream's items/food/slimedrop_*.png
        // ports (NOTICE.md).
        for (ForgeweaveItems.SlimeDrop drop : ForgeweaveItems.slimeDrops()) {
            singleLayerModel(drop.item(), derivedItem(drop.colour().id() + "_slime_drop"));
        }

        // Upstream's jerky and spaghetti stages, items/food/*.png copied unmodified (NOTICE.md).
        for (DeferredItem<Item> jerky : ForgeweaveItems.JERKY) {
            singleLayerModel(jerky, derivedItem(jerky.getId().getPath()));
        }
        singleLayerModel(ForgeweaveItems.HARD_SPAGHETTI, derivedItem("hard_spaghetti"));
        singleLayerModel(ForgeweaveItems.SOGGY_SPAGHETTI, derivedItem("soggy_spaghetti"));
        singleLayerModel(ForgeweaveItems.COLD_SPAGHETTI, derivedItem("cold_spaghetti"));
        momsSpaghetti();

        singleLayerModel(ForgeweaveItems.INGOT_KNIGHTSLIME, derivedItem("knightslime_ingot"));
        singleLayerModel(ForgeweaveItems.NUGGET_KNIGHTSLIME, derivedItem("knightslime_nugget"));

        // #451 (T20) -- the blue slime's spawn egg: 1.21.1's vanilla item/template_spawn_egg, a
        // two-layer egg tinted with the egg's own two colours. 26.1 ships no template (every vanilla
        // egg has its own sprite now), so the two 1.21.1 template sprites are copied under
        // textures/item/ and the colours ride the client item as constant tints.
        Identifier spawnEgg = layerModel(ForgeweaveItems.BLUE_SLIME_SPAWN_EGG.getId().getPath(), "item/generated",
                List.of(itemTexture("spawn_egg"), itemTexture("spawn_egg_overlay")), null);
        items.accept(ForgeweaveItems.BLUE_SLIME_SPAWN_EGG.get(), ItemModelUtils.tintedModel(spawnEgg,
                ItemModelUtils.constantTint(ARGB.opaque(BLUE_SLIME_EGG_BACKGROUND)),
                ItemModelUtils.constantTint(ARGB.opaque(BLUE_SLIME_EGG_HIGHLIGHT))));

        // #452 -- the slime boots (T21), upstream's items/armor/slime_boots.png with the green slime
        // ball tint baked in (NOTICE.md). Upstream's own model parents item/handheld, which is an
        // upstream quirk for a boots item; vanilla boots are item/generated, which is what
        // singleLayerModel produces.
        singleLayerModel(ForgeweaveItems.SLIME_BOOTS, derivedItem("slime_boots"));

        // T22 (issue #453, six colours by #649) -- the Slimeslings, upstream's
        // models/item/slimesling.json: a generated model plus the four held transforms it carries,
        // which turn the sling sideways in the hand. Upstream renders every colour from the one
        // greyscale sprite through an ItemColors ball-colour tint; here each colour's model takes
        // its own pre-tinted sprite (scripts/derive_slime_sling_art.py, NOTICE.md), the same
        // baked-tint adaptation the slime boots made at #452.
        for (ForgeweaveItems.SlimeSling sling : ForgeweaveItems.slimeSlings()) {
            Identifier model = layerModel(sling.item().getId().getPath(), "item/generated",
                    List.of(derivedItem(sling.item().getId().getPath())), builder -> builder
                    .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t.rotation(0, 90, 0).translation(0, 4.0F, 2.5F).scale(0.85F))
                    .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t.rotation(0, -90, 0).translation(0, 4.0F, 2.5F).scale(0.85F))
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(0, 90, 0).translation(0, 1.6F, 0.8F).scale(0.68F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(0, -90, 0).translation(0, 1.6F, 0.8F).scale(0.68F)));
            items.accept(sling.item().get(), ItemModelUtils.plainModel(model));
        }

        // #233 -- pig iron ingot/nugget, straight upstream texture ports (ingot_pigiron.png/
        // nugget_pigiron.png, NOTICE.md). No raw form (alloy-only metal).
        singleLayerModel(ForgeweaveItems.INGOT_PIG_IRON, derivedItem("pig_iron_ingot"));
        singleLayerModel(ForgeweaveItems.NUGGET_PIG_IRON, derivedItem("pig_iron_nugget"));

        // #235 -- amethyst bronze (M3.2), the 1.20 clone's own art copied byte-for-byte (NOTICE.md).
        singleLayerModel(ForgeweaveItems.INGOT_AMETHYST_BRONZE, derivedItem("amethyst_bronze_ingot"));
        singleLayerModel(ForgeweaveItems.NUGGET_AMETHYST_BRONZE, derivedItem("amethyst_bronze_nugget"));

        // #286 -- one bucket per molten fluid, off ForgeweaveFluids#all so a new fluid gets one by
        // existing. No bucket art of our own: NeoForge's dynamic fluid container item model
        // (vanilla's own item/bucket sprite plus NeoForge's fluid mask) re-textures the fluid layer
        // from the fluid's still texture and tints it with the fluid's own colour. Both upstream generations do the same thing rather than draw 20
        // buckets: 1.12 registers every smeltery fluid on Forge's universal bucket
        // (TinkerFluids#registerItems -> FluidRegistry.addBucketForFluid, one shared bucket item
        // recolored per fluid), and the 1.20 clone's generated bucket models are
        // {"parent": "forge:item/bucket_drip", "loader": "tconstruct:fluid_container", "fluid": ...}
        // -- the same dynamic-container mechanism this uses.
        for (ForgeweaveFluids.MoltenMetal fluid : ForgeweaveFluids.all()) {
            items.accept(fluid.bucket().get(),
                    new DynamicFluidContainerModel.Unbaked(BUCKET_TEXTURES, fluid.still().get(), false, true, true));
        }
    }

    /**
     * NeoForge's stock bucket container (#286): vanilla's {@code item/bucket} sprite plus NeoForge's
     * fluid mask, the two textures 1.21.1's {@code neoforge:item/bucket} parent bound. The fluid
     * layer is tinted by the model itself from the fluid's client extension.
     */
    private static final DynamicFluidContainerModel.Textures BUCKET_TEXTURES = new DynamicFluidContainerModel.Textures(
            Optional.empty(), Optional.of(new Material(Identifier.withDefaultNamespace("item/bucket"))),
            Optional.of(new Material(Identifier.fromNamespaceAndPath("neoforge", "item/mask/bucket_fluid"))), Optional.empty());

    private Identifier derivedItem(String name) {
        return modLoc("derived/item/" + name);
    }

    private Identifier itemTexture(String name) {
        return modLoc("item/" + name);
    }

    private Identifier toolLayer(String tool, String layer) {
        return modLoc(ToolArt.layer(tool, layer));
    }

    /**
     * {@code item/generated} over one sprite. A part (every {@link PartItem}, the shard included)
     * gets the {@code forgeweave:part} client item, which tints it with its material and swaps in a
     * material finish; anything else draws the model as it is.
     */
    private void singleLayerModel(DeferredItem<? extends Item> item, Identifier texture) {
        Identifier model = layerModel(item.getId().getPath(), "item/generated", List.of(texture), null);
        items.accept(item.get(), item.get() instanceof PartItem ? new PartItemModel.Unbaked(model) : ItemModelUtils.plainModel(model));
    }

    /**
     * One assembled tool's client item, the 26.1 form of 1.21.1's {@code overrides} ladder. Vanilla
     * resolved that ladder by "the last entry whose every predicate matches", so the entries
     * appended last won; the condition tree below asks the same questions from the winning end:
     * the held-pose switch first (issue #723: under the modern setting every modern entry outranked
     * every classic one), then Broken (issue #284), then the crossbow's crank, then the draw. Every
     * leaf is a {@code forgeweave:tool} item model over one of the layer models this writes.
     */
    private void toolModel(Supplier<? extends Item> item, String tool, List<String> layers, String parent) {
        ItemModel.Unbaked classic = stateTree(tool, layers, parent, "", stage -> classicPose(tool, stage),
                toolLeaf(toolLayerModel(BuiltInRegistries.ITEM.getKey(item.get()).getPath(), tool, layers, null, parent,
                        classicPose(tool, 0)), tool));

        // Issue #723: the same ladder again under forgeweave:modern_pose, pointing at *_modern
        // siblings that differ only in their display block.
        Consumer<ExtendedModelTemplateBuilder> modern = MODERN_DISPLAY_OVERRIDES.get(tool);
        ItemModel.Unbaked root = classic;
        if (modern != null) {
            ItemModel.Unbaked modernIdle = toolLeaf(toolLayerModel(tool + "_modern", tool, layers, null, parent, modern), tool);
            root = ItemModelUtils.conditional(ForgeweaveItemProperties.Flag.MODERN_POSE,
                    stateTree(tool, layers, parent, "_modern", stage -> modern, modernIdle), classic);
        }
        items.accept(item.get(), root);
    }

    private static ItemModel.Unbaked toolLeaf(Identifier model, String tool) {
        return new ToolItemModel.Unbaked(model, tool);
    }

    /**
     * A bow's draw states (M3.5 issue #400), upstream's {@code <bow>.tcon.json} {@code overrides}
     * block: while {@code forgeweave:pulling}, a {@code forgeweave:pull} range over the three
     * thresholds, each stage a {@code <bow>_pulling_<stage>} model that is the bow's own layer stack
     * with the bent-limb and stretched-string art swapped in ({@link ToolArt#drawLayer}); the
     * crossbow's {@code forgeweave:loaded} state above that; and the Broken state (issue #284) above
     * everything, because a Broken bow must render broken whatever else is true of it.
     *
     * <p>Upstream expresses the draw states as texture <em>patches</em> inside one model, which
     * vanilla's format cannot do; whole sibling models are the same translation issue #284's Broken
     * swap already made, and they keep the layer count and order identical so
     * {@code ForgeweaveItemColors}' tintIndex-to-part mapping survives every swap.
     *
     * <p>The draw states are a no-op for every tool that is not a bow -- {@link
     * ToolArt#drawThresholds} returns null. {@code suffix} and {@code pose} are issue #723's seam:
     * the modern tree is this same walk with {@code _modern} names and vanilla's display block for
     * every state.
     */
    private ItemModel.Unbaked stateTree(String tool, List<String> layers, String parent, String suffix,
            IntFunction<Consumer<ExtendedModelTemplateBuilder>> pose, ItemModel.Unbaked idle) {
        ItemModel.Unbaked model = idle;
        float[] thresholds = ToolArt.drawThresholds(tool);
        if (thresholds != null) {
            List<RangeSelectItemModel.Entry> stages = new ArrayList<>();
            for (int stage = 1; stage <= ToolArt.DRAW_STAGES; stage++) {
                stages.add(ItemModelUtils.override(toolLeaf(drawStageModel(tool + "_pulling_" + stage + suffix, tool, layers,
                        stage, pose.apply(stage)), tool), thresholds[stage - 1]));
            }
            model = ItemModelUtils.conditional(ForgeweaveItemProperties.Flag.PULLING,
                    ItemModelUtils.rangeSelect(ForgeweaveItemProperties.Pull.INSTANCE, model, stages), model);
            if (ToolArt.hasLoadedState(tool)) {
                model = ItemModelUtils.conditional(ForgeweaveItemProperties.Flag.LOADED,
                        toolLeaf(drawStageModel(tool + "_loaded" + suffix, tool, layers, ToolArt.LOADED_STAGE,
                                pose.apply(LOADED_POSE)), tool), model);
            }
        }
        if (tool.equals(ToolConstants.SHIELD.id())) {
            model = ItemModelUtils.conditional(ItemModelUtils.isUsingItem(), // what vanilla's own shield branches on
                    toolLeaf(toolLayerModel(tool + "_blocking" + suffix, tool, layers, null,
                            SHIELD_MODEL_PARENT + "_blocking", pose.apply(0)), tool), model);
        }
        String broken = ToolArt.brokenLayer(tool);
        if (broken != null) {
            model = ItemModelUtils.conditional(ForgeweaveItemProperties.Flag.BROKEN,
                    toolLeaf(toolLayerModel(tool + "_broken" + suffix, tool, layers, broken, parent, pose.apply(0)), tool), model);
        }
        return model;
    }

    /** {@link #classicPose}'s stage index for the crossbow's loaded state -- distinct from every draw stage. */
    private static final int LOADED_POSE = ToolArt.DRAW_STAGES + 1;

    /**
     * Upstream 1.12's display block for {@code tool} at {@code stage}: {@link #TOOL_DISPLAY_OVERRIDES}
     * (0 = idle, and what the Broken model wears), with {@link #DRAWING_DISPLAY_OVERRIDES} layered on
     * for the draw stages and {@link #LOADED_DISPLAY_OVERRIDES} for {@link #LOADED_POSE}.
     */
    private static Consumer<ExtendedModelTemplateBuilder> classicPose(String tool, int stage) {
        Consumer<ExtendedModelTemplateBuilder> extra = stage == LOADED_POSE ? LOADED_DISPLAY_OVERRIDES.get(tool)
                : stage > 0 ? DRAWING_DISPLAY_OVERRIDES.get(tool)
                : null;
        return builder -> {
            applyDisplayOverrides(builder, TOOL_DISPLAY_OVERRIDES.get(tool));
            applyDisplayOverrides(builder, extra);
        };
    }

    /** One draw state's model: {@link #toolLayerModel}'s layer stack at {@code stage}'s art, under {@code display}. */
    private Identifier drawStageModel(String name, String tool, List<String> layers, int stage,
            Consumer<ExtendedModelTemplateBuilder> display) {
        List<Identifier> textures = new ArrayList<>();
        for (String layer : layers) {
            textures.add(modLoc(ToolArt.drawLayer(tool, layer, stage)));
        }
        return layerModel(name, TOOL_MODEL_PARENT, textures, display);
    }

    private static void applyDisplayOverrides(ExtendedModelTemplateBuilder builder,
            @Nullable Consumer<ExtendedModelTemplateBuilder> override) {
        if (override != null) {
            override.accept(builder);
        }
    }

    /**
     * One tool's layer model. {@code brokenLayer} names the single layer that draws its {@code
     * _broken} art instead of its own (null for the intact model) -- see {@link ToolArt#brokenLayer}.
     * Both models carry the same layers in the same order, so {@code ForgeweaveItemColors#
     * toolMaterialTint}'s tintIndex-to-part mapping keeps working across the swap, and both get the
     * tool's display transforms ({@code display}; a no-op consumer leaves the parent's set).
     */
    private Identifier toolLayerModel(String name, String tool, List<String> layers, @Nullable String brokenLayer,
            String parent, Consumer<ExtendedModelTemplateBuilder> display) {
        List<Identifier> textures = new ArrayList<>();
        for (String art : layers) {
            textures.add(art.equals(brokenLayer) ? modLoc(ToolArt.brokenLayerTexture(tool, art)) : toolLayer(tool, art));
        }
        return layerModel(name, parent, textures, display);
    }

    /**
     * {@code models/item/<name>}: {@code parent} (a vanilla item model) with {@code layer0..n} bound
     * in order, plus whatever display block {@code display} adds.
     */
    private Identifier layerModel(String name, String parent, List<Identifier> layers,
            @Nullable Consumer<ExtendedModelTemplateBuilder> display) {
        ExtendedModelTemplateBuilder builder = ExtendedModelTemplateBuilder.builder().parent(Identifier.parse(parent));
        TextureMapping mapping = new TextureMapping();
        for (int layer = 0; layer < layers.size(); layer++) {
            TextureSlot slot = TextureSlot.create("layer" + layer);
            builder.requiredTextureSlot(slot);
            mapping.put(slot, new Material(layers.get(layer)));
        }
        applyDisplayOverrides(builder, display);
        return builder.build().create(modLoc("item/" + name), mapping, models);
    }

    private static Identifier modLoc(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    /**
     * The held-render transform set every tool inherits (issue #217). Vanilla's {@code item/handheld}
     * is numerically the same transform table upstream 1.12 gives every tool: its {@code .tcon.json}
     * models carry no {@code display} block of their own, and {@code ToolModel#getDefaultState}
     * returns Mantle's {@code ModelHelper.DEFAULT_TOOL_STATE} -- third person
     * {@code rotation [0,-/+90,+/-55] translation [0,4,0.5] scale 0.85}, first person
     * {@code rotation [0,-/+90,+/-25] translation [1.13,3.2,1.13] scale 0.68}, and
     * {@code item/generated}'s own ground/fixed/head/gui entries underneath. The flat
     * {@code item/generated} parent this used to carry is what made a held tool read as a
     * near-invisible edge-on sliver in the third-person harness captures.
     *
     * <p>Layering still works -- the model's root parent is still {@code item/generated}, which is
     * what makes the item model generator build geometry from the {@code layerN} textures.
     */
    private static final String TOOL_MODEL_PARENT = "item/handheld";

    /**
     * The shield's own parent (issue #1261): solid geometry and poses cut from its sprites by {@code
     * scripts/generate_shield_art.py}, with the same {@code layerN} textures and tint indices a flat
     * tool has. A {@code _blocking} sibling holds the raised poses.
     */
    private static final String SHIELD_MODEL_PARENT = Forgeweave.MODID + ":item/shield_base";

    /**
     * The tools upstream 1.12 gives a {@code display} block of their own (the only {@code .tcon.json}
     * tool models with one -- the rest, including every large harvest tool, use the inherited set
     * above unchanged, so hammer/excavator/lumberaxe/scythe/vein hammer/warmace/battleaxe deliberately
     * get no oversize scale here).
     *
     * <p>M3.5 issue #400 added the three bows', which #394/#395 had left for the rendering ticket:
     * a bow is held across the body rather than swung, so its poses are nothing like the inherited
     * {@code item/handheld} set -- upstream lays the two bows nearly flat and rotates them 260/-260
     * about Y, and stands the crossbow on end. The crossbow gets two more sets on top, in
     * {@link #DRAWING_DISPLAY_OVERRIDES} and {@link #LOADED_DISPLAY_OVERRIDES}, which its own
     * draw-state models carry.
     *
     * <p>Issues #615/#699: every {@code *_lefthand} entry below is upstream 1.12's, verbatim. 1.12's
     * {@code .tcon.json} files author the left-hand entry the way vanilla's own {@code item/handheld}
     * and {@code item/bow} do -- {@code rotation.y}/{@code rotation.z} negated, {@code translation.x}
     * kept -- and vanilla's {@code ItemTransform#apply} then mirrors that stored entry again for every
     * left-hand context. That second mirror is the convention, not a defect: vanilla feeds its own
     * pre-mirrored left entries through the same {@code apply}, and Forge 1.12's
     * {@code ForgeHooksClient#handleCameraTransforms} conjugated the authored left matrix by
     * {@code flipX} the same way, so upstream's rendered off-hand pose was {@code mirror(authored)} on
     * both generations. #615 read the stored entries as already-rendered values and dropped or
     * sign-compensated them, which negated these five tools' off-hand rotation relative to every other
     * handheld item (beta.1 playtest, #699). The crossbow is back on its 1.12 block (#693) and follows the
     * same convention. {@code LeftHandDisplayTransformTest} pins every value below.
     */
    private static final Map<String, Consumer<ExtendedModelTemplateBuilder>> TOOL_DISPLAY_OVERRIDES = Map.of(
            // cleaver.tcon.json: a two-block slab of a weapon, held bigger and higher than a sword.
            "cleaver", builder -> builder
                    .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t.rotation(0, -90, 55).translation(0, 10.0F, 0.5F).scale(1.5F))
                    .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t.rotation(0, 90, -55).translation(0, 10.0F, 0.5F).scale(1.5F))
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(0, -95, 30).translation(2.13F, 6.0F, 0.13F).scale(1.2F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(0, 95, -30).translation(2.13F, 6.0F, 0.13F).scale(1.2F)),
            // #1261: gripped partway down a pole that ToolArt#heldShaftPixels makes longer than the icon. Third
            // person keeps handheld's own 0.85 scale, so the whole weapon stays a little shorter than the
            // player. In first person, upright and pushed back until the top spike fits on screen.
            "halberd", builder -> builder
                    .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t.rotation(0, -90, 40).translation(0, 8.5F, 2).scale(0.85F))
                    .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t.rotation(0, 90, -40).translation(0, 8.5F, 2).scale(0.85F))
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(0, -90, 40).translation(1.13F, 4.5F, -2).scale(0.95F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(0, 90, -40).translation(1.13F, 4.5F, -2).scale(0.95F)),
            // rapier.tcon.json: held point-forward for the thrust rather than shouldered like a
            // sword (note the inverted yaw against handheld's), and laid flat in the inventory.
            "rapier", builder -> builder
                    .transform(ItemDisplayContext.GUI, t -> t.rotation(0, 0, 90))
                    .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t.rotation(0, 90, 15).translation(0, 4.5F, -1).scale(0.85F))
                    .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t.rotation(0, -90, -15).translation(0, 4.5F, -1).scale(0.85F))
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(0, 90, -25).translation(0, 2, 0.8F).scale(0.68F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(0, -90, 25).translation(0, 2, 0.8F).scale(0.68F)),
            // battlesign.tcon.json: a sign, carried face-out and unrotated rather than shouldered.
            // Upstream's first-person left entry negates translation.z, not rotation.z -- kept as is.
            "battlesign", builder -> builder
                    .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t.rotation(0, 0, 0).translation(0, 4.0F, 2.5F).scale(1))
                    .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t.rotation(0, 0, 0).translation(0, 4.0F, 2.5F).scale(1))
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(0, 0, -5).translation(0, -2, 0.8F).scale(1))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(0, 0, -5).translation(0, -2, -0.8F).scale(1)),
            // #1261, Forgeweave's own pose: gripped partway down a pole that ToolArt#heldShaftPixels makes
            // longer than the icon, blade forward and up. Third person keeps handheld's own 0.85 scale, so the
            // pole stays a little shorter than the player. First person leans the blade away from the camera.
            "glaive", builder -> builder
                    .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t.rotation(0, -90, 40).translation(0, 8.5F, 2).scale(0.85F))
                    .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t.rotation(0, 90, -40).translation(0, 8.5F, 2).scale(0.85F))
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(0, -90, 60).translation(2, 7.5F, -7).scale(0.8F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(0, 90, -60).translation(2, 7.5F, -7).scale(0.8F)),
            // shortbow.tcon.json (M3.5 issue #400): the same left-hand authoring as vanilla's bow.json.
            "shortbow", builder -> builder
                    .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t.rotation(-90, 260, -45).translation(-1, -2, 2.5F).scale(0.875F, 0.875F, 0.75F))
                    .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t.rotation(-90, -260, 45).translation(-1, -2, 2.5F).scale(0.875F, 0.875F, 0.75F))
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(0, -90, 25).translation(1.13F, 3.2F, 1.13F).scale(0.68F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(0, 90, -25).translation(1.13F, 3.2F, 1.13F).scale(0.68F)),
            // longbow.tcon.json: the shortbow's angles, held further out and scaled up.
            "longbow", builder -> builder
                    .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t
                            .rotation(-90, 260, -45).translation(-1.875F, -1.25F, 4.0F).scale(1.0625F, 1.0625F, 0.875F))
                    .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t
                            .rotation(-90, -260, 45).translation(-1.875F, -1.25F, 4.0F).scale(1.0625F, 1.0625F, 0.875F))
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(0, -90, 25).translation(1.13F, 3.2F, 1.13F).scale(0.875F, 0.875F, 0.7F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(0, 90, -25).translation(1.13F, 3.2F, 1.13F).scale(0.875F, 0.875F, 0.7F)),
            // crossbow.tcon.json: stood on end rather than laid flat, and the one bow whose pose
            // changes with its draw state -- see the two maps below. Upstream 1.12's numbers verbatim
            // on both hands (issue #693; #616 had replaced them with vanilla's own crossbow block on
            // the theory that a .tcon.json display block went through a different pipeline on Forge
            // 1.12 -- it did not: TConstruct's TransformDeserializer hands it to
            // PerspectiveMapWrapper#getTransforms, the same path every vanilla item took, and
            // vanilla's own item/bow.json display numbers are identical in 1.12 and 1.21, so these
            // render in 1.21 as they did upstream). BowDrawModelTest pins all of it.
            "crossbow", builder -> builder
                    .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t.rotation(90, 180, -225).translation(-1, 0.75F, -2.5F).scale(0.85F))
                    .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t.rotation(90, 180, 225).translation(1, 0.75F, -2.5F).scale(0.85F))
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(-75, -5, -45).translation(0, 2, 0).scale(0.68F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(-75, -5, 45).translation(0, 2, 0).scale(0.68F)),
            // The spear (issue #1261), Forgeweave's own. These four place client.model.SpearHeldModel,
            // which adds the length the 16x16 icon has no room for, so the scale stays handheld's and the
            // whole spear ends up 2 blocks long, no longer than vanilla's. The hand holds it below the
            // middle. Vanilla's spear animations move it from here.
            "spear", builder -> builder
                    .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t.rotation(0, -90, 50).translation(0, 2.25F, 2.0F).scale(0.85F))
                    .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t.rotation(0, 90, -50).translation(0, 2.25F, 2.0F).scale(0.85F))
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(-18, 90, 55).translation(3.5F, 1.75F, 0).scale(0.62F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(-18, -90, -55).translation(3.5F, 1.75F, 0).scale(0.62F)));

    /**
     * The first-person pose a crossbow takes <em>while being cranked</em>, carried identically by all
     * three of its {@code pull} overrides upstream: pulled down and in toward the chest, the
     * two-handed winding stance. The third-person pose is unchanged, so those two entries are
     * inherited from {@link #TOOL_DISPLAY_OVERRIDES} rather than repeated.
     *
     * <p>Upstream's {@code crossbow.tcon.json} override blocks verbatim, both hands (issue #693).
     */
    private static final Map<String, Consumer<ExtendedModelTemplateBuilder>> DRAWING_DISPLAY_OVERRIDES = Map.of(
            "crossbow", builder -> builder
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(-115, -25, -45).translation(-3, 2.5F, 1).scale(0.68F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(-115, -25, 45).translation(-3, 2.5F, 1).scale(0.68F)));

    /**
     * And the pose a <em>loaded</em> crossbow takes: upstream's {@code [-90,-5,-45] / [0,2,0]}
     * verbatim, both hands -- its idle pose pitched up 15 degrees, a cranked crossbow held ready to aim.
     */
    private static final Map<String, Consumer<ExtendedModelTemplateBuilder>> LOADED_DISPLAY_OVERRIDES = Map.of(
            "crossbow", builder -> builder
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(-90, -5, -45).translation(0, 2, 0).scale(0.68F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(-90, -5, 45).translation(0, 2, 0).scale(0.68F)));

    /**
     * Issue #723's {@code modern} pose set: vanilla 1.21.1's own {@code item/bow.json} display block
     * for the two bows and {@code item/crossbow.json}'s for the crossbow, verbatim on both hands.
     * Vanilla holds every draw state under the one block (its {@code *_pulling_N} and
     * {@code crossbow_arrow} models parent the idle model and add no display of their own), so
     * unlike the classic set there is nothing per state here. Keyed by tool: a tool absent from
     * this map gets no modern ladder at all.
     *
     * <p>The rapier's entry is not a bow pose. It drops the held entries so the model inherits
     * {@code item/handheld}, the way every sword holds, and keeps only the inventory rotation.
     * {@code ForgeweaveItemProperties} turns it on when Better Combat is loaded: Better Combat's
     * attack animations turn the held item assuming a handheld grip, so the 1.12 point-forward
     * grip sent the blade sideways and out of view during every rapier swing.
     */
    private static final Map<String, Consumer<ExtendedModelTemplateBuilder>> MODERN_DISPLAY_OVERRIDES = Map.of(
            "rapier", builder -> builder
                    .transform(ItemDisplayContext.GUI, t -> t.rotation(0, 0, 90)),
            "shortbow", ForgeweaveItemModelProvider::vanillaBowDisplay,
            "longbow", ForgeweaveItemModelProvider::vanillaBowDisplay,
            "crossbow", builder -> builder
                    .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t.rotation(-90, 0, -60).translation(2, 0.1F, -3).scale(0.9F))
                    .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t.rotation(-90, 0, 30).translation(2, 0.1F, -3).scale(0.9F))
                    .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(-90, 0, -55).translation(1.13F, 3.2F, 1.13F).scale(0.68F))
                    .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(-90, 0, 35).translation(1.13F, 3.2F, 1.13F).scale(0.68F)));

    /** Vanilla 1.21.1's {@code item/bow.json} display block. */
    private static void vanillaBowDisplay(ExtendedModelTemplateBuilder builder) {
        builder
                .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t -> t.rotation(-80, 260, -40).translation(-1, -2, 2.5F).scale(0.9F))
                .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t -> t.rotation(-80, -280, 40).translation(-1, -2, 2.5F).scale(0.9F))
                .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, t -> t.rotation(0, -90, 25).translation(1.13F, 3.2F, 1.13F).scale(0.68F))
                .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, t -> t.rotation(0, 90, -25).translation(1.13F, 3.2F, 1.13F).scale(0.68F));
    }

    /**
     * The paper blueprint (issue #1559): the empty sheet, with one {@code range_dispatch} entry per built-in
     * tool that shows the sheet with its drawing. Original art, hand drawn, {@code textures/item/blueprint/}.
     */
    private void blueprint() {
        Identifier blank = layerModel("blueprint", "item/generated", List.of(itemTexture("blueprint/blank")), null);
        List<RangeSelectItemModel.Entry> drawings = new ArrayList<>();
        for (int i = 0; i < ToolAssemblyRecipes.BUILT_IN.size(); i++) {
            String path = "blueprint/" + ToolAssemblyRecipes.BUILT_IN.get(i).constants().id();
            drawings.add(ItemModelUtils.override(ItemModelUtils.plainModel(
                    layerModel(path, "item/generated", List.of(itemTexture(path)), null)), BlueprintItem.drawingThreshold(i)));
        }
        items.accept(ForgeweaveItems.BLUEPRINT.get(), ItemModelUtils.rangeSelect(
                ForgeweaveItemProperties.BlueprintTool.INSTANCE, ItemModelUtils.plainModel(blank), drawings));
    }

    /**
     * Mom's Spaghetti: upstream drew its sauce and meat modifiers as overlay layers on the bowl
     * ({@code moms_spaghetti.mod.json}). Here the {@code forgeweave:toppings} item property picks
     * a {@code range_dispatch} model with those overlays stacked on: 0.5 adds the sauce, 1 adds the meat over it.
     */
    private void momsSpaghetti() {
        Identifier bowl = derivedItem("moms_spaghetti");
        Identifier sauce = derivedItem("moms_spaghetti_sauce");
        Identifier meat = derivedItem("moms_spaghetti_meat");
        Identifier plain = layerModel("moms_spaghetti", "item/generated", List.of(bowl), null);
        Identifier sauced = layerModel("moms_spaghetti_sauced", "item/generated", List.of(bowl, sauce), null);
        Identifier done = layerModel("moms_spaghetti_done", "item/generated", List.of(bowl, sauce, meat), null);
        items.accept(ForgeweaveItems.MOMS_SPAGHETTI.get(), ItemModelUtils.rangeSelect(
                ForgeweaveItemProperties.Toppings.INSTANCE, ItemModelUtils.plainModel(plain),
                List.of(ItemModelUtils.override(ItemModelUtils.plainModel(sauced), 0.5f),
                        ItemModelUtils.override(ItemModelUtils.plainModel(done), 1f))));
    }
}
