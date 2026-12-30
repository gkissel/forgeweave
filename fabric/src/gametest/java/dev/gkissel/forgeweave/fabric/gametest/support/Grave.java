package dev.gkissel.forgeweave.fabric.gametest.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** What the graves mods of the tests hold, for the players who asked for one. */
public final class Grave {
    public enum Kind { BEFORE_DROPS, AT_DEATH, REVIVES }

    private static final Map<UUID, Kind> WANTED = new ConcurrentHashMap<>();
    private static final Map<UUID, List<ItemStack>> HOLDS = new ConcurrentHashMap<>();

    public static void dig(Player player, Kind kind) {
        WANTED.put(player.getUUID(), kind);
        HOLDS.put(player.getUUID(), new ArrayList<>());
    }

    /** What the grave holds now, and the end of it. */
    public static List<ItemStack> open(Player player) {
        WANTED.remove(player.getUUID());
        return HOLDS.remove(player.getUUID());
    }

    public static boolean take(LivingEntity dead, Kind kind) {
        if (!(dead instanceof Player player) || WANTED.get(player.getUUID()) != kind) {
            return false;
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().removeItemNoUpdate(slot);
            if (!stack.isEmpty()) {
                HOLDS.get(player.getUUID()).add(stack);
            }
        }
        return true;
    }

    public static boolean stops(Player player) {
        return WANTED.get(player.getUUID()) == Kind.REVIVES;
    }

    private Grave() {}
}
