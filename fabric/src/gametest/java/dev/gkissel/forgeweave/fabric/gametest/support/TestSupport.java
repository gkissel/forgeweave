package dev.gkissel.forgeweave.fabric.gametest.support;

import com.mojang.authlib.GameProfile;

import io.netty.buffer.ByteBuf;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.fabric.event.EnchantmentLevelSetEvent;
import dev.gkissel.forgeweave.fabric.event.LivingEntityUseItemEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

/** What {@code gametest-calls.txt} puts in the place of calls only the shared GameTests make. */
public final class TestSupport {
    /** A fake player with a profile of its own. Fabric hands out one per profile. */
    public static FakePlayer fakePlayer(ServerLevel level, GameProfile profile) {
        return FakePlayer.get(level, profile);
    }

    public static TagKey<Item> itemTag(ResourceLocation id) {
        return TagKey.create(Registries.ITEM, id);
    }

    public static RegistryFriendlyByteBuf buffer(ByteBuf buffer, RegistryAccess registries, ConnectionType type) {
        return new RegistryFriendlyByteBuf(buffer, registries);
    }

    public static RegistryFriendlyByteBuf buffer(ByteBuf buffer, RegistryAccess registries) {
        return new RegistryFriendlyByteBuf(buffer, registries);
    }

    /** Brings an item to {@code ticks} before the five minutes after which the game removes it. */
    public static void expireIn(ItemEntity item, int ticks) {
        item.age = 6000 - ticks;
    }

    /** {@code setUnlimitedLifetime} leaves an item at the age that never moves. */
    public static boolean neverExpires(ItemEntity item) {
        return item.getAge() == Short.MIN_VALUE;
    }

    public static int onItemUseTick(LivingEntity user, ItemStack stack, int remaining) {
        LivingEntityUseItemEvent.Tick event = NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Tick(user, stack, remaining));
        return event.isCanceled() ? -1 : event.getDuration();
    }

    public static int onEnchantmentLevelSet(ServerLevel level, BlockPos pos, int row, int power, ItemStack stack, int cost) {
        return NeoForge.EVENT_BUS.post(new EnchantmentLevelSetEvent(level, pos, row, power, stack, cost)).getEnchantLevel();
    }

    private TestSupport() {}
}
