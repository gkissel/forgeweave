package dev.gkissel.forgeweave.client;

import net.minecraft.client.renderer.entity.ItemEntityRenderer;


import dev.gkissel.forgeweave.block.ForgeweaveBlockEntities;
import dev.gkissel.forgeweave.entity.ForgeweaveEntities;

import net.neoforged.neoforge.client.registries.DependentDeferredRegister;

/**
 * Registers this mod's block entity renderers (#145: the seared tank family's fluid renderer; #182:
 * the casting table/basin contents and the faucet's pour stream) and, since #447, its entity renderers.
 */
public final class ForgeweaveBlockEntityRenderers {

    static void registerRenderers(DependentDeferredRegister.BlockEntityRenderers blockEntities,
            DependentDeferredRegister.EntityRenderers entities) {
        // One block entity type backs the tank, gauge and window (SearedTankBlockEntity's javadoc),
        // so one renderer registration covers all three.
        blockEntities.registerRenderer(ForgeweaveBlockEntities.SEARED_TANK, SearedTankBlockEntityRenderer::new);
        // #179: the molten pool inside a formed smeltery. One renderer per core tier because each
        // tier is its own block entity type (SmelteryCore#blockEntityType).
        blockEntities.registerRenderer(ForgeweaveBlockEntities.STANDARD_CORE,
                SmelteryControllerBlockEntityRenderer::new);
        blockEntities.registerRenderer(ForgeweaveBlockEntities.NETHER_CORE,
                SmelteryControllerBlockEntityRenderer::new);
        // #845 -- the End and Deep Core, same renderer as the two tiers above.
        blockEntities.registerRenderer(ForgeweaveBlockEntities.END_CORE,
                SmelteryControllerBlockEntityRenderer::new);
        blockEntities.registerRenderer(ForgeweaveBlockEntities.DEEP_CORE,
                SmelteryControllerBlockEntityRenderer::new);
        // The Seared Reservoir's fluid, drawn with the smeltery's stacked-cuboid code.
        blockEntities.registerRenderer(ForgeweaveBlockEntities.SEARED_RESERVOIR,
                SearedReservoirBlockEntityRenderer::new);
        // #182: two instances of one renderer rather than two classes -- upstream's Table/Basin
        // subclasses differ only in the four numbers each passes up its constructor.
        blockEntities.registerRenderer(ForgeweaveBlockEntities.CASTING_TABLE,
                context -> CastingBlockEntityRenderer.table());
        blockEntities.registerRenderer(ForgeweaveBlockEntities.CASTING_BASIN,
                context -> CastingBlockEntityRenderer.basin());
        blockEntities.registerRenderer(ForgeweaveBlockEntities.FAUCET,
                context -> new FaucetBlockEntityRenderer());
        // #441 (parity audit T9) -- the fluid standing in a channel and the streams out of it.
        blockEntities.registerRenderer(ForgeweaveBlockEntities.SEARED_CHANNEL,
                context -> new SearedChannelBlockEntityRenderer());
        // #567 (parity audit T75's leftover half) -- whatever sits in a station's input slot(s),
        // lying (or standing) on its top. One registration each; the Tool Station and Tool Forge
        // share ToolStationBlockEntity's own block entity type, so one covers both blocks.
        // #986 -- the fluids behind the windows of the Alloy Caster's front.
        blockEntities.registerRenderer(ForgeweaveBlockEntities.ALLOY_CASTER,
                context -> new AlloyCasterBlockEntityRenderer());
        blockEntities.registerRenderer(ForgeweaveBlockEntities.CRAFTING_STATION,
                context -> new CraftingStationBlockEntityRenderer());
        blockEntities.registerRenderer(ForgeweaveBlockEntities.STENCIL_TABLE,
                context -> new StencilTableBlockEntityRenderer());
        blockEntities.registerRenderer(ForgeweaveBlockEntities.PART_BUILDER,
                context -> new PartBuilderBlockEntityRenderer());
        blockEntities.registerRenderer(ForgeweaveBlockEntities.TOOL_STATION,
                context -> new ToolStationBlockEntityRenderer());
        blockEntities.registerRenderer(ForgeweaveBlockEntities.DRYING_RACK,
                context -> new DryingRackBlockEntityRenderer());
        // #447 -- a dropped tool is an item entity in every respect but dying, so it draws with
        // vanilla's item entity renderer (see entity.IndestructibleItemEntity).
        entities.registerRenderer(ForgeweaveEntities.INDESTRUCTIBLE_ITEM, ItemEntityRenderer::new);
        // #448 -- the thrown shuriken, drawn as its own item model spinning flat (ShurikenRenderer).
        entities.registerRenderer(ForgeweaveEntities.SHURIKEN, ShurikenRenderer::new);
        // #1326 -- the thrown trident, drawn as long as it is in a hand (ThrownToolRenderer).
        entities.registerRenderer(ForgeweaveEntities.TRIDENT, ThrownToolRenderer::new);
        // #653 -- the fired material arrow, its item model heading the way it flies (ArrowRenderer).
        entities.registerRenderer(ForgeweaveEntities.ARROW, ArrowRenderer::new);
        // #451 (parity audit T20) -- the blue slime, vanilla's slime drawn over upstream's greyscale
        // slime texture and tinted upstream's 0xff67f0f5 (BlueSlimeRenderer).
        entities.registerRenderer(ForgeweaveEntities.BLUE_SLIME, BlueSlimeRenderer::new);
    }

    // #145's cutout render type moved to the block models themselves (ForgeweaveBlockStateProvider's
    // tankBlock: "render_type": "minecraft:cutout") -- NeoForge 1.21 declares chunk render type on
    // the model, and mixing that with the legacy ItemBlockRenderTypes.setRenderLayer Java map left
    // the block with an empty render-type set (rendered nothing at all, not even opaque geometry).

    private ForgeweaveBlockEntityRenderers() {}
}
