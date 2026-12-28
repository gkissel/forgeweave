package dev.gkissel.forgeweave.fabric.menu;

import java.util.function.Consumer;

import javax.annotation.Nullable;

import io.netty.buffer.Unpooled;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** One of our menu providers, in the shape Fabric needs to send its opening data along. */
public final class DataMenuProvider implements ExtendedMenuProvider<byte[]> {
    private final MenuProvider provider;
    private final Consumer<RegistryFriendlyByteBuf> writer;

    public DataMenuProvider(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> writer) {
        this.provider = provider;
        this.writer = writer;
    }

    /** Wraps {@code provider} when it is ours, for a menu that opens without data. Every menu Forgeweave has comes from {@link IMenuTypeExtension}. */
    @Nullable
    public static MenuProvider wrap(@Nullable MenuProvider provider) {
        return provider != null && !(provider instanceof ExtendedMenuProvider<?>)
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
