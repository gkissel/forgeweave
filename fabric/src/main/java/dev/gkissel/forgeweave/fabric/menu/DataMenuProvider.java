package dev.gkissel.forgeweave.fabric.menu;

import io.netty.buffer.Unpooled;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.util.function.Consumer;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;

/** One of our menu providers, in the shape Fabric needs to send its opening data along. */
public final class DataMenuProvider implements ExtendedScreenHandlerFactory<byte[]> {
    private final MenuProvider provider;
    private final Consumer<RegistryFriendlyByteBuf> writer;

    public DataMenuProvider(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> writer) {
        this.provider = provider;
        this.writer = writer;
    }

    /** Wraps {@code provider} when it is ours and not wrapped yet. */
    @Nullable
    public static MenuProvider wrap(@Nullable MenuProvider provider) {
        return provider != null && !(provider instanceof ExtendedScreenHandlerFactory<?>)
                && provider.getClass().getName().startsWith("dev.gkissel.forgeweave.") ? new DataMenuProvider(provider, data -> {}) : provider;
    }

    @Override
    public Component getDisplayName() {
        return provider.getDisplayName();
    }

    @Override
    public boolean shouldCloseCurrentScreen() {
        return provider.shouldCloseCurrentScreen();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return provider.createMenu(containerId, inventory, player);
    }

    @Override
    public byte[] getScreenOpeningData(ServerPlayer player) {
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
        writer.accept(buffer);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        return data;
    }
}
