package dev.gkissel.forgeweave.client;

import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;

import dev.gkissel.forgeweave.client.book.BookContent;
import dev.gkissel.forgeweave.client.book.BookScreen;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.JeiScreenshotHarness;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.WornModifiers;

/**
 * {@link ScreenshotHarness}'s pictures of Vital and its hearts (issue #1500), {@code -PharnessVitalOnly}: the
 * health bar with no armor and with a full set at each level, the tooltips, the recipe viewer's pages and the
 * guide book's.
 */
final class VitalHarnessCaptures {

    private static final int SETTLE_TICKS = 40;
    private static final int LEVELS = 3;
    private static final int FERAL_SLOT = InventoryMenu.USE_ROW_SLOT_START;
    private static final int SOVEREIGN_SLOT = FERAL_SLOT + 1;
    private static final int CHESTPLATE_SLOT = InventoryMenu.ARMOR_SLOT_START + 1;

    /** One picture: the set's Vital level, the health the player has, and the screen over it. */
    private record Shot(String name, int level, float health, Screen screen, int hovered) {}

    private enum Screen { NONE, INVENTORY, JEI_SOURCE, JEI_USES, BOOK }

    private static final List<Shot> SHOTS = List.of(
            new Shot("bar_no_vital", 0, 20.0F, Screen.NONE, 0),
            new Shot("bar_level_1", 1, 28.0F, Screen.NONE, 0),
            new Shot("bar_level_2", 2, 36.0F, Screen.NONE, 0),
            new Shot("bar_level_3", 3, 44.0F, Screen.NONE, 0),
            new Shot("bar_level_3_just_put_on", 3, 20.0F, Screen.NONE, 0),
            new Shot("tooltip_feral_heart", 3, 44.0F, Screen.INVENTORY, FERAL_SLOT),
            new Shot("tooltip_sovereign_heart", 3, 44.0F, Screen.INVENTORY, SOVEREIGN_SLOT),
            new Shot("tooltip_chestplate", 3, 44.0F, Screen.INVENTORY, CHESTPLATE_SLOT),
            new Shot("jei_feral_heart", 3, 44.0F, Screen.JEI_SOURCE, FERAL_SLOT),
            new Shot("jei_sovereign_heart", 3, 44.0F, Screen.JEI_SOURCE, SOVEREIGN_SLOT),
            new Shot("jei_feral_heart_uses", 3, 44.0F, Screen.JEI_USES, FERAL_SLOT),
            new Shot("book", 3, 44.0F, Screen.BOOK, 0));

    private static int index;
    private static int ticks;

    /** @return whether every shot is taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        Shot shot = SHOTS.get(index);
        if (ticks++ == 0) {
            mc.setScreen(null);
            stage(mc, origin, shot);
        }
        mc.options.hideGui = false;
        mc.getToasts().clear();
        mc.gui.getChat().clearMessages(false); // The advancements for the armor would cover the hearts.
        if (ticks == SETTLE_TICKS / 2) {
            // Only now: the armor's attributes land on the player's next tick, and cap the health until then.
            var server = mc.getSingleplayerServer();
            server.execute(() -> server.getPlayerList().getPlayers().get(0).setHealth(shot.health()));
            open(mc, shot, failCheck);
        }
        if (mc.screen instanceof InventoryScreen inventory) {
            Slot slot = inventory.getMenu().getSlot(shot.hovered());
            PlannerHarnessCaptures.point(mc, inventory.getGuiLeft() + slot.x + 8, inventory.getGuiTop() + slot.y + 8,
                    problem -> failCheck.accept("vital scene check FAILED: {}", new Object[] {problem}));
        }
        if (ticks < SETTLE_TICKS) {
            return false;
        }
        if (mc.player.getMaxHealth() != 20.0F + 8.0F * shot.level() || mc.player.getHealth() != shot.health()) {
            failCheck.accept("vital scene check FAILED: {} shows {} of {} health", new Object[] {shot.name(),
                    mc.player.getHealth(), mc.player.getMaxHealth()});
        }
        ScreenshotHarness.capture(mc, "vital_" + shot.name());
        ticks = 0;
        index++;
        return index >= SHOTS.size();
    }

    private static void open(Minecraft mc, Shot shot, BiConsumer<String, Object[]> failCheck) {
        ItemStack hovered = mc.player.inventoryMenu.getSlot(shot.hovered()).getItem();
        boolean opened = switch (shot.screen()) {
            case NONE -> true;
            case INVENTORY -> {
                mc.setScreen(new InventoryScreen(mc.player));
                yield true;
            }
            case JEI_SOURCE -> JeiScreenshotHarness.openRecipes(List.of(hovered));
            case JEI_USES -> JeiScreenshotHarness.openUses(hovered);
            case BOOK -> {
                mc.setScreen(new BookScreen(BookContent.sections(mc.level.registryAccess()), "modifiers.vital", null));
                yield true;
            }
        };
        if (!opened) {
            failCheck.accept("vital scene check FAILED: {} did not open", new Object[] {shot.name()});
        }
    }

    private static void stage(Minecraft mc, BlockPos origin, Shot shot) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            player.serverLevel().getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, server);
            player.serverLevel().setDayTime(6000);
            player.setGameMode(GameType.SURVIVAL);
            player.teleportTo(player.serverLevel(), origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 10.0F);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(ForgeweaveItems.FERAL_HEART.get()));
            player.getInventory().setItem(1, new ItemStack(ForgeweaveItems.SOVEREIGN_HEART.get()));
            player.getInventory().setItem(2, new ItemStack(Items.GOLDEN_APPLE));
            player.getInventory().selected = 8;
            for (var piece : List.of(ForgeweaveItems.ARMOR_HELMET, ForgeweaveItems.ARMOR_CHESTPLATE,
                    ForgeweaveItems.ARMOR_LEGGINGS, ForgeweaveItems.ARMOR_BOOTS)) {
                wear(player, piece.get(), shot.level());
            }
        });
    }

    private static void wear(ServerPlayer player, ArmorPieceItem piece, int level) {
        ItemStack stack = ScreenshotHarness.assembleForDisplay(player, piece, "manyullyn");
        if (level > 0) {
            stack.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(WornModifiers.VITAL_ID, level)));
        }
        player.setItemSlot(piece.getEquipmentSlot(), stack);
    }

    private VitalHarnessCaptures() {}
}
