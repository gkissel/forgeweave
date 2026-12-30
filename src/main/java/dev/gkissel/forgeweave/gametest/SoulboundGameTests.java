package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.modifier.ModifierEntry;

/** A player dies for real, and a soulbound tool and boots are there again after the respawn, once each. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SoulboundGameTests {
    private static final int TOOL_SLOT = 5;

    @GameTest(template = "empty")
    public static void soulboundPiecesStayThroughADeath(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        player.die(player.damageSources().generic());

        ServerPlayer respawned = respawned(helper, player);
        List<String> kept = new ArrayList<>();
        for (int slot = 0; slot < respawned.getInventory().getContainerSize(); slot++) {
            ItemStack stack = respawned.getInventory().getItem(slot);
            if (!stack.isEmpty()) {
                kept.add(stack.getCount() + " " + stack.getItem());
            }
        }
        helper.assertTrue(kept.equals(List.of("1 forgeweave:pickaxe", "1 forgeweave:boots")),
                "only the soulbound pieces must be back, each once, got " + kept);
        helper.succeed();
    }

    /** Two soulbound pieces, a plain tool and some dirt. */
    public static ServerPlayer equipped(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().setItem(TOOL_SLOT, soulbound(new ItemStack(ForgeweaveItems.TOOL_PICKAXE.get())));
        player.getInventory().setItem(TOOL_SLOT + 1, new ItemStack(ForgeweaveItems.TOOL_PICKAXE.get()));
        player.getInventory().setItem(TOOL_SLOT + 2, new ItemStack(Items.DIRT, 12));
        player.setItemSlot(EquipmentSlot.FEET, soulbound(new ItemStack(ForgeweaveItems.ARMOR_BOOTS.get())));
        return player;
    }

    public static ServerPlayer respawned(GameTestHelper helper, ServerPlayer dead) {
        ServerPlayer respawned = helper.makeMockServerPlayerInLevel();
        respawned.getInventory().clearContent();
        respawned.restoreFrom(dead, false);
        return respawned;
    }

    private static ItemStack soulbound(ItemStack stack) {
        stack.set(ForgeweaveDataComponents.MODIFIERS.get(),
                List.of(new ModifierEntry(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "soulbound"), 1)));
        return stack;
    }

    private SoulboundGameTests() {}
}
