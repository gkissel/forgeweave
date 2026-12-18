package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * {@code combat.ArmorOverflow} through real blows: a set below, at and above vanilla's 30 armor and 20
 * toughness, with and without penetration and Protection IV. Every expected number is worked out from
 * the formula by hand, so a change to the curve has to change this file.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ArmorOverflowGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    /** What a full set of Protection IV lets through: 16 points at 4% each. */
    private static final float PROTECTION_IV_SET = 1.0F - 16.0F / 25.0F;

    private static final List<EquipmentSlot> SLOTS =
            List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    /**
     * A 200-health zombie in four Forgeweave pieces that add up to {@code armor} and {@code toughness}. The
     * same totals go on the attributes' base values, because worn items only reach them on the next tick.
     */
    private static Zombie target(GameTestHelper helper, float armor, float toughness) {
        Zombie target = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 2, 2));
        target.setNoAi(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        target.setHealth(200);
        target.getAttribute(Attributes.ARMOR).setBaseValue(armor);
        target.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(toughness);
        List<ItemStack> pieces = List.of(new ItemStack(ForgeweaveItems.ARMOR_HELMET.get()),
                new ItemStack(ForgeweaveItems.ARMOR_CHESTPLATE.get()),
                new ItemStack(ForgeweaveItems.ARMOR_LEGGINGS.get()),
                new ItemStack(ForgeweaveItems.ARMOR_BOOTS.get()));
        for (int i = 0; i < pieces.size(); i++) {
            pieces.get(i).set(ForgeweaveDataComponents.ARMOR_STATS.get(),
                    new ArmorStats(armor / 4, toughness / 4, 0.0F, 100));
            target.setItemSlot(SLOTS.get(i), pieces.get(i));
        }
        return target;
    }

    private static Zombie withProtectionIv(GameTestHelper helper, Zombie target) {
        var protection = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.PROTECTION);
        SLOTS.forEach(slot -> target.getItemBySlot(slot).enchant(protection, 4));
        return target;
    }

    private static void assertTaken(GameTestHelper helper, String what, Zombie target, DamageSource source,
            float blow, float expected) {
        float before = target.getHealth();
        target.hurt(source, blow);
        float taken = before - target.getHealth();
        target.discard();
        helper.assertTrue(Math.abs(expected - taken) < 0.01F, what + ": expected " + expected + ", took " + taken);
    }

    /** Anything that respects armor and names no weapon; {@code generic} skips armor in 1.21.1. */
    private static DamageSource armorable(GameTestHelper helper) {
        return helper.getLevel().damageSources().cactus();
    }

    @GameTest(template = "empty")
    public static void belowAndAtTheLimitsVanillaDecides(GameTestHelper helper) {
        assertTaken(helper, "28/8 against 10", target(helper, 28, 8), armorable(helper), 10, 2.0F);
        assertTaken(helper, "28/8 against 40", target(helper, 28, 8), armorable(helper), 40, 11.2F);
        assertTaken(helper, "30/20 against 10", target(helper, 30, 20), armorable(helper), 10, 2.0F);
        assertTaken(helper, "30/20 against 100", target(helper, 30, 20), armorable(helper), 100, 37.143F);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pointsPastTheLimitsCloseHalfTheGap(GameTestHelper helper) {
        // 10 effective points: halfway from vanilla's 20% to the ceiling's 8%, and from 37.1% to 8%.
        assertTaken(helper, "40/20 against 10", target(helper, 40, 20), armorable(helper), 10, 1.4F);
        assertTaken(helper, "40/20 against 100", target(helper, 40, 20), armorable(helper), 100, 22.571F);
        helper.succeed();
    }

    /** Focused ignores 15% of 40 points: six of the ten past the limit, none of the thirty under it. */
    @GameTest(template = "empty")
    public static void penetrationSpendsTheOverflowFirst(GameTestHelper helper) {
        ItemStack sword = ToolAssembly.assembleAt(helper, helper.makeMockPlayer(GameType.SURVIVAL), STATION,
                ForgeweaveBlocks.TOOL_STATION.get(), ToolAssembly.entryOf(ToolConstants.BROADSWORD),
                List.of("iron", "iron", "iron"));
        sword.set(ForgeweaveDataComponents.TRAITS.get(),
                List.of(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "focused")));
        Zombie attacker = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        attacker.setNoAi(true);
        attacker.setItemSlot(EquipmentSlot.MAINHAND, sword);
        DamageSource source = helper.getLevel().damageSources().mobAttack(attacker);
        assertTaken(helper, "Focused on 40/20", target(helper, 40, 20), source, 10, 1.657F);
        // 15% of 32 is 4.8: the two spare points go, then 2.8 of the thirty. 27.2 - 10/7 is still over 20.
        assertTaken(helper, "Focused on 32/20", target(helper, 32, 20), source, 10, 2.0F);
        attacker.discard();
        helper.succeed();
    }

    /** Protection IV on 30 armor already blocks 92.8% of a small blow, so the overflow adds nothing there. */
    @GameTest(template = "empty")
    public static void theCeilingCoversArmorAndProtectionTogether(GameTestHelper helper) {
        assertTaken(helper, "Protection IV on 30/20 against 10", withProtectionIv(helper, target(helper, 30, 20)),
                armorable(helper), 10, 2.0F * PROTECTION_IV_SET);
        assertTaken(helper, "Protection IV on 40/20 against 10", withProtectionIv(helper, target(helper, 40, 20)),
                armorable(helper), 10, 2.0F * PROTECTION_IV_SET);
        assertTaken(helper, "Protection IV on 40/20 against 100", withProtectionIv(helper, target(helper, 40, 20)),
                armorable(helper), 100, 22.571F * PROTECTION_IV_SET);
        // 400 spare points would let 3% through; the ceiling stops them at 8%.
        assertTaken(helper, "Protection IV on 430/20 against 100", withProtectionIv(helper, target(helper, 430, 20)),
                armorable(helper), 100, 8.0F);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void brokenPiecesAndOtherArmorNeverOverflow(GameTestHelper helper) {
        Zombie broken = target(helper, 40, 20);
        broken.getItemBySlot(EquipmentSlot.HEAD).set(ForgeweaveDataComponents.BROKEN.get(), true);
        broken.getItemBySlot(EquipmentSlot.FEET).set(ForgeweaveDataComponents.BROKEN.get(), true);
        assertTaken(helper, "two Broken pieces", broken, armorable(helper), 10, 2.0F);

        Zombie foreign = target(helper, 40, 20);
        SLOTS.forEach(slot -> foreign.setItemSlot(slot, ItemStack.EMPTY));
        assertTaken(helper, "40 armor from somewhere else", foreign, armorable(helper), 10, 2.0F);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void damageThatBypassesArmorStillDoes(GameTestHelper helper) {
        assertTaken(helper, "magic", target(helper, 40, 20), helper.getLevel().damageSources().magic(), 10, 10.0F);
        helper.succeed();
    }

    /** The whole chain on shipped items: heavy truesteel off the Tool Forge, worn and ticked by a player. */
    @GameTest(template = "empty")
    public static void aHeavyTruesteelSetGoesPastTheLimit(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (int i = 0; i < SLOTS.size(); i++) {
            ItemStack piece = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_FORGE.get(),
                    ToolAssembly.entryOf(ToolConstants.HEAVY_ARMOR.get(i)), List.of("truesteel", "truesteel", "truesteel"));
            piece.remove(ForgeweaveDataComponents.TRAITS.get());
            player.setItemSlot(SLOTS.get(i), piece);
        }
        player.tick();
        helper.assertTrue(player.getAttributeValue(Attributes.ARMOR) == 30.0,
                "vanilla's attribute must stay capped, got " + player.getAttributeValue(Attributes.ARMOR));
        player.setHealth(player.getMaxHealth());
        player.invulnerableTime = 0;
        player.hurt(armorable(helper), 10);
        float taken = player.getMaxHealth() - player.getHealth();
        // 2.2 spare points close 2.2/12.2 of the gap between 20% and 8%.
        helper.assertTrue(Math.abs(taken - 1.784F) < 0.01F, "expected 1.784, took " + taken);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theConfigSwitchesItOff(GameTestHelper helper) {
        ForgeweaveConfig.ARMOR_OVERFLOW.set(false);
        try {
            assertTaken(helper, "40/20 with armorOverflow off", target(helper, 40, 20), armorable(helper), 10, 2.0F);
        } finally {
            ForgeweaveConfig.ARMOR_OVERFLOW.set(true);
        }
        helper.succeed();
    }

    private ArmorOverflowGameTests() {}
}
