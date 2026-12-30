package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.combat.CombatSeams;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.entity.ForgeweaveEntities;
import dev.gkissel.forgeweave.entity.IndestructibleItemEntity;
import dev.gkissel.forgeweave.entity.ShurikenEntity;
import dev.gkissel.forgeweave.entity.ThrownToolEntity;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.item.TridentItem;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.GrantedEnchantments;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.DamageXpLedger;
import dev.gkissel.forgeweave.tool.ToolLevel;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * Issue #1326's trident: what it assembles into, the jab, the throw, and above all that a thrown one is
 * always in exactly one place, whatever happens to its thrower, its chunk or its dimension.
 *
 * <p>Nobody ticks a mock player the way a client would, so a test calls {@code playerTouch} itself. Damage is
 * read off an iron golem, 100 health and no armor.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class TridentGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final BlockPos TARGET = new BlockPos(3, 2, 6);
    private static final List<String> IRON = List.of("iron", "iron", "iron", "iron");
    private static final float TOLERANCE = 0.01F;
    /** An iron throw: the heads' 4 attack plus 4. */
    private static final float IRON_THROW = 8.0F;

    // ------------------------------------------------------------------------------- the tool

    /** Iron: 3.5 attack on the player's own 1, 1.3 jabs a second, 1.5 blocks more reach, and 396 durability. */
    @GameTest(template = "empty")
    public static void anIronTridentsNumbers(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_TRIDENT.get()), IRON).isEmpty(), "the Tool Station must refuse a trident");
        ItemStack trident = trident(helper, player);
        helper.assertTrue(trident.is(ForgeweaveItems.TOOL_TRIDENT.get()), "the Tool Forge must build a trident, got " + trident);
        near(helper, 3.5, modifier(trident, Attributes.ATTACK_DAMAGE), "attack damage");
        near(helper, 1.3 - 4.0, modifier(trident, Attributes.ATTACK_SPEED), "attack speed");
        near(helper, 1.5, modifier(trident, Attributes.ENTITY_INTERACTION_RANGE), "reach");
        near(helper, IRON_THROW, ((TridentItem) trident.getItem()).throwDamage(trident), "throw damage");
        helper.assertValueEqual(trident.getMaxDamage(), 396, "durability");
        helper.assertTrue(trident.is(Tags.Items.TOOLS_TRIDENT) && trident.is(Tags.Items.MELEE_WEAPON_TOOLS)
                && trident.is(Tags.Items.RANGED_WEAPON_TOOLS), "it belongs where vanilla's trident is, and with the melee weapons");
        helper.succeed();
    }

    /** A jab deals the attack stat, 20% less within 1 block and 20% more in water, and hits only its target. */
    @GameTest(template = "empty")
    public static void aJabIsWeakerUpCloseAndStrongerInWater(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        IronGolem golem = golem(helper);
        IronGolem behind = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, TARGET);
        stand(player, golem, 3.0);
        near(helper, 4.5, jab(player, golem), "a dry jab");
        near(helper, 0.0, lost(behind), "what the one behind it lost");
        stand(player, golem, 0.5);
        near(helper, 4.5 - 0.9, jab(player, golem), "a jab within 1 block");
        stand(player, golem, 3.0);
        helper.setBlock(TARGET, Blocks.WATER);
        golem.baseTick();
        helper.assertTrue(golem.isInWaterOrRain(), "the golem must be wet by now");
        near(helper, 5.4, jab(player, golem), "a jab at a wet target");
        helper.succeed();
    }

    /** The faster jab comes with the holder's own feet in water, and goes with either the water or the trident. */
    @GameTest(template = "empty")
    public static void aWetHolderJabsFaster(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        double dry = player.getAttributeValue(Attributes.ATTACK_SPEED);
        helper.setBlock(TARGET, Blocks.WATER);
        player.snapTo(helper.absoluteVec(Vec3.atBottomCenterOf(TARGET)));
        player.baseTick();
        TridentItem.onPlayerTick(new PlayerTickEvent.Post(player));
        near(helper, dry + 0.2, player.getAttributeValue(Attributes.ATTACK_SPEED), "attack speed in water");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        TridentItem.onPlayerTick(new PlayerTickEvent.Post(player));
        near(helper, dry, player.getAttributeValue(Attributes.ATTACK_SPEED), "attack speed with a stick");
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- the throw

    /** It leaves the hand, hits for its flat damage, and has cost 1 durability when it is picked up. */
    @GameTest(template = "empty")
    public static void aThrowLeavesTheHandAndComesBackOnce(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ThrownToolEntity thrown = throwIt(helper, player);
        helper.assertTrue(tridents(player) == 0, "a thrown trident must be out of the inventory");
        IronGolem golem = golem(helper);
        hit(thrown, golem);
        near(helper, IRON_THROW, lost(golem), "throw damage");
        helper.assertValueEqual(thrown.tool().getDamageValue(), 1, "durability used by a throw");
        hit(thrown, golem);
        helper.assertValueEqual(thrown.tool().getDamageValue(), 1, "durability used, whatever else it touches");
        land(thrown);
        thrown.playerTouch(player);
        helper.assertTrue(thrown.isRemoved() && tridents(player) == 1, "picking it up must give back exactly 1");
        thrown.playerTouch(player);
        helper.assertTrue(tridents(player) == 1, "touching it again must give nothing");
        helper.succeed();
    }

    /** For its first two ticks the thrower's own camera does not draw it. Somebody 10 blocks away sees it at once. */
    @GameTest(template = "empty")
    public static void aFreshThrowIsNotInTheThrowersFace(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ThrownToolEntity thrown = throwIt(helper, player);
        Vec3 eye = player.getEyePosition();
        helper.assertFalse(thrown.shouldRender(eye.x, eye.y, eye.z), "it must not be drawn at the thrower's eyes");
        helper.assertTrue(thrown.shouldRender(eye.x + 10.0, eye.y, eye.z), "others must see it");
        thrown.tickCount = 2;
        helper.assertTrue(thrown.shouldRender(eye.x, eye.y, eye.z), "from the third tick on everybody must");
        thrown.discard();
        helper.succeed();
    }

    /** Sharpness is on the jab alone, and what else raises the attack stat is on both. */
    @GameTest(template = "empty")
    public static void sharpnessIsNotOnTheThrow(GameTestHelper helper) {
        ItemStack trident = trident(helper, helper.makeMockPlayer(GameType.SURVIVAL));
        ToolItem item = (ToolItem) trident.getItem();
        trident.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("sharpness"), 72)));
        helper.assertTrue(item.attackDamage(trident) > 3.6F, "Sharpness must raise the jab");
        near(helper, IRON_THROW, ((TridentItem) item).throwDamage(trident), "throw damage with Sharpness");
        trident.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("diamond"), 1)));
        near(helper, IRON_THROW + 1.0, ((TridentItem) item).throwDamage(trident), "throw damage with a diamond");
        helper.succeed();
    }

    /** Let go too soon, Broken, or refused by the level: it stays in the hand and costs nothing. */
    @GameTest(template = "empty")
    public static void whatCannotBeThrownStaysInTheHand(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        ForgeweaveInnates.TRIDENT_THROW.onRelease(held, helper.getLevel(), player, ForgeweaveInnates.TRIDENT_THROW.windUpTicks() - 1);
        helper.assertTrue(player.getMainHandItem() == held, "9 ticks are not enough to throw it");

        Consumer<EntityJoinLevelEvent> refuse = event -> {
            if (event.getEntity() instanceof ThrownToolEntity thrown && thrown.owner.matches(player)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent.class, refuse);
        try {
            release(helper, player);
        } finally {
            NeoForge.EVENT_BUS.unregister(refuse);
        }
        helper.assertTrue(player.getMainHandItem() == held && held.getDamageValue() == 0,
                "a throw another mod refuses must leave the trident in the hand as it was");

        held.set(ForgeweaveDataComponents.BROKEN.get(), true);
        helper.assertFalse(held.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).consumesAction(),
                "a Broken trident must not wind up");
        release(helper, player);
        helper.assertTrue(player.getMainHandItem() == held, "a Broken trident must not be thrown");
        helper.succeed();
    }

    /** The throw that wears it out still counts, and what lands is a Broken trident rather than nothing. */
    @GameTest(template = "empty")
    public static void theLastThrowHitsAndLeavesABrokenTrident(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        held.setDamageValue(held.getMaxDamage() - 2);
        ThrownToolEntity thrown = throwIt(helper, player);
        IronGolem golem = golem(helper);
        hit(thrown, golem);
        near(helper, IRON_THROW, lost(golem), "the last throw");
        helper.assertTrue(ToolItem.isBroken(thrown.tool()), "it must be Broken now");
        land(thrown);
        thrown.playerTouch(player);
        helper.assertTrue(tridents(player) == 1, "and still be there to pick up");
        helper.succeed();
    }

    /** Traits and modifiers of the thrown trident work on its hit, and what they save is saved on it. */
    @GameTest(template = "empty")
    public static void itsOwnModifiersRideTheThrow(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        player.getMainHandItem().set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("fiery"), 25)));
        ItemStack twin = trident(helper, helper.makeMockPlayer(GameType.SURVIVAL));
        ThrownToolEntity thrown = throwIt(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, twin);
        IronGolem golem = golem(helper);
        hit(thrown, golem);
        helper.assertTrue(golem.getRemainingFireTicks() > 0, "the thrown trident's Fiery must set the target on fire");
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- XP

    /** With another trident just like it in the hand, the one that flew gets the XP. */
    @GameTest(template = "empty")
    public static void theThrownTwinEarnsTheXp(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack twin = player.getMainHandItem().copy();
        ThrownToolEntity thrown = throwIt(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, twin);
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, TARGET);
        pig.setHealth(1.0F);
        hit(thrown, pig);
        helper.assertTrue(pig.isDeadOrDying(), "the throw must kill the pig");
        helper.assertValueEqual(ToolLevel.of(thrown.tool()).xp(), 8, "XP on the thrown trident");
        helper.assertValueEqual(ToolLevel.of(twin).xp(), 0, "XP on the one in the hand");
        helper.succeed();
    }

    /** What a throw did to a mob that dies later is paid to the trident even if it is still out. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bankedXpFindsATridentStillOut(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ThrownToolEntity thrown = throwIt(helper, player);
        IronGolem golem = golem(helper);
        hit(thrown, golem);
        thrown.setDeltaMovement(Vec3.ZERO);
        thrown.setNoGravity(true);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        ThrownToolEntity.find(helper.getLevel().getServer(), DamageXpLedger.toolId(thrown.tool())) == thrown,
                        "the level must know the thrown trident"))
                .thenExecute(() -> {
                    golem.kill(helper.getLevel());
                    helper.assertValueEqual(ToolLevel.of(thrown.tool()).xp(), 8, "XP banked by the throw");
                })
                .thenSucceed();
    }

    /** What a kill's own experience is worth is up to the weapon that flew, not to what the thrower holds by then. */
    @GameTest(template = "empty")
    public static void theWeaponThatFlewCountsForTheKill(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        player.getMainHandItem().set(ForgeweaveDataComponents.TRAITS.get(), List.of(id("established")));
        ThrownToolEntity thrown = throwIt(helper, player);
        ItemStack held = trident(helper, helper.makeMockPlayer(GameType.SURVIVAL));
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, TARGET);
        pig.setHealth(1.0F);
        hit(thrown, pig);
        helper.assertTrue(pig.isDeadOrDying(), "the throw must kill the pig");
        List<ItemStack> weapons = CombatSeams.killWeapons(pig, player);
        helper.assertTrue(weapons.size() == 1 && ForgeweaveTraits.has(weapons.getFirst(), ForgeweaveTraits.ESTABLISHED),
                "the thrown trident must count, got " + weapons);

        ItemStack shuriken = new ItemStack(ForgeweaveItems.TOOL_SHURIKEN.get());
        shuriken.set(ForgeweaveDataComponents.TOOL_STATS.get(), held.get(ForgeweaveDataComponents.TOOL_STATS.get()));
        ShurikenEntity flying = new ShurikenEntity(ForgeweaveEntities.SHURIKEN.get(), helper.getLevel(), player, shuriken);
        LivingEntity other = helper.spawnWithNoFreeWill(EntityTypes.PIG, TARGET);
        other.hurt(other.damageSources().arrow(flying, player), 100.0F);
        helper.assertTrue(other.isDeadOrDying(), "the shuriken must kill the other pig");
        weapons = CombatSeams.killWeapons(other, player);
        helper.assertTrue(weapons.size() == 1 && weapons.getFirst().is(ForgeweaveItems.TOOL_SHURIKEN.get()),
                "the shuriken must count, got " + weapons);
        helper.succeed();
    }

    /** The index that finds a trident for its XP follows it: from the throw, into a save and back, and out of the world. */
    @GameTest(template = "empty")
    public static void theIndexKnowsWhatIsOut(GameTestHelper helper) {
        ThrownToolEntity thrown = throwIt(helper, holder(helper));
        MinecraftServer server = helper.getLevel().getServer();
        UUID id = DamageXpLedger.toolId(thrown.tool());
        helper.assertTrue(ThrownToolEntity.find(server, id) == thrown, "a thrown trident must be known at once");
        CompoundTag tag = saved(thrown);
        thrown.discard();
        helper.assertTrue(ThrownToolEntity.find(server, id) == null, "and forgotten when it is gone");
        ThrownToolEntity loaded = loaded(helper, tag);
        helper.getLevel().addFreshEntity(loaded);
        helper.assertTrue(ThrownToolEntity.find(server, id) == loaded, "and known again when it is loaded");
        loaded.discard();
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- where it goes

    /** Loyalty flies it back from where it landed. A full inventory keeps it out until there is room. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void loyaltyBringsItBackOnceThereIsRoom(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        loyal(helper, player.getMainHandItem(), 3);
        ThrownToolEntity thrown = throwIt(helper, player);
        thrown.snapTo(helper.absoluteVec(new Vec3(3.5, 3.0, 6.5)));
        fill(player);
        hit(thrown, golem(helper));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(thrown.isNoPhysics() && thrown.distanceTo(player) < 2.5F,
                        "it must fly home, now " + thrown.distanceTo(player) + " blocks away"))
                .thenExecute(() -> {
                    thrown.playerTouch(player);
                    helper.assertTrue(!thrown.isRemoved() && tridents(player) == 0, "no room: it must stay in the world");
                    player.getInventory().setItem(20, ItemStack.EMPTY);
                    thrown.playerTouch(player);
                    helper.assertTrue(thrown.isRemoved() && tridents(player) == 1, "with room it must be back, once");
                })
                .thenSucceed();
    }

    /** One nobody picks up is still there after an hour, where vanilla's is gone in a minute. */
    @GameTest(template = "empty")
    public static void aLandedOneNeverDespawns(GameTestHelper helper) {
        ThrownToolEntity thrown = throwIt(helper, holder(helper));
        land(thrown);
        for (int tick = 0; tick < 72000; tick++) {
            thrown.tickDespawn();
        }
        helper.assertFalse(thrown.isRemoved(), "a landed trident must never despawn");
        thrown.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        for (int tick = 0; tick < 1200; tick++) {
            thrown.tickDespawn();
        }
        helper.assertTrue(thrown.isRemoved(), "the copy a creative player threw must");
        helper.succeed();
    }

    /** Below the world, Loyalty turns it around. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void loyaltyBringsItBackFromTheVoid(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        loyal(helper, player.getMainHandItem(), 3);
        ThrownToolEntity thrown = throwIt(helper, player);
        sink(helper, thrown, player);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(thrown.distanceTo(player) < 2.5F,
                        "it must fly home from the void, now " + thrown.position()))
                .thenExecute(() -> {
                    thrown.playerTouch(player);
                    helper.assertTrue(tridents(player) == 1, "and be caught");
                    helper.assertValueEqual(player.getInventory().getSelectedItem().getDamageValue(), 1,
                            "durability used by a throw into the void");
                })
                .thenSucceed();
    }

    /** Without Loyalty the void gives it back as an item, where the thrower stood. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void theVoidDropsItWhereItWasThrownFrom(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        Vec3 stood = player.position();
        ThrownToolEntity thrown = throwIt(helper, player);
        List<IndestructibleItemEntity> dropped = SpawnCapture.spawnedDuring(helper, IndestructibleItemEntity.class,
                () -> {
                    sink(helper, thrown, player);
                    thrown.tick();
                });
        helper.assertTrue(thrown.isRemoved(), "the void must have taken the entity");
        assertDropped(helper, dropped);
        helper.assertTrue(dropped.getFirst().position().distanceTo(stood) < 0.5,
                "it must lie where it was thrown from, got " + dropped.getFirst().position());
        helper.succeed();
    }

    /** Its thrower dead, one on its way home drops as an item, once. */
    @GameTest(template = "empty")
    public static void itDropsWhenItsThrowerDies(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        loyal(helper, player.getMainHandItem(), 1);
        ThrownToolEntity thrown = throwIt(helper, player);
        thrown.snapTo(helper.absoluteVec(new Vec3(3.5, 3.0, 6.5)));
        hit(thrown, golem(helper));
        player.setHealth(0.0F);
        List<IndestructibleItemEntity> dropped = SpawnCapture.spawnedDuring(helper, IndestructibleItemEntity.class,
                () -> {
                    thrown.tick();
                    thrown.tick();
                });
        helper.assertTrue(thrown.isRemoved(), "the entity must be gone");
        assertDropped(helper, dropped);
        helper.succeed();
    }

    /** Its thrower in another dimension, it waits where it is, and nobody else can take it meanwhile. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void itWaitsForAThrowerInAnotherDimension(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ServerPlayer other = helper.makeMockServerPlayerInLevel();
        other.setGameMode(GameType.SURVIVAL);
        loyal(helper, player.getMainHandItem(), 3);
        ThrownToolEntity thrown = throwIt(helper, player);
        thrown.snapTo(helper.absoluteVec(new Vec3(3.5, 4.0, 6.5)));
        hit(thrown, golem(helper));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(thrown.isNoPhysics(), "it must turn for home first"))
                .thenExecute(() -> player.setServerLevel(helper.getLevel().getServer().getLevel(Level.NETHER)))
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertTrue(thrown.getOwner() == null && thrown.getDeltaMovement().lengthSqr() < 1.0E-6,
                            "it must wait, got " + thrown.getDeltaMovement());
                    thrown.playerTouch(other);
                    helper.assertTrue(!thrown.isRemoved() && tridents(other) == 0,
                            "another player must not take it while its thrower is on the server");
                    player.setServerLevel(helper.getLevel());
                })
                .thenWaitUntil(() -> helper.assertTrue(thrown.distanceTo(player) < 2.5F, "it must go on home"))
                .thenExecute(() -> {
                    thrown.playerTouch(player);
                    helper.assertTrue(tridents(player) == 1, "and be caught");
                })
                .thenSucceed();
    }

    /** Unloading a chunk and loading it again: the same trident, Loyalty, origin and worn throw included. */
    @GameTest(template = "empty")
    public static void itSurvivesBeingSaved(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        loyal(helper, player.getMainHandItem(), 2);
        ThrownToolEntity thrown = throwIt(helper, player);
        hit(thrown, golem(helper));
        CompoundTag tag = saved(thrown);
        helper.assertFalse(tag.isEmpty(), "it must be saved with its chunk");
        thrown.discard();
        ThrownToolEntity loaded = loaded(helper, tag);
        helper.assertTrue(ItemStack.matches(loaded.tool(), thrown.tool()), "the tool must be the same, got " + loaded.tool());
        helper.assertTrue(loaded.origin().equals(thrown.origin()) && loaded.isSpent(), "and so must where it came from");
        hit(loaded, golem(helper));
        helper.assertValueEqual(loaded.tool().getDamageValue(), 1, "durability used, saved in between");
        helper.assertValueEqual((int) loaded.getEntityData().get(ThrownToolEntity.ID_LOYALTY), 2, "Loyalty");
        helper.succeed();
    }

    /** Through a portal it is a new entity with the same trident, and the old one is gone. */
    @GameTest(template = "empty")
    public static void itGoesThroughAPortalWhole(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ThrownToolEntity thrown = throwIt(helper, player);
        ItemStack tool = thrown.tool().copy();
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        Entity arrived = thrown.teleport(new TeleportTransition(nether,
                new Vec3(0.5, 100.0, 0.5), Vec3.ZERO, 0.0F, 0.0F,
                TeleportTransition.DO_NOTHING));
        helper.assertTrue(thrown.isRemoved() && arrived instanceof ThrownToolEntity there
                && ItemStack.matches(there.tool(), tool), "the trident must arrive as it left, got " + arrived);
        arrived.discard();
        helper.succeed();
    }

    /** Thrown in creative it never left the hand, so the one in the world only goes away. */
    @GameTest(template = "empty")
    public static void aCreativeThrowIsSettledAtATouch(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        loyal(helper, player.getMainHandItem(), 1);
        player.setGameMode(GameType.CREATIVE);
        ThrownToolEntity thrown = throwIt(helper, player);
        helper.assertTrue(tridents(player) == 1, "a creative player keeps the trident");
        player.setGameMode(GameType.SURVIVAL);
        thrown.setNoPhysics(true);
        thrown.playerTouch(player);
        helper.assertTrue(thrown.isRemoved() && tridents(player) == 1, "the thrown one must go at the thrower's touch");
        helper.succeed();
    }

    /** One a battlesign sent back does what it did, for nobody's XP. */
    @GameTest(template = "empty")
    public static void aReflectedOnePaysNoXp(GameTestHelper helper) {
        ThrownToolEntity thrown = throwIt(helper, holder(helper));
        thrown.getPersistentData().store("forgeweave_reflected_thrower", UUIDUtil.CODEC, thrown.owner.getUUID());
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, TARGET);
        pig.setHealth(1.0F);
        hit(thrown, pig);
        helper.assertTrue(pig.isDeadOrDying(), "it must still hurt");
        helper.assertValueEqual(ToolLevel.of(thrown.tool()).xp(), 0, "XP for a reflected throw");
        helper.succeed();
    }

    /** Sent back by a battlesign and over the edge, it is still its thrower's, and goes home to them. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aReflectedOneComesHomeFromTheVoid(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ServerPlayer blocker = helper.makeMockServerPlayerInLevel();
        blocker.setGameMode(GameType.SURVIVAL);
        blocker.snapTo(player.position().add(0.0, 0.0, 4.0));
        loyal(helper, player.getMainHandItem(), 3);
        ThrownToolEntity thrown = throwIt(helper, player);
        thrown.getPersistentData().store("forgeweave_reflected_thrower", UUIDUtil.CODEC, player.getUUID());
        thrown.setOwner(blocker);
        sink(helper, thrown, player);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(thrown.isNoPhysics() && thrown.distanceTo(player) < 2.5F,
                        "it must fly to its thrower, now " + thrown.position() + " and owned by " + thrown.getOwner()))
                .thenExecute(() -> {
                    thrown.playerTouch(blocker);
                    helper.assertTrue(tridents(blocker) == 0, "whoever blocked it must not catch it");
                    thrown.playerTouch(player);
                    helper.assertTrue(tridents(player) == 1, "its thrower must");
                })
                .thenSucceed();
    }

    /** Past a portal it starts from where it came out: the void gives it back there, and Impaling measures from there. */
    @GameTest(template = "empty")
    public static void aPortalMovesWhereItWasThrownFrom(GameTestHelper helper) {
        ThrownToolEntity thrown = throwIt(helper, holder(helper));
        Vec3 exit = new Vec3(0.5, 100.0, 0.5);
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        ThrownToolEntity there = (ThrownToolEntity) thrown.teleport(new TeleportTransition(nether, exit, Vec3.ZERO,
                0.0F, 0.0F, TeleportTransition.DO_NOTHING));
        helper.assertTrue(there.origin().equals(exit), "it must start from the portal's exit, got " + there.origin());
        there.setPos(exit.add(5.0, 0.0, 0.0));
        helper.assertTrue(there.origin().equals(exit), "and keep that while it flies on, got " + there.origin());
        there.discard();
        helper.succeed();
    }

    /** The same for a portal that leads to another place in the same dimension, where it stays the same entity. */
    @GameTest(template = "empty")
    public static void aPortalWithinADimensionMovesItToo(GameTestHelper helper) {
        ThrownToolEntity thrown = throwIt(helper, holder(helper));
        Vec3 exit = helper.absoluteVec(new Vec3(3.5, 4.0, 6.5));
        ThrownToolEntity there = (ThrownToolEntity) thrown.teleport(new TeleportTransition(helper.getLevel(), exit,
                Vec3.ZERO, 0.0F, 0.0F, TeleportTransition.DO_NOTHING));
        helper.assertTrue(there == thrown && there.origin().equals(exit),
                "it must start from the portal's exit, got " + there.origin());
        there.discard();
        helper.succeed();
    }

    /** A mod that turns the dropped item away is asked once, and the trident itself waits to be picked up. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aRefusedDropIsTriedOnce(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        Vec3 stood = player.position();
        ThrownToolEntity thrown = throwIt(helper, player);
        int[] asked = new int[1];
        Consumer<EntityJoinLevelEvent> refuse = event -> {
            if (event.getEntity() instanceof IndestructibleItemEntity item && item.position().distanceTo(stood) < 1.0) {
                asked[0]++;
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent.class, refuse);
        try {
            for (int tick = 0; tick < 5; tick++) {
                sink(helper, thrown, player);
                thrown.tick();
            }
        } finally {
            NeoForge.EVENT_BUS.unregister(refuse);
        }
        helper.assertValueEqual(asked[0], 1, "times the item was offered");
        helper.assertTrue(!thrown.isRemoved() && thrown.position().distanceTo(stood) < 1.0,
                "the trident must wait where it was thrown from, got " + thrown.position());
        thrown.playerTouch(player);
        helper.assertTrue(thrown.isRemoved() && tridents(player) == 1, "and be there to pick up, once");
        helper.succeed();
    }

    /** A mod that cancels the drop because it took the item itself ends the flight. */
    @GameTest(template = "empty")
    public static void aDropAnotherModTookIsSettled(GameTestHelper helper) {
        assertDoneOnceTaken(helper, Entity::discard);
        helper.succeed();
    }

    /** The same for a mod that only takes the stack out and lets the empty item be. */
    @GameTest(template = "empty")
    public static void aDropAnotherModEmptiedIsSettled(GameTestHelper helper) {
        assertDoneOnceTaken(helper, item -> item.setItem(ItemStack.EMPTY));
        helper.succeed();
    }

    private static void assertDoneOnceTaken(GameTestHelper helper, Consumer<IndestructibleItemEntity> taking) {
        ServerPlayer player = holder(helper);
        Vec3 stood = player.position();
        ThrownToolEntity thrown = throwIt(helper, player);
        Consumer<EntityJoinLevelEvent> take = event -> {
            if (event.getEntity() instanceof IndestructibleItemEntity item && item.position().distanceTo(stood) < 1.0) {
                taking.accept(item);
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent.class, take);
        try {
            sink(helper, thrown, player);
            thrown.tick();
        } finally {
            NeoForge.EVENT_BUS.unregister(take);
        }
        helper.assertTrue(thrown.isRemoved(), "the flight must be over once the item is taken");
    }

    // ------------------------------------------------------------------------------- Loyalty and the station

    /** Three reagents for three levels, in order, and one slot for all of them. */
    @GameTest(template = "empty")
    public static void loyaltyGoesOnInOrderForOneSlot(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack trident = trident(helper, player);
        int slots = ForgeweaveModifiers.freeSlots(trident);
        ItemStack heart = new ItemStack(Items.HEART_OF_THE_SEA);
        ItemStack crystals = new ItemStack(Items.PRISMARINE_CRYSTALS, 8);
        ItemStack shells = new ItemStack(Items.NAUTILUS_SHELL, 4);
        ItemStack eyes = new ItemStack(Items.ENDER_EYE, 4);
        helper.assertTrue(forge(helper, player, trident, shells).isEmpty(), "level 2 must not go on first");
        helper.assertTrue(ForgeweaveModifiers.entry(forge(helper, player, trident, heart), id("loyalty")) == null,
                "a heart alone must not do"); // The test datapack sells a socket for one.
        ItemStack one = forge(helper, player, trident, heart, crystals);
        assertLoyalty(helper, one, 1);
        ItemStack two = forge(helper, player, one, shells);
        assertLoyalty(helper, two, 2);
        ItemStack three = forge(helper, player, two, eyes);
        assertLoyalty(helper, three, 3);
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(three), slots - 1, "slots left after Loyalty III");
        ItemStack sword = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_BROADSWORD.get()), List.of("iron", "iron", "iron"));
        helper.setBlock(STATION, ForgeweaveBlocks.TOOL_FORGE.get());
        helper.assertTrue(forge(helper, player, sword, heart, crystals).isEmpty(), "a broadsword must refuse Loyalty");
        helper.succeed();
    }

    /** With vanilla enchanting on, the three that would do nothing on it stay off it. */
    @GameTest(template = "empty")
    public static void vanillasOwnTridentEnchantmentsStayOff(GameTestHelper helper) {
        ItemStack trident = trident(helper, helper.makeMockPlayer(GameType.SURVIVAL));
        try {
            ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING.set(true);
            for (ResourceKey<Enchantment> key : List.of(Enchantments.IMPALING, Enchantments.CHANNELING, Enchantments.RIPTIDE)) {
                helper.assertFalse(trident.supportsEnchantment(enchantment(helper, key)), key.identifier() + " must be refused");
            }
            for (ResourceKey<Enchantment> key : List.of(Enchantments.LOYALTY, Enchantments.LOOTING, Enchantments.UNBREAKING)) {
                helper.assertTrue(trident.supportsEnchantment(enchantment(helper, key)), key.identifier() + " must fit");
            }
        } finally {
            ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING.set(false);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- helpers

    static ItemStack trident(GameTestHelper helper, Player player) {
        return ToolAssembly.assembleAtForge(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_TRIDENT.get()), IRON);
    }

    /** A survival player with an iron trident with no traits in the main hand, looking along +z. */
    static ServerPlayer holder(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(helper.absoluteVec(new Vec3(3.5, 2.0, 2.5)), 0.0F, 0.0F);
        helper.setBlock(new BlockPos(3, 1, 2), Blocks.STONE);
        ItemStack trident = trident(helper, player);
        trident.set(ForgeweaveDataComponents.TRAITS.get(), List.of());
        player.setItemInHand(InteractionHand.MAIN_HAND, trident);
        trident.forEachModifier(EquipmentSlot.MAINHAND,
                (attribute, modifier) -> player.getAttribute(attribute).addOrUpdateTransientModifier(modifier));
        return player;
    }

    private static void loyal(GameTestHelper helper, ItemStack trident, int level) {
        trident.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("loyalty"), level)));
        GrantedEnchantments.upgrade(trident, enchantment(helper, Enchantments.LOYALTY), level);
    }

    static void release(GameTestHelper helper, ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        player.startUsingItem(InteractionHand.MAIN_HAND);
        held.releaseUsing(helper.getLevel(), player,
                held.getUseDuration(player) - ForgeweaveInnates.TRIDENT_THROW.windUpTicks());
        player.stopUsingItem();
    }

    static ThrownToolEntity throwIt(GameTestHelper helper, ServerPlayer player) {
        List<ThrownToolEntity> thrown =
                SpawnCapture.spawnedDuring(helper, ThrownToolEntity.class, () -> release(helper, player));
        helper.assertValueEqual(thrown.size(), 1, "tridents thrown");
        return thrown.getFirst();
    }

    static void hit(ThrownToolEntity thrown, Entity target) {
        if (target instanceof LivingEntity living) {
            living.damageCooldownTime = 0;
        }
        thrown.onHitEntity(new EntityHitResult(target));
    }

    private static CompoundTag saved(ThrownToolEntity thrown) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, thrown.registryAccess());
        return thrown.save(output) ? output.buildResult() : new CompoundTag();
    }

    private static ThrownToolEntity loaded(GameTestHelper helper, CompoundTag tag) {
        return (ThrownToolEntity) EntityType.create(TagValueInput.create(ProblemReporter.DISCARDING,
                helper.getLevel().registryAccess(), tag), helper.getLevel(),
                new EntitySpawnRequest(EntitySpawnReason.LOAD, false)).orElseThrow();
    }

    /** As if it had been stuck for a while, so that it can be picked up. */
    private static void land(ThrownToolEntity thrown) {
        CompoundTag tag = GameTestCompat.save(thrown);
        tag.putBoolean("inGround", true);
        tag.putByte("shake", (byte) 0);
        GameTestCompat.load(thrown, tag);
    }

    /** Under the plot, below where the game takes things out of the world. */
    private static void sink(GameTestHelper helper, ThrownToolEntity thrown, Player player) {
        thrown.setDeltaMovement(0.0, -0.5, 0.0);
        thrown.snapTo(player.getX(), helper.getLevel().getMinY() - 65.0, player.getZ());
    }

    private static void assertDropped(GameTestHelper helper, List<IndestructibleItemEntity> dropped) {
        helper.assertValueEqual(dropped.size(), 1, "items dropped");
        helper.assertTrue(dropped.getFirst().getItem().is(ForgeweaveItems.TOOL_TRIDENT.get()),
                "it must be the trident, got " + dropped.getFirst().getItem());
        dropped.getFirst().discard();
    }

    private static void fill(Player player) {
        for (int slot = 0; slot < player.getInventory().getNonEquipmentItems().size(); slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
    }

    private static int tridents(Player player) {
        return player.getInventory().countItem(ForgeweaveItems.TOOL_TRIDENT.get());
    }

    static IronGolem golem(GameTestHelper helper) {
        return helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, TARGET);
    }

    /** The eye {@code distance} blocks from the target's hitbox. */
    static void stand(Player player, Entity target, double distance) {
        player.snapTo(target.position().add(0.0, 0.0, -(distance + target.getBbWidth() / 2.0)));
    }

    /** One jab, and the health it took. Nobody ticks the mock player's cooldown, so it gets one too short to matter. */
    static float jab(ServerPlayer player, LivingEntity target) {
        target.setHealth(target.getMaxHealth());
        target.damageCooldownTime = 0;
        player.getAttribute(Attributes.ATTACK_SPEED).addOrUpdateTransientModifier(new AttributeModifier(
                id("trident_test"), 100.0, AttributeModifier.Operation.ADD_VALUE));
        player.attack(target);
        return lost(target);
    }

    static float lost(LivingEntity target) {
        return target.getMaxHealth() - target.getHealth();
    }

    private static double modifier(ItemStack stack, Holder<Attribute> attribute) {
        double[] total = new double[1];
        stack.forEachModifier(EquipmentSlot.MAINHAND, (found, modifier) -> {
            if (found.equals(attribute)) {
                total[0] += modifier.amount();
            }
        });
        return total[0];
    }

    static ItemStack forge(GameTestHelper helper, Player player, ItemStack tool, ItemStack... reagents) {
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(STATION, ToolStationBlockEntity.class);
        blockEntity.container().clearContent();
        blockEntity.container().setItem(ToolStationMenu.HEAD_SLOT, tool.copy());
        for (int i = 0; i < reagents.length; i++) {
            blockEntity.container().setItem(ToolStationMenu.BINDING_SLOT + i, reagents[i].copy());
        }
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, blockEntity);
        menu.broadcastChanges();
        return menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
    }

    private static void assertLoyalty(GameTestHelper helper, ItemStack trident, int level) {
        ModifierEntry entry = ForgeweaveModifiers.entry(trident, id("loyalty"));
        helper.assertTrue(entry != null && entry.level() == level, "Loyalty should be at level " + level + ", got " + entry);
        helper.assertValueEqual(trident.getEnchantmentLevel(enchantment(helper, Enchantments.LOYALTY)), level,
                "the enchantment's level");
    }

    static Holder<Enchantment> enchantment(GameTestHelper helper, ResourceKey<Enchantment> key) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    static void near(GameTestHelper helper, double expected, double actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < TOLERANCE, what + " should be " + expected + ", got " + actual);
    }

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private TridentGameTests() {}
}
