package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.minecraft.world.item.enchantment.effects.SetValue;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.AmmoToolItem;
import dev.gkissel.forgeweave.item.CrossbowItem;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Issue #1661: Infinity, and any other enchantment with an {@code ammo_use} effect, on the shortbow, the
 * longbow and the crossbow. A plain arrow is free as from a vanilla bow. A material arrow never is.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class AmmoUseGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    private static List<ItemStack> launchers(GameTestHelper helper, Player player, Holder<Enchantment> enchantment) {
        List<ItemStack> launchers = List.of(
                ToolAssembly.assemble(helper, player, STATION, ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHORTBOW.get()),
                        List.of("wood", "wood", "string")),
                ToolAssembly.assembleAtForge(helper, player, STATION,
                        ToolAssembly.entryFor(ForgeweaveItems.TOOL_LONGBOW.get()), List.of("iron", "bone", "iron", "string")),
                ToolAssembly.assembleAtForge(helper, player, STATION,
                        ToolAssembly.entryFor(ForgeweaveItems.TOOL_CROSSBOW.get()), List.of("iron", "iron", "iron", "string")));
        launchers.forEach(launcher -> launcher.enchant(enchantment, 1));
        return launchers;
    }

    private static Holder<Enchantment> infinity(GameTestHelper helper) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.INFINITY);
    }

    /** An enchantment no code knows by name that sets the cost of every kind of ammo to {@code cost}. */
    private static Holder<Enchantment> anyAmmoCosts(GameTestHelper helper, int cost) {
        return Holder.direct(Enchantment.enchantment(Enchantment.definition(
                        helper.getLevel().registryAccess().lookupOrThrow(Registries.ITEM).getOrThrow(ItemTags.BOW_ENCHANTABLE),
                        1, 1, Enchantment.constantCost(1), Enchantment.constantCost(50), 1, EquipmentSlotGroup.MAINHAND))
                .withEffect(EnchantmentEffectComponents.AMMO_USE, new SetValue(LevelBasedValue.constant(cost)))
                .build(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "gametest_ammo_cost")));
    }

    /** One full shot of {@code ammo} from the offhand. */
    private static List<AbstractArrow> shoot(GameTestHelper helper, Player player, ItemStack launcher, ItemStack ammo) {
        player.moveTo(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)));
        player.setItemInHand(InteractionHand.MAIN_HAND, launcher);
        player.setItemInHand(InteractionHand.OFF_HAND, ammo);
        AABB near = new AABB(player.position(), player.position()).inflate(4.0);
        List<AbstractArrow> shot = SpawnCapture.spawnedDuring(helper, AbstractArrow.class, near, () -> {
            if (launcher.getItem() instanceof CrossbowItem) {
                CrossbowItem.setLoaded(launcher, true);
                launcher.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            } else {
                player.startUsingItem(InteractionHand.MAIN_HAND);
                launcher.getItem().releaseUsing(launcher, helper.getLevel(), player, 0);
                player.stopUsingItem();
            }
        });
        shot.forEach(AbstractArrow::discard);
        return shot;
    }

    private static void assertShot(GameTestHelper helper, String what, List<AbstractArrow> shot, AbstractArrow.Pickup pickup,
            int left, int expectedLeft) {
        helper.assertTrue(shot.size() == 1, what + ": one arrow, got " + shot.size());
        helper.assertTrue(shot.get(0).pickup == pickup, what + ": pickup " + pickup + ", got " + shot.get(0).pickup);
        helper.assertTrue(left == expectedLeft, what + ": " + expectedLeft + " left, got " + left);
    }

    @GameTest(template = "empty")
    public static void infinityMakesOnlyPlainArrowsFree(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (ItemStack launcher : launchers(helper, player, infinity(helper))) {
            ItemStack plain = new ItemStack(Items.ARROW, 1);
            assertShot(helper, launcher + " plain", shoot(helper, player, launcher, plain),
                    AbstractArrow.Pickup.CREATIVE_ONLY, plain.getCount(), 1);
            for (Item item : List.of(Items.TIPPED_ARROW, Items.SPECTRAL_ARROW)) {
                ItemStack ammo = new ItemStack(item, 5);
                assertShot(helper, launcher + " " + item, shoot(helper, player, launcher, ammo),
                        AbstractArrow.Pickup.ALLOWED, ammo.getCount(), 4);
            }
            helper.assertTrue(shoot(helper, player, launcher, ItemStack.EMPTY).isEmpty(),
                    launcher + ": Infinity still needs one arrow");
        }
        helper.succeed();
    }

    /** The hook is asked, not the id, and a cost it raises is paid in full or the shot does not happen. */
    @GameTest(template = "empty")
    public static void anyAmmoUseEnchantmentSetsTheCost(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (ItemStack launcher : launchers(helper, player, anyAmmoCosts(helper, 0))) {
            ItemStack tipped = new ItemStack(Items.TIPPED_ARROW, 5);
            assertShot(helper, launcher + " free tipped", shoot(helper, player, launcher, tipped),
                    AbstractArrow.Pickup.CREATIVE_ONLY, tipped.getCount(), 5);
        }
        for (ItemStack launcher : launchers(helper, player, anyAmmoCosts(helper, 3))) {
            ItemStack arrows = new ItemStack(Items.ARROW, 5);
            assertShot(helper, launcher + " costing 3", shoot(helper, player, launcher, arrows),
                    AbstractArrow.Pickup.ALLOWED, arrows.getCount(), 2);
            helper.assertTrue(shoot(helper, player, launcher, arrows).isEmpty() && arrows.getCount() == 2,
                    launcher + ": 2 arrows do not pay for a shot that costs 3");
        }
        helper.succeed();
    }

    /**
     * A bone shaft splits half the shots in two. The first arrow is paid for and can be picked up, the extra one
     * never can. 24 shots per launcher miss a split once in 2^24.
     */
    @GameTest(template = "empty")
    public static void noEnchantmentMakesAMaterialArrowFree(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack arrow = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_ARROW.get()), List.of("bone", "wood", "feather"));
        for (ItemStack launcher : launchers(helper, player, anyAmmoCosts(helper, 0))) {
            boolean split = false;
            for (int attempt = 0; attempt < 24; attempt++) {
                arrow.setDamageValue(0);
                launcher.setDamageValue(0);
                List<AbstractArrow> shot = shoot(helper, player, launcher, arrow);
                helper.assertTrue(arrow.getDamageValue() == AmmoToolItem.DURABILITY_PER_AMMO,
                        launcher + ": one ammo per shot, got " + arrow.getDamageValue() + " durability");
                helper.assertTrue(shot.get(0).pickup == AbstractArrow.Pickup.ALLOWED,
                        launcher + ": the paid arrow, got " + shot.get(0).pickup);
                if (shot.size() == 2) {
                    split = true;
                    helper.assertTrue(shot.get(1).pickup == AbstractArrow.Pickup.DISALLOWED,
                            launcher + ": the extra arrow, got " + shot.get(1).pickup);
                }
            }
            helper.assertTrue(split, launcher + ": no split in 24 shots");
        }
        helper.succeed();
    }
}
