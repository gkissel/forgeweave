package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;

/**
 * {@link ScreenshotHarness}'s pictures of worn armor in its materials' finishes, {@code
 * worn_finish_<set>_<light|heavy>_<front|back>.png}, then the same sets again with the Legacy art set
 * on, as {@code worn_finish_legacy_...}: those keep the flat tint worn armor had before it had
 * finishes. One set mixes three materials, and one has a trim and the enchantment glint over it.
 */
final class WornFinishHarnessCaptures {

    private record Look(String name, List<String> materials, boolean decorated) {
        Look(String material) {
            this(material, List.of(material, material, material), false);
        }
    }

    private record Shot(Look look, boolean heavy, boolean back) {
        String fileName(boolean legacy) {
            return String.format(Locale.ROOT, "worn_finish_%s%s_%s_%s", legacy ? "legacy_" : "", look.name(),
                    heavy ? "heavy" : "light", back ? "back" : "front");
        }
    }

    private static final String LEGACY = "mod/" + Forgeweave.MODID + ":resourcepacks/legacy";
    private static final double CAMERA_DISTANCE = 2.6;
    private static final int SETTLE_TICKS = 16;
    /** The first picture of a round also waits for the light of noon. */
    private static final int FIRST_SETTLE_TICKS = 80;
    private static final List<Shot> SHOTS = shots();

    private static int index;
    private static int ticks;
    private static boolean legacy;
    private static CompletableFuture<Void> reload;

    private static List<Shot> shots() {
        List<Look> looks = new ArrayList<>();
        for (String material : List.of("wood", "stone", "flint", "bone", "slime", "diamond", "obsidian", "iron", "copper",
                "cobalt")) {
            looks.add(new Look(material));
        }
        looks.add(new Look("mixed", List.of("wood", "copper", "stone"), false));
        looks.add(new Look("trim_and_glint", List.of("wood", "wood", "wood"), true));
        List<Shot> shots = new ArrayList<>();
        for (Look look : looks) {
            for (boolean heavy : new boolean[] {false, true}) {
                shots.add(new Shot(look, heavy, false));
                shots.add(new Shot(look, heavy, true));
            }
        }
        return List.copyOf(shots);
    }

    /** @return whether every shot is taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        if (reload != null) {
            if (!reload.isDone() || mc.gui.overlay() != null) {
                return false;
            }
            reload = null;
        }
        LocalPlayer player = mc.player;
        Shot shot = SHOTS.get(index);
        if (ticks++ == 0) {
            stage(mc, origin, shot);
        }
        ScreenshotHarness.setHudHidden(mc, true);
        player.yBodyRot = shot.back() ? 180.0F : 0.0F; // Always seen from the south, the side the game lights.
        player.yBodyRotO = player.yBodyRot;
        double side = 0.5;
        double ahead = 0.87;
        float yaw = (float) Math.toDegrees(Math.atan2(side, -ahead));
        ArmorStand camera = new ArmorStand(mc.level, player.getX() + side * CAMERA_DISTANCE, player.getY() - 0.45,
                player.getZ() + ahead * CAMERA_DISTANCE);
        camera.snapTo(camera.getX(), camera.getY(), camera.getZ(), yaw, 8.0F);
        camera.yHeadRot = yaw;
        camera.yHeadRotO = yaw;
        mc.setCameraEntity(camera);
        if (ticks < (index == 0 ? FIRST_SETTLE_TICKS : SETTLE_TICKS)) {
            return false;
        }
        check(player, shot, failCheck);
        ScreenshotHarness.capture(mc, shot.fileName(legacy));
        ticks = 0;
        if (++index < SHOTS.size()) {
            return false;
        }
        if (legacy) {
            return true;
        }
        index = 0;
        legacy = true;
        if (!mc.getResourcePackRepository().addPack(LEGACY)) {
            failCheck.accept("worn finish check FAILED: there is no pack {}, only {}",
                    new Object[] {LEGACY, mc.getResourcePackRepository().getAvailableIds()});
        }
        reload = mc.reloadResourcePacks();
        return false;
    }

    /** Every pass of every piece has a finished texture, and none of them while the Legacy art set is on. */
    private static void check(LocalPlayer player, Shot shot, BiConsumer<String, Object[]> failCheck) {
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            ItemStack stack = player.getItemBySlot(slot);
            if (!(stack.getItem() instanceof ArmorPieceItem piece) || piece.isHeavy() != shot.heavy()) {
                failCheck.accept("worn finish check FAILED: {} has {} on", new Object[] {shot.fileName(legacy), stack});
                continue;
            }
            for (int layer = 0; layer < (shot.heavy() ? 3 : 2); layer++) {
                boolean finished = WornMaterials.texture(stack,
                        new EquipmentClientInfo.Layer((shot.heavy() ? ArmorPieceItem.HEAVY_LAYERS
                                : ArmorPieceItem.PLATE_LAYERS).get(layer)),
                        ForgeweaveItemClientExtensions.layerType(piece)) != null;
                if (finished == legacy) {
                    failCheck.accept("worn finish check FAILED: {} pass {} of {} finished={}",
                            new Object[] {shot.fileName(legacy), layer, stack, finished});
                }
            }
        }
    }

    private static void stage(Minecraft mc, BlockPos origin, Shot shot) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            for (var piece : shot.heavy()
                    ? List.of(ForgeweaveItems.ARMOR_HEAVY_HELMET, ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE,
                            ForgeweaveItems.ARMOR_HEAVY_LEGGINGS, ForgeweaveItems.ARMOR_HEAVY_BOOTS)
                    : List.of(ForgeweaveItems.ARMOR_HELMET, ForgeweaveItems.ARMOR_CHESTPLATE,
                            ForgeweaveItems.ARMOR_LEGGINGS, ForgeweaveItems.ARMOR_BOOTS)) {
                player.setItemSlot(piece.get().getEquipmentSlot(), assemble(player, piece.get(), shot.look()));
            }
            player.teleportTo(player.level(), origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, Set.of(),
                    shot.back() ? 180.0F : 0.0F, 0.0F, false);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set noon");
        });
    }

    private static ItemStack assemble(ServerPlayer player, ArmorPieceItem piece, Look look) {
        ItemStack stack = ToolAssemblyRecipes.entryFor(new ItemStack(piece))
                .flatMap(entry -> ToolAssemblyRecipes.assemble(player.registryAccess(), entry,
                        look.materials().subList(0, entry.constants().parts().size()).stream()
                                .map(name -> Identifier.fromNamespaceAndPath(Forgeweave.MODID, name)).toList()))
                .orElse(ItemStack.EMPTY);
        if (look.decorated() && !stack.isEmpty()) {
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            stack.set(DataComponents.TRIM, new ArmorTrim(
                    player.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.GOLD),
                    player.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SILENCE)));
        }
        return stack;
    }

    private WornFinishHarnessCaptures() {}
}
