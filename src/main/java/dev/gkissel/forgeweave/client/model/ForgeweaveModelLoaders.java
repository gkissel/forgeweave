package dev.gkissel.forgeweave.client.model;

import com.mojang.serialization.MapCodec;

import net.minecraft.client.renderer.item.ItemModel;

import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registers Forgeweave's custom model types: the {@code forgeweave:tool}, {@code forgeweave:part}
 * and {@code forgeweave:retextured_table} item models, and the {@code forgeweave:retextured_table}
 * blockstate model (issue #43). Client datagen fills these registries too, which is what lets the
 * model provider serialize these types.
 */
public final class ForgeweaveModelLoaders {
    private ForgeweaveModelLoaders() {}

    public static void registerItemModels(DeferredRegister<MapCodec<? extends ItemModel.Unbaked>> models) {
        models.register(ToolItemModel.ID.getPath(), () -> ToolItemModel.Unbaked.MAP_CODEC);
        models.register(PartItemModel.ID.getPath(), () -> PartItemModel.Unbaked.MAP_CODEC);
        models.register(RetexturedTableItemModel.Unbaked.ID.getPath(), () -> RetexturedTableItemModel.Unbaked.MAP_CODEC);
    }

    public static void registerBlockStateModels(DeferredRegister<MapCodec<? extends CustomUnbakedBlockStateModel>> models) {
        models.register(RetexturedTableGeometry.ID.getPath(), () -> RetexturedTableGeometry.Unbaked.MAP_CODEC);
        models.register(ConnectedPaneGeometry.ID.getPath(), () -> ConnectedPaneGeometry.Unbaked.MAP_CODEC); // #1494
    }
}
