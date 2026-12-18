package dev.gkissel.forgeweave.gametest;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;

/**
 * Which tools disable a raised shield ({@link ToolItem#canDisableShield}): the hatchet and the
 * battleaxe, never while Broken. Each blow is a real {@link Player#attack} that a player blocks head on.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ShieldDisablingGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    @GameTest(template = "empty")
    public static void aBroadswordLeavesTheShieldUp(GameTestHelper helper) {
        helper.assertFalse(disablesShield(helper, build(helper, ForgeweaveItems.TOOL_BROADSWORD.get())),
                "a broadsword must not disable a shield");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aHatchetDisablesTheShieldUnlessBroken(GameTestHelper helper) {
        ItemStack hatchet = build(helper, ForgeweaveItems.TOOL_HATCHET.get());
        helper.assertTrue(disablesShield(helper, hatchet), "a hatchet must disable a shield");

        hatchet.set(ForgeweaveDataComponents.BROKEN.get(), true);
        helper.assertFalse(disablesShield(helper, hatchet), "a Broken hatchet must not disable a shield");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aBattleaxeDisablesTheShield(GameTestHelper helper) {
        helper.assertTrue(disablesShield(helper, build(helper, ForgeweaveItems.TOOL_BATTLEAXE.get())),
                "a battleaxe must disable a shield");
        helper.succeed();
    }

    /** The whole roster: everything else Forgeweave builds must leave a shield up. */
    @GameTest(template = "empty")
    public static void noOtherToolDisablesShields(GameTestHelper helper) {
        Set<Item> disabling = Set.of(
                ForgeweaveItems.TOOL_HATCHET.get(),
                ForgeweaveItems.TOOL_BATTLEAXE.get(),
                ForgeweaveItems.TOOL_HALBERD.get());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.BUILT_IN) {
            Item tool = entry.tool().get();
            boolean disables = new ItemStack(tool).canDisableShield(new ItemStack(Items.SHIELD), player, player);
            helper.assertTrue(disables == disabling.contains(tool),
                    tool + (disables ? " must not disable shields" : " must disable shields"));
        }
        helper.succeed();
    }

    private static ItemStack build(GameTestHelper helper, ToolItem tool) {
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryFor(tool);
        return ToolAssembly.assembleAtForge(helper, helper.makeMockPlayer(GameType.SURVIVAL), STATION, entry,
                Collections.nCopies(entry.constants().parts().size(), "wood"));
    }

    /** Whether a player's swing with {@code weapon} takes the shield off a player who blocks it. */
    static boolean disablesShield(GameTestHelper helper, ItemStack weapon) {
        Player attacker = helper.makeMockPlayer(GameType.SURVIVAL);
        attacker.setItemInHand(InteractionHand.MAIN_HAND, weapon);
        // A mock player nothing ticks, so the five ticks a shield takes to come up are skipped by hand;
        // useItemRemaining is protected, hence the subclass (ToolInnateGameTests does the same).
        var blocker = new Player(helper.getLevel(), BlockPos.ZERO, 0.0F,
                new GameProfile(UUID.randomUUID(), "shield-blocker")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }

            @Override
            public boolean isLocalPlayer() {
                return true;
            }

            void raiseShield() {
                startUsingItem(InteractionHand.MAIN_HAND);
                useItemRemaining -= 10;
            }
        };
        blocker.setPos(4.5, 2.0, 4.5);
        blocker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        blocker.raiseShield();
        helper.assertTrue(blocker.isBlocking(), "the blocker must have its shield up");
        blocker.lookAt(EntityAnchorArgument.Anchor.EYES, attacker.position());

        float health = blocker.getHealth();
        attacker.attack(blocker);
        // Vanilla pushes the blocker, not the attacker (LivingEntity#blockedByShield), and a blow that got
        // past the shield would push it and cost health. Pushed and unhurt is a block.
        helper.assertTrue(blocker.getDeltaMovement().horizontalDistanceSqr() > 0.0, "the blow must have landed");
        helper.assertTrue(blocker.getHealth() == health, "the shield must have taken the whole blow");
        boolean disabled = blocker.getCooldowns().isOnCooldown(Items.SHIELD);
        helper.assertTrue(disabled != blocker.isUsingItem(), "a disabled shield drops and any other stays up");
        return disabled;
    }
}
