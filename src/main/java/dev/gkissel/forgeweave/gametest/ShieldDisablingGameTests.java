package dev.gkissel.forgeweave.gametest;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.level.GameType;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;

/**
 * Which tools disable a raised shield ({@link ToolItem#DISABLES_SHIELDS}): the hatchet and the heavy
 * weapons, never while Broken. Each blow is a real {@link Player#attack} that a player blocks head on.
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
    public static void everyListedToolDisablesTheShieldUnlessBroken(GameTestHelper helper) {
        for (ToolItem tool : disabling()) {
            ItemStack stack = build(helper, tool);
            helper.assertTrue(disablesShield(helper, stack), tool + " must disable a shield");

            stack.set(ForgeweaveDataComponents.BROKEN.get(), true);
            helper.assertFalse(disablesShield(helper, stack), "a Broken " + tool + " must not disable a shield");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void noOtherToolDisablesShields(GameTestHelper helper) {
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.BUILT_IN) {
            Item tool = entry.tool().get();
            ItemStack stack = new ItemStack(tool);
            ToolItem.updateShieldDisabling(stack);
            Weapon weapon = stack.get(DataComponents.WEAPON);
            helper.assertTrue(weapon != null, tool + " must keep its weapon component, or its hits cost no durability");
            boolean disables = weapon.disableBlockingForSeconds() > 0.0F;
            helper.assertTrue(disables == disabling().contains(tool),
                    tool + (disables ? " must not disable shields" : " must disable shields"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theTooltipSaysWhichToolsDisableShields(GameTestHelper helper) {
        helper.assertTrue(tooltipMentionsShields(helper, ForgeweaveItems.TOOL_HAMMER.get()),
                "a hammer's tooltip must say that it disables shields");
        helper.assertFalse(tooltipMentionsShields(helper, ForgeweaveItems.TOOL_BROADSWORD.get()),
                "a broadsword's tooltip must not say that it disables shields");
        helper.succeed();
    }

    /** The whole roster: everything else Forgeweave builds must leave a shield up. */
    private static Set<ToolItem> disabling() {
        return Set.of(
                ForgeweaveItems.TOOL_HATCHET.get(),
                ForgeweaveItems.TOOL_BATTLEAXE.get(),
                ForgeweaveItems.TOOL_CLEAVER.get(),
                ForgeweaveItems.TOOL_WARMACE.get(),
                ForgeweaveItems.TOOL_HAMMER.get(),
                ForgeweaveItems.TOOL_VEIN_HAMMER.get(),
                ForgeweaveItems.TOOL_HALBERD.get());
    }

    private static boolean tooltipMentionsShields(GameTestHelper helper, ToolItem tool) {
        return build(helper, tool)
                .getTooltipLines(Item.TooltipContext.of(helper.getLevel()), null, TooltipFlag.NORMAL).stream()
                .anyMatch(line -> line.getContents() instanceof TranslatableContents text
                        && text.getKey().equals("tooltip.forgeweave.disables_shields"));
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
        var blocker = new Player(helper.getLevel(), new GameProfile(UUID.randomUUID(), "shield-blocker")) {
            @Override
            public GameType gameMode() {
                return GameType.SURVIVAL;
            }

            @Override
            public boolean isClientAuthoritative() {
                return false;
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
        // Vanilla pushes the blocker, not the attacker (LivingEntity#blockUsingItem), and a blow that got
        // past the shield would push it and cost health. Pushed and unhurt is a block.
        helper.assertTrue(blocker.getDeltaMovement().horizontalDistanceSqr() > 0.0, "the blow must have landed");
        helper.assertTrue(blocker.getHealth() == health, "the shield must have taken the whole blow");
        boolean disabled = blocker.getCooldowns().isOnCooldown(new ItemStack(Items.SHIELD));
        helper.assertTrue(disabled != blocker.isUsingItem(), "a disabled shield drops and any other stays up");
        return disabled;
    }
}
