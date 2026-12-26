package dev.gkissel.forgeweave.client;

import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData;

import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.WornModifiers;

/**
 * {@link ScreenshotHarness}'s pictures of the Night Vision helmet modifier, {@code night_vision_<step>.png},
 * in a sealed room with no light. The effect lives on the client, so this run is also where the parts no
 * GameTest can reach are checked: that nothing flashes while a potion runs out, and that the effect is
 * back after a death and a change of dimension.
 */
final class NightVisionHarnessCaptures {

    /**
     * One state: {@code setup} runs on the server, {@code expected} is asked on every client tick once
     * the state has settled and returns what is wrong or {@code null}, and the last tick is captured.
     */
    private record Step(String name, int ticks, CameraType camera, boolean inventory, Consumer<ServerPlayer> setup,
            Function<LocalPlayer, String> expected) {}

    private static final int SETTLE_TICKS = 30;
    /** Six seconds, all of it inside vanilla's 10 second flash. */
    private static final int SHORT_POTION_TICKS = 120;
    private static final int LONG_POTION_TICKS = 3600;

    private static final List<Step> STEPS = List.of(
            new Step("dark_off", 40, CameraType.FIRST_PERSON, false,
                    player -> wear(player, null), player -> only(player, false)),
            new Step("dark_on", 40, CameraType.FIRST_PERSON, false,
                    player -> wear(player, ForgeweaveItems.ARMOR_HELMET.get()), player -> only(player, true)),
            new Step("helmet_front", 40, CameraType.THIRD_PERSON_FRONT, false, player -> {}, player -> only(player, true)),
            new Step("helmet_back", 40, CameraType.THIRD_PERSON_BACK, false, player -> {}, player -> only(player, true)),
            new Step("inventory", 40, CameraType.FIRST_PERSON, true, player -> {}, player -> only(player, true)),
            new Step("inventory_potion", 40, CameraType.FIRST_PERSON, true,
                    player -> player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, LONG_POTION_TICKS)),
                    player -> potion(player)),
            new Step("potion_running_out", SETTLE_TICKS + SHORT_POTION_TICKS + 20, CameraType.FIRST_PERSON, false, player -> {
                player.removeEffect(MobEffects.NIGHT_VISION);
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, SHORT_POTION_TICKS));
            }, player -> steady(player)),
            new Step("heavy_helmet_front", 40, CameraType.THIRD_PERSON_FRONT, false,
                    player -> wear(player, ForgeweaveItems.ARMOR_HEAVY_HELMET.get()), player -> only(player, true)),
            new Step("heavy_helmet_back", 40, CameraType.THIRD_PERSON_BACK, false, player -> {}, player -> only(player, true)),
            new Step("after_death", 80, CameraType.FIRST_PERSON, false, player -> {
                player.level().getGameRules().set(GameRules.KEEP_INVENTORY, true, player.level().getServer());
                player.level().getGameRules().set(GameRules.IMMEDIATE_RESPAWN, true, player.level().getServer());
                player.kill(player.level());
            }, player -> only(player, true)),
            new Step("after_nether", 120, CameraType.FIRST_PERSON, false, player -> {
                ServerLevel nether = player.level().getServer().getLevel(Level.NETHER);
                player.setGameMode(GameType.CREATIVE);
                BlockPos spot = new BlockPos(0, 130, 0);
                nether.setBlockAndUpdate(spot.below(), Blocks.BEDROCK.defaultBlockState());
                player.teleportTo(nether, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), 180.0F, 0.0F, true);
            }, player -> player.level().dimension() == Level.NETHER ? only(player, true) : "still in the overworld"),
            // Back in the overworld: a client that quits while the Nether is still loading can hang.
            new Step("helmet_off", 200, CameraType.FIRST_PERSON, false, player -> {
                BlockPos bed = player.getRespawnConfig().respawnData().pos();
                player.teleportTo(player.level().getServer().overworld(), bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5, Set.of(), 180.0F, 0.0F, true);
                wear(player, null);
            }, player -> only(player, false)));

    private static final int ROOM = 5;

    private static int index;
    private static int ticks;

    /** @return whether every step is done */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        Step step = STEPS.get(index);
        var server = mc.getSingleplayerServer();
        if (ticks++ == 0) {
            mc.gui.setScreen(null);
            mc.options.setCameraType(step.camera());
            boolean first = index == 0;
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayers().get(0);
                if (first) {
                    room(player, origin);
                }
                step.setup().accept(player);
            });
        }
        if (ticks < SETTLE_TICKS) {
            return false;
        }
        if (step.inventory() && ticks == SETTLE_TICKS) {
            mc.gui.setScreen(new InventoryScreen(mc.player));
        }
        // A death or a teleport takes longer than a change of helmet, so those only have to be right at the end.
        boolean last = ticks >= step.ticks();
        String wrong = last || !step.name().startsWith("after_") ? step.expected().apply(mc.player) : null;
        if (last && wrong == null && server.getPlayerList().getPlayers().get(0).hasEffect(MobEffects.NIGHT_VISION)
                != step.name().equals("inventory_potion")) {
            wrong = "the server must hold only what the player drank";
        }
        if (wrong != null) {
            failCheck.accept("night vision scene check FAILED: {} at tick {}: {}", new Object[] {step.name(), ticks, wrong});
        }
        if (!last) {
            return false;
        }
        ScreenshotHarness.capture(mc, "night_vision_" + step.name());
        ticks = 0;
        index++;
        return index >= STEPS.size();
    }

    private static String only(LocalPlayer player, boolean expected) {
        MobEffectInstance effect = player.getEffect(MobEffects.NIGHT_VISION);
        if ((effect != null) != expected) {
            return "expected the effect " + expected + ", got " + effect;
        }
        return effect == null || effect.isInfiniteDuration() && !effect.showIcon() ? steady(player) : "not the helmet's: " + effect;
    }

    private static String potion(LocalPlayer player) {
        MobEffectInstance effect = player.getEffect(MobEffects.NIGHT_VISION);
        return effect != null && effect.getDuration() > LONG_POTION_TICKS - 100 && effect.getDuration() < LONG_POTION_TICKS
                && effect.showIcon() ? steady(player) : "not the potion's: " + effect;
    }

    private static String steady(LocalPlayer player) {
        return player.hasEffect(MobEffects.NIGHT_VISION) && GameRenderer.nightVisionScale(player, 0.5F) != 1.0F
                ? "the picture flashes, " + player.getEffect(MobEffects.NIGHT_VISION) : null;
    }

    private static void wear(ServerPlayer player, Item helmet) {
        ItemStack stack = helmet == null ? ItemStack.EMPTY : ScreenshotHarness.assembleForDisplay(player, helmet);
        if (helmet != null) {
            stack.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(WornModifiers.NIGHT_VISION_ID, 8)));
        }
        player.setItemSlot(EquipmentSlot.HEAD, stack);
    }

    /** Stone all around with no light in it, and a few things to see at the far wall. */
    private static void room(ServerPlayer player, BlockPos origin) {
        ServerLevel level = player.level();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-ROOM, -1, -ROOM), origin.offset(ROOM, 4, ROOM))) {
            boolean wall = Math.abs(pos.getX() - origin.getX()) == ROOM || Math.abs(pos.getZ() - origin.getZ()) == ROOM
                    || pos.getY() == origin.getY() - 1 || pos.getY() == origin.getY() + 4;
            level.setBlockAndUpdate(pos, wall ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        level.setBlockAndUpdate(origin.offset(-2, 0, 1 - ROOM), Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(origin.offset(1, 0, 1 - ROOM), Blocks.DIAMOND_ORE.defaultBlockState());
        level.setBlockAndUpdate(origin.offset(2, 0, 1 - ROOM), Blocks.WOOL.red().defaultBlockState());
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setRespawnPosition(new ServerPlayer.RespawnConfig(
                LevelData.RespawnData.of(level.dimension(), origin, 180.0F, 0.0F), true), false);
        player.teleportTo(level, origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, Set.of(), 180.0F, 0.0F, true);
    }

    private NightVisionHarnessCaptures() {}
}
