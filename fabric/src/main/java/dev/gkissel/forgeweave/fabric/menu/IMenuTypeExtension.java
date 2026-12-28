package dev.gkissel.forgeweave.fabric.menu;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/** Makes menu types whose client side reads what the server wrote as it opened the menu. */
public final class IMenuTypeExtension {
    /** What the server wrote, still as bytes, because each menu reads it its own way. */
    static final StreamCodec<RegistryFriendlyByteBuf, byte[]> DATA = ByteBufCodecs.BYTE_ARRAY.cast();

    /** Builds the client side of a menu. */
    @FunctionalInterface
    public interface Factory<T extends AbstractContainerMenu> {
        T create(int containerId, Inventory inventory, RegistryFriendlyByteBuf data);
    }

    public static <T extends AbstractContainerMenu> MenuType<T> create(Factory<T> factory) {
        return new ExtendedScreenHandlerType<>((containerId, inventory, data) -> {
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(
                    io.netty.buffer.Unpooled.wrappedBuffer(data), inventory.player.registryAccess());
            return factory.create(containerId, inventory, buffer);
        }, DATA);
    }

    private IMenuTypeExtension() {}
}
