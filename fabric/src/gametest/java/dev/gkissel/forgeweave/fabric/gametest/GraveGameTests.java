package dev.gkissel.forgeweave.fabric.gametest;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.fabric.gametest.support.Grave;
import dev.gkissel.forgeweave.gametest.SoulboundGameTests;

/** A graves mod gets everything but the soulbound pieces, wherever in the death it steps in. */
public final class GraveGameTests {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void aGraveBeforeTheDropsLeavesSoulboundPieces(GameTestHelper helper) {
        buried(helper, Grave.Kind.BEFORE_DROPS);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void aGraveAtTheStartOfTheDeathLeavesSoulboundPieces(GameTestHelper helper) {
        buried(helper, Grave.Kind.AT_DEATH);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void aStoppedDeathLeavesTheInventoryAsItWas(GameTestHelper helper) {
        ServerPlayer player = SoulboundGameTests.equipped(helper);
        List<String> before = items(player);
        Grave.dig(player, Grave.Kind.REVIVES);
        player.die(player.damageSources().generic());
        Grave.open(player);
        helper.assertTrue(before.equals(items(player)), "had " + before + ", has " + items(player));
        helper.succeed();
    }

    private static void buried(GameTestHelper helper, Grave.Kind kind) {
        ServerPlayer player = SoulboundGameTests.equipped(helper);
        Grave.dig(player, kind);
        player.die(player.damageSources().generic());
        List<String> grave = Grave.open(player).stream().map(GraveGameTests::name).toList();
        helper.assertTrue(grave.equals(List.of("1 forgeweave:pickaxe", "12 minecraft:dirt")), "the grave holds " + grave);
        List<String> back = items(SoulboundGameTests.respawned(helper, player)).stream().map(line -> line.substring(line.indexOf(' ') + 1)).toList();
        helper.assertTrue(back.equals(List.of("1 forgeweave:pickaxe", "1 forgeweave:boots")), "the player comes back with " + back);
        helper.succeed();
    }

    private static List<String> items(ServerPlayer player) {
        List<String> all = new ArrayList<>();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!stack.isEmpty()) {
                all.add(slot + " " + name(stack));
            }
        }
        return all;
    }

    private static String name(ItemStack stack) {
        return stack.getCount() + " " + stack.getItem();
    }
}
