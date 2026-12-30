package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.fml.ModList;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.entity.ForgeweaveEntities;
import dev.gkissel.forgeweave.entity.ThrownToolEntity;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.JeiScreenshotHarness;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;

/**
 * {@link ScreenshotHarness}'s pictures of the trident beside vanilla's (issue #1326), {@code
 * trident_<scene>_<weapon>.png}: in the inventory, in the hand, wound up, in flight and stuck in the ground.
 * After those, JEI's recipes for it and for its modifiers, {@code trident_jei_<what>.png}.
 */
final class TridentHarnessCaptures {

    private enum Scene { FIRST, FIRST_THROW, THIRD, THIRD_THROW, INVENTORY, FLIGHT, STUCK, JEI }

    /** @param material {@code null} for vanilla's own trident, or for a scene with all of them. In JEI, the item to look up */
    private record Shot(Scene scene, String material, boolean all) {
        boolean throwing() {
            return scene == Scene.FIRST_THROW || scene == Scene.THIRD_THROW;
        }

        boolean outside() {
            return scene == Scene.THIRD || scene == Scene.THIRD_THROW;
        }

        String fileName() {
            return "trident_" + scene.name().toLowerCase(Locale.ROOT)
                    + (all ? "" : "_" + (material == null ? "vanilla" : material));
        }
    }

    private static final List<String> MATERIALS = List.of("prismarine", "iron", "netherite", "manyullyn");
    /** What JEI is asked for: how a trident is made, and what each modifier's reagent does. */
    private static final Map<String, Item> LOOKUPS = new TreeMap<>(Map.of("made", Items.AIR,
            "loyalty", Items.HEART_OF_THE_SEA, "impaling", Items.POINTED_DRIPSTONE,
            "channeling", Items.LIGHTNING_ROD.weathering().unaffected(), "riptide", Items.BREEZE_ROD));
    private static final double CAMERA_DISTANCE = 2.6;
    private static final int SETTLE_TICKS = 24;
    private static final int ACTION_TICKS = 16;
    private static final List<Shot> SHOTS = shots();

    private static int index;
    private static int ticks;

    private static List<Shot> shots() {
        List<Shot> shots = new ArrayList<>();
        for (Scene scene : List.of(Scene.FIRST, Scene.FIRST_THROW, Scene.THIRD, Scene.THIRD_THROW)) {
            shots.add(new Shot(scene, null, false));
            MATERIALS.forEach(material -> shots.add(new Shot(scene, material, false)));
        }
        for (Scene scene : List.of(Scene.INVENTORY, Scene.FLIGHT, Scene.STUCK)) {
            shots.add(new Shot(scene, null, true));
        }
        if (ModList.get().isLoaded("jei")) {
            LOOKUPS.keySet().forEach(what -> shots.add(new Shot(Scene.JEI, what, false)));
        }
        return List.copyOf(shots);
    }

    /** @return whether every shot is taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        LocalPlayer player = mc.player;
        Shot shot = SHOTS.get(index);
        if (ticks++ == 0) {
            mc.gui.setScreen(null);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            var server = mc.getSingleplayerServer();
            server.execute(() -> stage(server.getPlayerList().getPlayers().get(0), origin, shot));
        }
        ScreenshotHarness.setHudHidden(mc, shot.outside() || shot.all()); // It hides the hand too.
        if (shot.outside()) {
            player.yBodyRot = 180.0F;
            player.yBodyRotO = 180.0F;
            boolean side = shot.throwing();
            ArmorStand camera = new ArmorStand(mc.level, player.getX() + (side ? 1.0 : 0.75) * CAMERA_DISTANCE,
                    player.getY() - 0.3, player.getZ() - (side ? 0.2 : 0.65) * CAMERA_DISTANCE);
            float yaw = side ? 80.0F : 49.0F;
            camera.snapTo(camera.getX(), camera.getY(), camera.getZ(), yaw, 0.0F);
            camera.yHeadRot = yaw;
            camera.yHeadRotO = yaw;
            mc.setCameraEntity(camera);
        } else {
            mc.setCameraEntity(player);
        }
        if (ticks == SETTLE_TICKS) {
            if (shot.throwing()) {
                KeyMapping.set(mc.options.keyUse.getKey(), true);
                mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            } else if (shot.scene() == Scene.INVENTORY) {
                mc.gui.setScreen(new InventoryScreen(player));
            } else if (shot.scene() == Scene.JEI && !lookUp(shot.material())) {
                failCheck.accept("trident scene check FAILED: JEI has nothing for {}", new Object[] {shot.fileName()});
            }
        }
        if (ticks < SETTLE_TICKS + ACTION_TICKS) {
            return false;
        }
        if (player.isUsingItem() != shot.throwing()) {
            failCheck.accept("trident scene check FAILED: {} using={}", new Object[] {shot.fileName(), player.isUsingItem()});
        }
        ScreenshotHarness.capture(mc, shot.fileName());
        KeyMapping.set(mc.options.keyUse.getKey(), false);
        player.stopUsingItem();
        ticks = 0;
        index++;
        return index >= SHOTS.size();
    }

    private static boolean lookUp(String what) {
        return what.equals("made")
                ? JeiScreenshotHarness.openAssembly(new ItemStack(ForgeweaveItems.TOOL_TRIDENT.get()))
                : JeiScreenshotHarness.openModifiers(new ItemStack(LOOKUPS.get(what)));
    }

    private static void stage(ServerPlayer player, BlockPos origin, Shot shot) {
        ServerLevel level = player.level();
        player.setGameMode(shot.scene() == Scene.INVENTORY ? GameType.SURVIVAL : GameType.CREATIVE);
        level.getEntitiesOfClass(ThrownTrident.class, new AABB(origin).inflate(16.0)).forEach(ThrownTrident::discard);
        player.getInventory().clearContent();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-6, -1, -8), origin.offset(6, 5, 4))) {
            boolean wall = pos.getZ() == origin.getZ() - 8 || pos.getX() == origin.getX() - 6;
            level.setBlockAndUpdate(pos, pos.getY() < origin.getY() ? Blocks.GRASS_BLOCK.defaultBlockState()
                    : wall ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        player.teleportTo(level, origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, Set.of(), 180.0F,
                shot.scene() == Scene.STUCK ? 20.0F : 0.0F, true);
        if (shot.scene() == Scene.JEI) {
            return;
        }
        if (!shot.all()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, trident(player, shot.material()));
            return;
        }
        for (int i = 0; i <= MATERIALS.size(); i++) {
            ItemStack stack = trident(player, i == 0 ? null : MATERIALS.get(i - 1));
            if (shot.scene() == Scene.INVENTORY) {
                player.getInventory().setItem(i, stack);
                player.getInventory().setItem(18 + i, stack.copy());
                continue;
            }
            boolean flying = shot.scene() == Scene.FLIGHT;
            Vec3 motion = flying ? new Vec3(0.02, 0.0, 0.0) : new Vec3(0.35, -1.0, 0.0);
            Vec3 from = Vec3.atBottomCenterOf(origin).add(flying ? 0.9 : 1.2 * (i - 2) - 1.0, flying ? 2.9 - 0.55 * i : 3.0, -3.5);
            fly(player, stack, from, motion, flying);
            player.getInventory().clearContent();
        }
    }

    private static void fly(ServerPlayer player, ItemStack stack, Vec3 from, Vec3 motion, boolean still) {
        AbstractArrow thrown;
        if (stack.is(Items.TRIDENT)) {
            thrown = new ThrownTrident(player.level(), player, stack);
            player.level().addFreshEntity(thrown);
        } else {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            thrown = ThrownToolEntity.launch(ForgeweaveEntities.TRIDENT.get(), player.level(), player,
                    InteractionHand.MAIN_HAND, 1.0F);
        }
        thrown.pickup = AbstractArrow.Pickup.DISALLOWED;
        thrown.setNoGravity(still);
        thrown.setDeltaMovement(motion);
        thrown.snapTo(from.x, from.y, from.z, (float) Math.toDegrees(Math.atan2(motion.x, motion.z)),
                (float) Math.toDegrees(Math.atan2(motion.y, motion.horizontalDistance())));
        thrown.needsSync = true;
    }

    /** All four parts of one material, or vanilla's for {@code null}. */
    static ItemStack trident(ServerPlayer player, String material) {
        if (material == null) {
            return new ItemStack(Items.TRIDENT);
        }
        Identifier id = Identifier.fromNamespaceAndPath(Forgeweave.MODID, material);
        return ToolAssemblyRecipes.entryFor(new ItemStack(ForgeweaveItems.TOOL_TRIDENT.get()))
                .flatMap(entry -> ToolAssemblyRecipes.assemble(player.registryAccess(), entry, List.of(id, id, id, id)))
                .orElse(ItemStack.EMPTY);
    }

    private TridentHarnessCaptures() {}
}
