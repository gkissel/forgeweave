package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.PlateShieldItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.tool.ToolLevel;
import dev.gkissel.forgeweave.tool.ToolMaterials;

/**
 * The shield (issue #1261). Blocking is vanilla's own code reached through the
 * {@code blocks_attacks} component, so these run real blows through {@code LivingEntity#hurt} and compare
 * with a vanilla shield where the answer is meant to be the same, then cover what Forgeweave adds:
 * the grip's recovery time, Broken instead of destroyed, armor traits while raised and nothing at all
 * while lowered, and the Tool Station's assembly, repair, part exchange, modifiers and leveling.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ShieldGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    /** {@code LivingEntity#isBlocking}: a shield has to be up this many ticks before it stops anything. */
    private static final int RAISE_TICKS = 5;

    private static final float BLOW = 5.0F;

    /** {@code ServerPlayer#spawnInvulnerableTime}'s initial value, private there. Only its own tick() counts it down. */
    private static final int SPAWN_INVULNERABLE_TICKS = 60;

    // ------------------------------------------------------------------ helpers

    /** A shield built at a real Tool Station, part order grip, plate, binding. */
    private static ItemStack shield(GameTestHelper helper, Player player, String grip, String plate, String binding) {
        ItemStack stack = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHIELD.get()), List.of(grip, plate, binding));
        helper.assertTrue(stack.getItem() instanceof PlateShieldItem, "the Tool Station must build a shield, got " + stack);
        return stack;
    }

    /** A survival player in the middle of the test, facing +Z and immovable, so blows keep coming from where they were aimed. */
    private static Player defender(GameTestHelper helper) {
        return facingSouth(helper, helper.makeMockPlayer(GameType.SURVIVAL));
    }

    private static <P extends Player> P facingSouth(GameTestHelper helper, P player) {
        Vec3 pos = helper.absoluteVec(new Vec3(4.5, 2.0, 4.5));
        player.snapTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
        player.setYHeadRot(0.0F);
        player.setNoGravity(true);
        player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
        return player;
    }

    private static void raise(GameTestHelper helper, Player player, InteractionHand hand) {
        startRaising(helper, player, hand);
        tick(player, RAISE_TICKS);
        helper.assertTrue(player.isBlocking(), "a shield held up for " + RAISE_TICKS + " ticks must be blocking");
    }

    private static void startRaising(GameTestHelper helper, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        helper.assertTrue(stack.use(helper.getLevel(), player, hand) == InteractionResult.CONSUME,
                "right-clicking must raise " + stack);
    }

    private static void tick(Player player, int ticks) {
        for (int i = 0; i < ticks; i++) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.doTick(); // its tick() leaves out everything a living entity does
            } else {
                player.tick();
            }
        }
    }

    /** A zombie that never moves, {@code dz} blocks in front of (positive) or behind the defender. */
    private static Zombie zombie(GameTestHelper helper, Player defender, double dx, double dz) {
        Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(1, 2, 1));
        zombie.setNoAi(true);
        zombie.setNoGravity(true);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        zombie.snapTo(defender.getX() + dx, defender.getY(), defender.getZ() + dz);
        return zombie;
    }

    /** What one blow costs a healed defender with no invulnerability left over. */
    private static float lost(Player player, DamageSource source, float amount) {
        player.setHealth(player.getMaxHealth());
        player.damageCooldownTime = 0;
        float before = player.getHealth();
        player.hurt(source, amount);
        return before - player.getHealth();
    }

    private static void assertBlocked(GameTestHelper helper, Player player, DamageSource source, String what) {
        float lost = lost(player, source, BLOW);
        helper.assertTrue(lost == 0.0F, what + " must be blocked, cost " + lost);
    }

    private static void assertLands(GameTestHelper helper, Player player, DamageSource source, String what) {
        float lost = lost(player, source, BLOW);
        helper.assertTrue(lost > 0.0F, what + " must get past the shield");
    }

    /** The station with {@code tool} and its reagents loaded, output untaken. */
    private static ToolStationMenu load(GameTestHelper helper, Player player, ItemStack tool, ItemStack... inputs) {
        ToolStationBlockEntity station = helper.getBlockEntity(STATION, ToolStationBlockEntity.class);
        for (int i = 0; i < ToolStationMenu.INPUT_SLOTS; i++) {
            station.container().setItem(i, i == 0 ? tool : i <= inputs.length ? inputs[i - 1] : ItemStack.EMPTY);
        }
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, station);
        menu.broadcastChanges();
        return menu;
    }

    private static ItemStack output(GameTestHelper helper, Player player, ItemStack tool, ItemStack... inputs) {
        return load(helper, player, tool, inputs).getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
    }

    // ------------------------------------------------------------------ blocking

    /** The raise delay and the facing test: front half blocked, sides and back open, in either hand. */
    @GameTest(template = "empty")
    public static void theShieldBlocksTheFrontOnceRaised(GameTestHelper helper) {
        Player player = defender(helper);
        DamageSources sources = helper.getLevel().damageSources();
        Zombie front = zombie(helper, player, 0, 2);
        Zombie frontCorner = zombie(helper, player, 2, 0.5);
        Zombie backCorner = zombie(helper, player, 2, -0.5);
        Zombie behind = zombie(helper, player, 0, -2);

        for (InteractionHand hand : InteractionHand.values()) {
            player.setItemInHand(hand, shield(helper, player, "wood", "iron", "wood"));
            assertLands(helper, player, sources.mobAttack(front), "a blow on a lowered shield");

            startRaising(helper, player, hand);
            tick(player, RAISE_TICKS - 1);
            assertLands(helper, player, sources.mobAttack(front), "a blow " + (RAISE_TICKS - 1) + " ticks into the raise");
            tick(player, 1);

            assertBlocked(helper, player, sources.mobAttack(front), "a blow from the front");
            assertBlocked(helper, player, sources.mobAttack(frontCorner), "a blow from just ahead of the side");
            assertLands(helper, player, sources.mobAttack(backCorner), "a blow from just behind the side");
            assertLands(helper, player, sources.mobAttack(behind), "a blow from behind");

            player.stopUsingItem();
            assertLands(helper, player, sources.mobAttack(front), "a blow after the shield came down");
            player.setItemInHand(hand, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /** Arrows, tridents and explosions are stopped. A piercing bolt is not, as with a vanilla shield. */
    @GameTest(template = "empty")
    public static void theShieldStopsProjectilesAndExplosionsButNotAPiercingBolt(GameTestHelper helper) {
        Player player = defender(helper);
        player.setItemInHand(InteractionHand.OFF_HAND, shield(helper, player, "wood", "iron", "wood"));
        Zombie shooter = zombie(helper, player, 0, 3);
        DamageSources sources = helper.getLevel().damageSources();
        raise(helper, player, InteractionHand.OFF_HAND);

        AbstractArrow arrow = inFront(new Arrow(helper.getLevel(), shooter, new ItemStack(Items.ARROW), null), player);
        assertBlocked(helper, player, sources.arrow(arrow, shooter), "an arrow");

        ThrownTrident trident = inFront(new ThrownTrident(helper.getLevel(), shooter, new ItemStack(Items.TRIDENT)), player);
        assertBlocked(helper, player, sources.trident(trident, shooter), "a trident");

        assertBlocked(helper, player, sources.explosion(shooter, shooter), "an explosion in front");

        ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        crossbow.enchant(enchantment(helper, Enchantments.PIERCING), 1);
        AbstractArrow bolt = inFront(new Arrow(helper.getLevel(), shooter, new ItemStack(Items.ARROW), crossbow), player);
        helper.assertTrue(bolt.getPierceLevel() == 1, "the bolt must really pierce for this to test anything");
        assertLands(helper, player, sources.arrow(bolt, shooter), "a piercing bolt");
        helper.succeed();
    }

    private static <T extends Entity> T inFront(T entity, Player player) {
        entity.setPos(player.getX(), player.getEyeY(), player.getZ() + 1.0);
        return entity;
    }

    private static Holder<Enchantment> enchantment(GameTestHelper helper,
            ResourceKey<Enchantment> key) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    /** Magic, a warden's sonic boom and standing in fire bypass any shield. */
    @GameTest(template = "empty")
    public static void damageThatBypassesShieldsBypassesThisOne(GameTestHelper helper) {
        Player player = defender(helper);
        player.setItemInHand(InteractionHand.OFF_HAND, shield(helper, player, "wood", "iron", "wood"));
        Zombie source = zombie(helper, player, 0, 2);
        DamageSources sources = helper.getLevel().damageSources();
        raise(helper, player, InteractionHand.OFF_HAND);

        assertLands(helper, player, sources.magic(), "magic");
        assertLands(helper, player, sources.indirectMagic(source, source), "a spell cast from the front");
        assertLands(helper, player, sources.sonicBoom(source), "a sonic boom");
        assertLands(helper, player, sources.inFire(), "fire");
        helper.succeed();
    }

    // ------------------------------------------------------------------ durability

    /** Each blocked blow costs exactly what it costs a vanilla shield, and one under 3 damage is free. */
    @GameTest(template = "empty")
    public static void aBlockCostsWhatItCostsAVanillaShield(GameTestHelper helper) {
        Player player = defender(helper);
        Player vanilla = defender(helper);
        ItemStack ours = shield(helper, player, "wood", "iron", "wood");
        ItemStack theirs = new ItemStack(Items.SHIELD);
        player.setItemInHand(InteractionHand.OFF_HAND, ours);
        vanilla.setItemInHand(InteractionHand.OFF_HAND, theirs);
        raise(helper, player, InteractionHand.OFF_HAND);
        raise(helper, vanilla, InteractionHand.OFF_HAND);
        Zombie zombie = zombie(helper, player, 0, 2);
        DamageSource blow = helper.getLevel().damageSources().mobAttack(zombie);

        for (float amount : new float[] {1.0F, 2.9F, 3.0F, 7.5F, 18.0F}) {
            lost(player, blow, amount);
            lost(vanilla, blow, amount);
            helper.assertTrue(ours.getDamageValue() == theirs.getDamageValue(), "after a " + amount
                    + " blow expected " + theirs.getDamageValue() + " wear like a vanilla shield, got " + ours.getDamageValue());
        }
        helper.assertTrue(ours.getDamageValue() == 4 + 8 + 19, "1 + floor(damage) for the three blows of 3 or more");
        helper.succeed();
    }

    /** A shield worn through stays in the hand as Broken, comes down, and cannot be raised until repaired. */
    @GameTest(template = "empty")
    public static void aWornOutShieldBreaksButIsNeverDestroyed(GameTestHelper helper) {
        Player player = defender(helper);
        ItemStack shield = shield(helper, player, "wood", "iron", "wood");
        shield.setDamageValue(shield.getMaxDamage() - 1);
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        Zombie zombie = zombie(helper, player, 0, 2);
        DamageSource blow = helper.getLevel().damageSources().mobAttack(zombie);
        raise(helper, player, InteractionHand.OFF_HAND);

        assertBlocked(helper, player, blow, "the blow that breaks the shield");
        ItemStack held = player.getOffhandItem();
        helper.assertTrue(held.getItem() instanceof PlateShieldItem && ToolItem.isBroken(held),
                "the shield must stay in the hand as Broken, got " + held);
        helper.assertFalse(player.isBlocking(), "a Broken shield must not block");
        assertLands(helper, player, blow, "the blow after that");

        tick(player, 1);
        helper.assertFalse(player.isUsingItem(), "a Broken shield must come down");
        helper.assertTrue(held.use(helper.getLevel(), player, InteractionHand.OFF_HAND) == InteractionResult.PASS,
                "a Broken shield must not be raised");
        helper.assertFalse(held.has(DataComponents.BLOCKS_ATTACKS), "a Broken shield has no block");

        ItemStack repaired = output(helper, player, held, new ItemStack(Items.IRON_INGOT, 1));
        helper.assertTrue(repaired.getItem() instanceof PlateShieldItem && !ToolItem.isBroken(repaired),
                "the Tool Station must repair a Broken shield, got " + repaired);
        helper.assertTrue(repaired.has(DataComponents.BLOCKS_ATTACKS), "a repaired shield must block again");
        helper.succeed();
    }

    // ------------------------------------------------------------------ disabling

    /**
     * An axe knocks the shield down for its recovery time: 5 seconds with a wood grip, as vanilla, 7.5
     * with a stone one. Mobs and players both go through {@code Player#blockUsingItem}.
     */
    @GameTest(template = "empty")
    public static void anAxeDisablesTheShieldForTheGripsRecoveryTime(GameTestHelper helper) {
        assertDisabledFor(helper, "wood", 100);
        assertDisabledFor(helper, "stone", 150);
        helper.succeed();
    }

    private static void assertDisabledFor(GameTestHelper helper, String grip, int ticks) {
        Player player = defender(helper);
        ItemStack shield = shield(helper, player, grip, "iron", "wood");
        helper.assertTrue(PlateShieldItem.recoveryTicks(shield) == ticks,
                "a " + grip + " grip recovers in " + ticks + " ticks, got " + PlateShieldItem.recoveryTicks(shield));
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        Zombie zombie = zombie(helper, player, 0, 2);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        raise(helper, player, InteractionHand.OFF_HAND);

        assertBlocked(helper, player, helper.getLevel().damageSources().mobAttack(zombie), "the axe blow itself");
        helper.assertFalse(player.isUsingItem(), "an axe blow must bring the shield down");
        for (int i = 0; i < ticks - 1; i++) {
            player.getCooldowns().tick();
        }
        helper.assertTrue(player.getCooldowns().isOnCooldown(shield), "still disabled a tick before " + ticks);
        player.getCooldowns().tick();
        helper.assertFalse(player.getCooldowns().isOnCooldown(shield), "ready again after " + ticks + " ticks");
        zombie.discard();
    }

    /** Letting go on one's own starts no cooldown. */
    @GameTest(template = "empty")
    public static void loweringTheShieldCostsNoRecovery(GameTestHelper helper) {
        Player player = defender(helper);
        ItemStack shield = shield(helper, player, "stone", "iron", "wood");
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        raise(helper, player, InteractionHand.OFF_HAND);
        player.releaseUsingItem();
        helper.assertFalse(player.getCooldowns().isOnCooldown(shield), "only a disable starts the cooldown");
        helper.succeed();
    }

    // ------------------------------------------------------------------ traits

    /**
     * Rose gold's armor trait is movement speed. It comes with the raise and leaves with it, whether
     * the shield is lowered, swapped out or disabled, and a lowered shield grants nothing.
     */
    @GameTest(template = "empty")
    public static void attributeTraitsLastOnlyWhileTheShieldIsRaised(GameTestHelper helper) {
        Player player = defender(helper);
        double bare = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        ItemStack shield = shield(helper, player, "wood", "rose_gold", "wood");
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        tick(player, 2);
        assertSpeed(helper, player, bare, "a lowered shield");

        raise(helper, player, InteractionHand.OFF_HAND);
        helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) > bare, "swiftward must work while raised");
        player.releaseUsingItem();
        assertSpeed(helper, player, bare, "a shield just lowered");

        raise(helper, player, InteractionHand.OFF_HAND);
        player.setItemInHand(InteractionHand.OFF_HAND, shield(helper, player, "wood", "stone", "wood"));
        tick(player, 1);
        assertSpeed(helper, player, bare, "a shield swapped for another mid-block");
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        tick(player, 1);
        helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) > bare, "a shield swapped in mid-block must work");

        // The inventory screen's click: it empties the very stack that is being used.
        shield = player.getInventory().removeItem(Inventory.SLOT_OFFHAND, 1);
        tick(player, 1);
        assertSpeed(helper, player, bare, "a shield picked up mid-block");

        player.stopUsingItem();
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        raise(helper, player, InteractionHand.OFF_HAND);
        player.getItemBlockingWith().get(DataComponents.BLOCKS_ATTACKS)
                .disable(helper.getLevel(), player, Weapon.AXE_DISABLES_BLOCKING_FOR_SECONDS, player.getItemBlockingWith());
        assertSpeed(helper, player, bare, "a shield knocked down");
        helper.succeed();
    }

    private static void assertSpeed(GameTestHelper helper, Player player, double expected, String what) {
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        helper.assertTrue(Math.abs(speed - expected) < 1.0E-6, what + " must grant no speed: " + expected + " -> " + speed);
    }

    /**
     * Cobalt's armor trait is melee protection, worth 3 points on a worn piece. Lowered, it takes
     * nothing off; raised, it softens the blow from behind that the block itself cannot stop.
     */
    @GameTest(template = "empty")
    public static void defenseTraitsIgnoreTheBlowWhileTheShieldIsLowered(GameTestHelper helper) {
        Player player = defender(helper);
        Zombie behind = zombie(helper, player, 0, -2);
        DamageSource blow = helper.getLevel().damageSources().mobAttack(behind);
        float bare = lost(player, blow, BLOW);

        player.setItemInHand(InteractionHand.OFF_HAND, shield(helper, player, "cobalt", "cobalt", "cobalt"));
        float lowered = lost(player, blow, BLOW);
        helper.assertTrue(lowered == bare, "a lowered shield must not soften a blow: " + bare + " -> " + lowered);

        raise(helper, player, InteractionHand.OFF_HAND);
        float raised = lost(player, blow, BLOW);
        helper.assertTrue(raised < bare, "melee protection must work while raised: " + bare + " -> " + raised);
        helper.succeed();
    }

    /** Held in either hand, the shield changes no attack: it has no damage, speed or on-hit trait to give. */
    @GameTest(template = "empty")
    public static void theShieldAddsNothingToAnAttack(GameTestHelper helper) {
        Player player = defender(helper);
        float bare = punch(helper, player);
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack shield = shield(helper, player, "flint", "steel", "manyullyn");
            player.setItemInHand(hand, shield);
            tick(player, 2);
            float held = punch(helper, player);
            helper.assertTrue(Math.abs(held - bare) < 1.0E-4, "a shield in the " + hand + " changed a punch: "
                    + bare + " -> " + held);
            helper.assertTrue(shield.getDamageValue() == 0, "a punch must not wear the shield");
            player.setItemInHand(hand, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /** One fully charged punch at a fresh zombie. */
    private static float punch(GameTestHelper helper, Player player) {
        LivingEntity target = zombie(helper, player, 0, 1.5);
        float before = target.getHealth();
        tick(player, 20);
        player.attack(target);
        float dealt = before - target.getHealth();
        target.discard();
        return dealt;
    }

    // ------------------------------------------------------------------ the Tool Station

    /** Durability from all three parts doubled, and each slot's material where it belongs. */
    @GameTest(template = "empty")
    public static void theToolStationBuildsAShieldFromThreeParts(GameTestHelper helper) {
        Player player = defender(helper);
        ItemStack wood = shield(helper, player, "wood", "wood", "wood");
        ItemStack iron = shield(helper, player, "wood", "iron", "wood");
        helper.assertTrue(wood.getMaxDamage() < new ItemStack(Items.SHIELD).getMaxDamage()
                        && iron.getMaxDamage() > new ItemStack(Items.SHIELD).getMaxDamage(),
                "an all-wood shield sits under vanilla's 336 and an iron-plated one over it, got "
                        + wood.getMaxDamage() + " and " + iron.getMaxDamage());
        helper.assertTrue(List.of(id("wood"), id("iron"), id("wood"))
                        .equals(iron.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()).parts()),
                "grip, plate, binding in slot order, got " + iron.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()));
        List<Identifier> traits = iron.get(ForgeweaveDataComponents.TRAITS.get());
        helper.assertTrue(traits.contains(id("projectile_protection")) && !traits.contains(id("magnetic2")),
                "iron must give its armor trait, not its tool-head one, got " + traits);
        helper.assertTrue(player.getEquipmentSlotForItem(iron) == EquipmentSlot.OFFHAND, "mobs and dispensers equip it offhand");
        helper.succeed();
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    /** A new plate changes durability and traits and a new grip changes recovery, and damage carries over. */
    @GameTest(template = "empty")
    public static void partsSwapAtTheToolStation(GameTestHelper helper) {
        Player player = defender(helper);
        ItemStack shield = shield(helper, player, "wood", "iron", "wood");
        shield.setDamageValue(10);

        ItemStack plated = output(helper, player, shield.copy(),
                ToolAssembly.part(ForgeweaveItems.PART_LARGE_PLATE.get(), "cobalt"));
        helper.assertTrue(plated.getItem() instanceof PlateShieldItem && plated.getMaxDamage() > shield.getMaxDamage()
                        && plated.getDamageValue() == 10,
                "a cobalt plate must raise durability and keep the wear, got " + plated);
        helper.assertTrue(plated.get(ForgeweaveDataComponents.TRAITS.get()).contains(id("melee_protection")),
                "cobalt's armor trait must arrive with the plate");

        ItemStack gripped = output(helper, player, shield.copy(),
                ToolAssembly.part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "stone"));
        helper.assertTrue(PlateShieldItem.recoveryTicks(shield) == 100 && PlateShieldItem.recoveryTicks(gripped) == 150,
                "a stone grip must slow recovery to 150 ticks, got " + PlateShieldItem.recoveryTicks(gripped));
        helper.succeed();
    }

    /** Durability and defense modifiers go on, attack ones are refused with a reason. */
    @GameTest(template = "empty")
    public static void theToolStationTakesDefensiveModifiersAndRefusesAttackOnes(GameTestHelper helper) {
        Player player = defender(helper);
        ItemStack shield = shield(helper, player, "wood", "iron", "wood");

        ItemStack diamond = output(helper, player, shield.copy(), new ItemStack(Items.DIAMOND));
        helper.assertTrue(ForgeweaveModifiers.entry(diamond, id("diamond")) != null
                        && diamond.getMaxDamage() > shield.getMaxDamage(), "diamond must add durability, got " + diamond);

        ToolStationMenu refused = load(helper, player, shield.copy(), new ItemStack(Items.QUARTZ));
        helper.assertTrue(refused.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty() && refused.rejection() != null,
                "sharpness has nothing to act on and must be refused, got "
                        + refused.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());
        helper.succeed();
    }

    /** A material a pack has since removed: the shield still blocks, with vanilla's recovery. */
    @GameTest(template = "empty")
    public static void aShieldOfAnUnknownMaterialStillBlocks(GameTestHelper helper) {
        Player player = defender(helper);
        ItemStack shield = shield(helper, player, "stone", "iron", "wood");
        shield.set(ForgeweaveDataComponents.TOOL_MATERIALS.get(),
                new ToolMaterials(id("gone"), Optional.of(id("gone")), Optional.of(id("gone")),
                        List.of(id("gone"), id("gone"), id("gone"))));
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        helper.assertTrue(PlateShieldItem.recoveryTicks(shield) == PlateShieldItem.VANILLA_RECOVERY_TICKS,
                "an unknown grip recovers like vanilla");
        raise(helper, player, InteractionHand.OFF_HAND);
        assertBlocked(helper, player,
                helper.getLevel().damageSources().mobAttack(zombie(helper, player, 0, 2)), "a blow from the front");
        helper.succeed();
    }

    // ------------------------------------------------------------------ leveling

    /** XP is what the blow would have dealt, and only for a blocked one that wore the shield. */
    @GameTest(template = "empty")
    public static void blockingARealBlowLevelsTheShield(GameTestHelper helper) {
        ServerPlayer player = facingSouth(helper, helper.makeMockServerPlayerInLevel());
        player.setGameMode(GameType.SURVIVAL);
        for (int i = 0; i < SPAWN_INVULNERABLE_TICKS; i++) {
            player.tick();
        }
        ItemStack shield = shield(helper, player, "wood", "cobalt", "wood");
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        Zombie front = zombie(helper, player, 0, 2);
        Zombie behind = zombie(helper, player, 0, -2);
        Player rival = facingSouth(helper, helper.makeMockPlayer(GameType.SURVIVAL));
        rival.setPos(front.position());
        DamageSources sources = helper.getLevel().damageSources();

        assertLands(helper, player, sources.mobAttack(front), "a blow on a lowered shield");
        assertXp(helper, player, 0, "a lowered shield");

        raise(helper, player, InteractionHand.OFF_HAND);
        assertBlocked(helper, player, sources.mobAttack(front), "a blow from the front");
        assertXp(helper, player, 5, "a blocked blow of 5");
        lost(player, sources.mobAttack(front), 2.0F);
        assertXp(helper, player, 5, "a blow too weak to wear the shield");
        assertLands(helper, player, sources.mobAttack(behind), "a blow from behind");
        assertXp(helper, player, 5, "a blow the shield did not stop");
        // The GameTest server has PvP off, and a blow it refuses would prove nothing: the shield has to wear.
        int worn = shield.getDamageValue();
        lost(player, sources.playerAttack(rival), BLOW);
        helper.assertTrue(shield.getDamageValue() > worn, "another player's blow must be blocked and wear the shield");
        assertXp(helper, player, 5, "another player's blow");
        lost(player, sources.thorns(front), BLOW);
        assertXp(helper, player, 5, "thorns");
        helper.succeed();
    }

    private static void assertXp(GameTestHelper helper, Player player, int expected, String after) {
        int xp = ToolLevel.of(player.getOffhandItem()).xp();
        helper.assertTrue(xp == expected, "after " + after + " expected " + expected + " XP, got " + xp);
    }
}
