package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.google.common.util.concurrent.Uninterruptibles;

import net.minecraft.core.BlockPos;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.inventory.RemoteSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.BowItem;
import dev.gkissel.forgeweave.item.CrossbowItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.modifier.ModifierEntry;

/**
 * Issue #670: every launcher drawn in a real client stuck at full draw and never fired. The other
 * bow GameTests drive the item directly ({@code Item#releaseUsing} with a synthetic {@code timeLeft}
 * on an unticked mock {@code Player}), which is the one path a real player never takes. These run
 * the real one: a {@link ServerPlayer} the level ticks, {@code ServerPlayerGameMode#useItem} for the
 * click, the level's own ticks for the draw, and {@code LivingEntity#releaseUsingItem} for the
 * release -- what {@code ServerboundPlayerActionPacket.RELEASE_USE_ITEM} calls.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class BowReleaseGameTests {

    private static final int DRAW_TICKS = 100;

    /**
     * A real {@link ServerPlayer} in the test's level, ticked the way a connected one is: the level
     * never calls {@code ServerPlayer#doTick} itself -- {@code ServerGamePacketListenerImpl#tick} does,
     * and the mock connection {@code makeMockServerPlayerInLevel} hands out is on no listener the
     * server ticks. Without it {@code useItemRemaining} never counts down and every draw is 0 ticks.
     */
    private static ServerPlayer tickedPlayer(GameTestHelper helper, GameType mode) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(mode);
        Vec3 stand = helper.absoluteVec(new Vec3(2.5, 2.0, 2.5));
        player.snapTo(stand.x, stand.y, stand.z, 0.0F, 0.0F);
        helper.onEachTick(() -> {
            if (!player.isRemoved()) {
                player.doTick();
            }
        });
        return player;
    }

    private static ServerPlayer survivalPlayer(GameTestHelper helper) {
        ServerPlayer player = tickedPlayer(helper, GameType.SURVIVAL);
        player.getInventory().setItem(9, new ItemStack(Items.ARROW, 5));
        return player;
    }

    /** Arrows that join the level near {@code player} between now and the end of the test. */
    private static List<AbstractArrow> captureArrows(GameTestHelper helper, ServerPlayer player) {
        List<AbstractArrow> captured = new ArrayList<>();
        AABB near = new AABB(player.position(), player.position()).inflate(6.0);
        Consumer<EntityJoinLevelEvent> listener = event -> {
            if (event.getEntity() instanceof AbstractArrow arrow && event.getLevel() == helper.getLevel()
                    && near.contains(arrow.position())) {
                captured.add(arrow);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent.class, listener);
        helper.onEachTick(() -> {
            if (helper.getTick() >= DRAW_TICKS + 5) {
                NeoForge.EVENT_BUS.unregister(listener);
            }
        });
        return captured;
    }

    /** The real click: what {@code ServerGamePacketListenerImpl#handleUseItem} does with it. */
    private static void click(GameTestHelper helper, ServerPlayer player, ItemStack bow) {
        InteractionResult result = player.gameMode.useItem(player, helper.getLevel(), bow, InteractionHand.MAIN_HAND);
        helper.assertTrue(result.consumesAction(), "the click must start a draw, got " + result);
        helper.assertTrue(player.isUsingItem(), "the server must be drawing after the click");
    }

    /**
     * Checked on the release tick itself, before the arrow's first tick: 26.1 walls every test in
     * barriers ({@code TestInstanceBlockEntity#encaseStructure}), and a full-draw arrow reaches them
     * within two ticks and stops dead.
     */
    private static void assertFired(GameTestHelper helper, ServerPlayer player, List<AbstractArrow> arrows, String bow) {
        helper.assertTrue(!player.isUsingItem(), bow + ": the release must end the draw");
        helper.assertTrue(arrows.size() == 1, bow + ": one arrow per release, got " + arrows.size());
        helper.assertTrue(arrows.get(0).getDeltaMovement().length() > 1.0,
                bow + ": the arrow must actually fly, got " + arrows.get(0).getDeltaMovement());
        helper.assertTrue(player.getInventory().countItem(Items.ARROW) == 4,
                bow + ": one arrow spent, got " + player.getInventory().countItem(Items.ARROW));
        arrows.forEach(AbstractArrow::discard);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void shortbowFiresThroughTheRealUsePath(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        ItemStack bow = ToolAssembly.assemble(helper, player, new BlockPos(1, 1, 1),
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHORTBOW.get()), List.of("wood", "wood", "string"));
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        List<AbstractArrow> arrows = captureArrows(helper, player);

        click(helper, player, bow);
        helper.runAfterDelay(DRAW_TICKS, () -> {
            player.releaseUsingItem();
            assertFired(helper, player, arrows, "shortbow");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void longbowFiresThroughTheRealUsePath(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        ItemStack bow = ToolAssembly.assembleAtForge(helper, player, new BlockPos(1, 1, 1),
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_LONGBOW.get()), List.of("iron", "bone", "iron", "string"));
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        List<AbstractArrow> arrows = captureArrows(helper, player);

        click(helper, player, bow);
        helper.runAfterDelay(DRAW_TICKS, () -> {
            player.releaseUsingItem();
            assertFired(helper, player, arrows, "longbow");
        });
    }

    /** The crossbow's two phases, both through the real path: a ticked draw loads, the next click fires. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void crossbowLoadsAndFiresThroughTheRealUsePath(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        ItemStack bow = ToolAssembly.assembleAtForge(helper, player, new BlockPos(1, 1, 1),
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_CROSSBOW.get()), List.of("iron", "iron", "iron", "string"));
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        List<AbstractArrow> arrows = captureArrows(helper, player);

        click(helper, player, bow);
        helper.runAfterDelay(DRAW_TICKS, () -> {
            player.releaseUsingItem();
            ItemStack held = player.getMainHandItem();
            helper.assertTrue(CrossbowItem.isLoaded(held), "a 100-tick draw (0.5 x 100 / 35 > 1) loads the crossbow");
            helper.assertTrue(arrows.isEmpty(), "loading fires nothing, got " + arrows);
            InteractionResult fire = player.gameMode.useItem(player, helper.getLevel(), held, InteractionHand.MAIN_HAND);
            helper.assertTrue(fire.consumesAction(), "a loaded crossbow fires on the click, got " + fire);
            assertFired(helper, player, arrows, "crossbow");
        });
    }

    /**
     * Issue #1655: the client let go of a full crank, but the server lost a few ticks and is short of the
     * end. The iron crossbow takes 70 ticks (0.5 draw speed over 35).
     */
    private static void releaseShort(GameTestHelper helper, int serverTicks, BiConsumer<ServerPlayer, ItemStack> then) {
        releaseShort(helper, serverTicks, 0, 0, then);
    }

    private static void releaseShort(GameTestHelper helper, int serverTicks, int haste, long millis,
            BiConsumer<ServerPlayer, ItemStack> then) {
        crank(helper, serverTicks, haste, millis, then);
        helper.succeed();
    }

    /** Cranks a crossbow with {@code haste} for {@code serverTicks} ticks and at least {@code millis}. */
    private static void crank(GameTestHelper helper, int serverTicks, int haste, long millis,
            BiConsumer<ServerPlayer, ItemStack> then) {
        ServerPlayer player = survivalPlayer(helper);
        ItemStack bow = ToolAssembly.assembleAtForge(helper, player, new BlockPos(1, 1, 1),
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_CROSSBOW.get()), List.of("iron", "iron", "iron", "string"));
        if (haste > 0) {
            bow.set(ForgeweaveDataComponents.MODIFIERS.get(),
                    List.of(new ModifierEntry(Identifier.fromNamespaceAndPath(Forgeweave.MODID, "haste"), haste)));
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        click(helper, player, bow);
        Uninterruptibles.sleepUninterruptibly(millis, TimeUnit.MILLISECONDS);
        // Ticked here and not by onEachTick, whose callbacks run in no fixed order within a tick.
        for (int tick = 0; tick < serverTicks; tick++) {
            player.doTick();
        }
        helper.assertTrue(player.getTicksUsingItem() == serverTicks, "cranked for " + player.getTicksUsingItem() + " ticks");
        player.releaseUsingItem();
        helper.assertTrue(!CrossbowItem.isLoaded(player.getMainHandItem()), "the release alone must not load it");
        then.accept(player, player.getMainHandItem());
        player.discard();
    }

    /** How often the crossbow's loading sound plays during {@code action}. */
    private static int loadingSounds(Runnable action) {
        AtomicInteger heard = new AtomicInteger();
        Consumer<PlayLevelSoundEvent.AtPosition> listener = event -> {
            if (event.getSound() != null && event.getSound().value() == SoundEvents.CROSSBOW_LOADING_END.value()) {
                heard.incrementAndGet();
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, PlayLevelSoundEvent.AtPosition.class, listener);
        try {
            action.run();
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
        return heard.get();
    }

    @GameTest(template = "empty")
    public static void aServerATickBehindStillLoadsTheCrossbowTheClientShowsLoaded(GameTestHelper helper) {
        releaseShort(helper, 69, (player, bow) -> {
            int sounds = loadingSounds(() -> CrossbowItem.confirmLoaded(player, InteractionHand.MAIN_HAND));
            helper.assertTrue(CrossbowItem.isLoaded(bow), "69 of 70 ticks on the server and 70 on the client is loaded");
            helper.assertTrue(sounds == 1, "the loading sound plays once, got " + sounds);
            int again = loadingSounds(() -> CrossbowItem.confirmLoaded(player, InteractionHand.MAIN_HAND));
            helper.assertTrue(again == 0, "a loaded crossbow is not loaded a second time");
        });
    }

    /**
     * A server at 10 ticks a second has counted half a crank when the client shows a full one. With this much
     * haste a crank takes 10 ticks (0.5 draw speed x 7 over 35). The server counts 2 of them in 600 ms.
     */
    @GameTest(template = "empty")
    public static void aSlowServerLoadsACrankThatTookItsFullTime(GameTestHelper helper) {
        releaseShort(helper, 2, 3000, 600, (player, bow) -> {
            int sounds = loadingSounds(() -> CrossbowItem.confirmLoaded(player, InteractionHand.MAIN_HAND));
            helper.assertTrue(CrossbowItem.isLoaded(bow), "a crank that took its full time is loaded");
            helper.assertTrue(sounds == 1, "the loading sound plays once, got " + sounds);
        });
    }

    /**
     * A freeze can hold up the start of a crank until its end arrives too. The server has then seen nothing of
     * it, and loads the crossbow only when the 10 ticks are over, or never if the player put it away.
     */
    @GameTest(template = "empty")
    public static void aCrankHeldUpByAFreezeLoadsOnceItsTimeIsUp(GameTestHelper helper) {
        for (boolean putAway : new boolean[] {false, true}) {
            crank(helper, 0, 3000, 0, (player, bow) -> {
                int sounds = loadingSounds(() -> {
                    CrossbowItem.confirmLoaded(player, InteractionHand.MAIN_HAND);
                    player.doTick();
                });
                helper.assertTrue(!CrossbowItem.isLoaded(bow) && sounds == 0, "a crank of 0 ms is not over");
                if (putAway) {
                    player.getInventory().setSelectedSlot(player.getInventory().getSelectedSlot() + 1);
                    player.doTick();
                    player.getInventory().setSelectedSlot(player.getInventory().getSelectedSlot() - 1);
                }
                Uninterruptibles.sleepUninterruptibly(600, TimeUnit.MILLISECONDS);
                sounds = loadingSounds(() -> {
                    player.doTick();
                    player.doTick();
                });
                helper.assertTrue(CrossbowItem.isLoaded(bow) != putAway, "loaded unless put away, put away: " + putAway);
                helper.assertTrue(sounds == (putAway ? 0 : 1), "one sound if it loads, got " + sounds);
            });
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aCrankTheServerSawTooLittleOfStaysUnloadedAndTheClientIsTold(GameTestHelper helper) {
        releaseShort(helper, 40, (player, bow) -> {
            List<AbstractContainerMenu> sent = new ArrayList<>();
            player.inventoryMenu.setSynchronizer(new ContainerSynchronizer() {
                @Override
                public void sendInitialData(AbstractContainerMenu menu, List<ItemStack> items, ItemStack carried,
                        int[] data) {
                    sent.add(menu);
                }

                @Override
                public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack stack) {}

                @Override
                public void sendCarriedChange(AbstractContainerMenu menu, ItemStack stack) {}

                @Override
                public void sendDataChange(AbstractContainerMenu menu, int id, int value) {}

                @Override
                public RemoteSlot createSlot() {
                    return RemoteSlot.PLACEHOLDER;
                }
            });
            sent.clear(); // setSynchronizer sends everything once by itself
            int sounds = loadingSounds(() -> CrossbowItem.confirmLoaded(player, InteractionHand.MAIN_HAND));
            helper.assertTrue(!CrossbowItem.isLoaded(bow) && sounds == 0, "40 of 70 ticks is not a crank");
            helper.assertTrue(sent.size() == 1, "the client must get its real, unloaded crossbow back, got " + sent.size());
        });
    }

    /**
     * Issue #693: the bolt flies where the player <em>aims</em>, not where the server last saw their
     * head. {@code ServerGamePacketListenerImpl#handleUseItem} writes the click packet's rotation into
     * {@code yRot}/{@code xRot} ({@code Entity#absRotateTo}) but not {@code yHeadRot}, which
     * {@code Player#serverAiStep} only re-syncs on the next tick -- so at fire time
     * {@code LivingEntity#getViewVector} (head) is a tick stale while {@code getYRot} (aim) is current.
     * Upstream fires from {@code rotationPitch}/{@code rotationYaw} ({@code BowCore#getProjectileEntity}
     * via {@code EntityArrow#shoot(entity, pitch, yaw, ...)}), and so must this. Reproduced here by
     * holding the head where the previous tick left it and turning the aim a quarter turn.
     */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void crossbowFiresWhereThePlayerAimsNotWhereTheirHeadWas(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        ItemStack bow = ToolAssembly.assembleAtForge(helper, player, new BlockPos(1, 1, 1),
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_CROSSBOW.get()), List.of("iron", "iron", "iron", "string"));
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        List<AbstractArrow> arrows = captureArrows(helper, player);

        click(helper, player, bow);
        helper.runAfterDelay(DRAW_TICKS, () -> {
            player.releaseUsingItem();
            ItemStack held = player.getMainHandItem();
            helper.assertTrue(CrossbowItem.isLoaded(held), "the crossbow must be loaded before the aimed shot");
            // The state handleUseItem leaves: aim updated from the packet, head not yet re-synced.
            player.absSnapRotationTo(90.0F, 0.0F);
            player.setYHeadRot(0.0F);
            player.gameMode.useItem(player, helper.getLevel(), held, InteractionHand.MAIN_HAND);
            helper.assertTrue(arrows.size() == 1, "one bolt, got " + arrows.size());
            Vec3 flight = arrows.get(0).getDeltaMovement().normalize();
            Vec3 aim = Vec3.directionFromRotation(0.0F, 90.0F);
            helper.assertTrue(flight.dot(aim) > 0.95,
                    "the bolt must follow the aim " + aim + ", got " + flight + " (the stale head points +Z)");
            arrows.forEach(AbstractArrow::discard);
            player.discard();
            helper.succeed();
        });
    }

    /** Vanilla's creative rule ({@code BowCore#getCreativeProjectileStack}): no ammo needed, through the real path. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void creativeShortbowFiresWithoutAmmoThroughTheRealUsePath(GameTestHelper helper) {
        ServerPlayer player = tickedPlayer(helper, GameType.CREATIVE);
        ItemStack bow = ToolAssembly.assemble(helper, player, new BlockPos(1, 1, 1),
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHORTBOW.get()), List.of("wood", "wood", "string"));
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        List<AbstractArrow> arrows = captureArrows(helper, player);
        helper.assertTrue(BowItem.findAmmo(player).isEmpty(), "creative starts with no ammo");

        click(helper, player, bow);
        helper.runAfterDelay(DRAW_TICKS, () -> {
            player.releaseUsingItem();
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(arrows.size() == 1, "creative: one conjured arrow, got " + arrows.size());
                helper.assertTrue(arrows.get(0).pickup == AbstractArrow.Pickup.CREATIVE_ONLY,
                        "creative arrows are CREATIVE_ONLY, got " + arrows.get(0).pickup);
                arrows.forEach(AbstractArrow::discard);
                player.discard();
                helper.succeed();
            });
        });
    }
}
