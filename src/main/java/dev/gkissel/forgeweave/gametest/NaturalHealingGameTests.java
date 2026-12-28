package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.combat.ForgeweaveMobEffects;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * Grievous Wound and Mendward change the healing food gives and the healing a mob gets from being fed,
 * not only potions and {@code LivingEntity#heal}. Every test goes through vanilla's own path, because the
 * healing event no longer covers these on every Minecraft version.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class NaturalHealingGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    /** Vanilla heals 1 every 80 ticks at 18 to 20 food with no saturation left. */
    private static final int REGENERATION_TICKS = 80;
    private static final int HALVED = 50;

    @GameTest(template = "empty")
    public static void foodHealsOneWithoutAnyOfThem(GameTestHelper helper) {
        assertRegenerates(helper, player(helper), 1.0F);
    }

    /** {@code grievous} leaves a mark that halves healing. */
    @GameTest(template = "empty")
    public static void grievousWoundHalvesFoodRegeneration(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        wound(player);
        assertRegenerates(helper, player, 0.5F);
    }

    /** {@code mendward} makes healing count for 25% more per piece. */
    @GameTest(template = "empty")
    public static void mendwardRaisesFoodRegeneration(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        wearMendward(helper, player);
        assertRegenerates(helper, player, 1.25F);
    }

    @GameTest(template = "empty")
    public static void theTwoMultiply(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        wearMendward(helper, player);
        wound(player);
        assertRegenerates(helper, player, 0.625F);
    }

    /** An iron ingot mends 25 health, and a wounded golem gets half of it. */
    @GameTest(template = "empty")
    public static void grievousWoundHalvesWhatFeedingHeals(GameTestHelper helper) {
        helper.assertTrue(fed(helper, false) == 25.0F, "the control golem must get the full 25");
        float wounded = fed(helper, true);
        helper.assertTrue(wounded == 12.5F, "expected a wounded golem to get 12.5, got " + wounded);
        helper.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setHealth(10.0F);
        player.getFoodData().setFoodLevel(18);
        player.getFoodData().setSaturation(0.0F);
        return player;
    }

    private static void wound(LivingEntity entity) {
        entity.addEffect(new MobEffectInstance(ForgeweaveMobEffects.REDUCED_HEALING, 100, HALVED));
    }

    private static void wearMendward(GameTestHelper helper, ServerPlayer player) {
        ItemStack piece = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_STATION.get(),
                ToolAssembly.entryOf(ToolConstants.CHESTPLATE), List.of("iron", "iron"));
        piece.set(ForgeweaveDataComponents.TRAITS.get(),
                List.of(Identifier.fromNamespaceAndPath(Forgeweave.MODID, "mendward")));
        player.setItemSlot(EquipmentSlot.CHEST, piece);
    }

    private static void assertRegenerates(GameTestHelper helper, ServerPlayer player, float expected) {
        float before = player.getHealth();
        for (int tick = 0; tick < REGENERATION_TICKS; tick++) {
            player.getFoodData().tick(player);
        }
        float healed = player.getHealth() - before;
        player.level().getServer().getPlayerList().remove(player);
        helper.assertTrue(Math.abs(healed - expected) < 0.001F, "expected food to heal " + expected + ", got " + healed);
        helper.succeed();
    }

    private static float fed(GameTestHelper helper, boolean wounded) {
        IronGolem golem = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(2, 2, 2));
        golem.setHealth(40.0F);
        if (wounded) {
            wound(golem);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT));
        golem.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
        player.level().getServer().getPlayerList().remove(player);
        float healed = golem.getHealth() - 40.0F;
        golem.discard();
        return healed;
    }
}
