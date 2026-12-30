package dev.gkissel.forgeweave.client;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import net.neoforged.fml.ModList;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.StationMenuHost;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.emi.EmiScreenshotHarness;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.JeiScreenshotHarness;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.recipe.GearConversion;

/**
 * {@code -PharnessGearConversionOnly}: a crafting table with a plain item in it and the cursor on what it
 * becomes, the Tool Station warning about a converted part, and the recipe viewer's page.
 */
final class GearConversionHarnessCaptures {
    private static final int SETTLE_TICKS = 25;
    /** The cursor in the corner: the station's panel has the warning, and a tooltip would cover it. */
    private static final int ELSEWHERE = -1;
    private static final int VIEWER = -2;
    /** Small enough for the tooltip to fit beside the grid instead of over it. */
    private static final int GUI_SCALE = 2;

    /**
     * @param enchanting what {@code allowVanillaEnchanting} is meanwhile
     * @param items what goes into the grid's middle or the station's first slots, given the registries
     * @param hover the menu slot under the cursor, {@link #ELSEWHERE}, or {@link #VIEWER} for the viewer's page of an iron pickaxe
     */
    private record Scene(String name, boolean enchanting, Block station, Function<HolderLookup.Provider, List<ItemStack>> items,
            int firstSlot, int hover) {
        static Scene table(String name, boolean enchanting, Function<HolderLookup.Provider, ItemStack> item) {
            return new Scene(name, enchanting, Blocks.CRAFTING_TABLE, registries -> List.of(item.apply(registries)), 5, 0);
        }
    }

    private static final List<Scene> SCENES = List.of(
            Scene.table("conversion_stone_pickaxe", false, registries -> worn(Items.STONE_PICKAXE, 40)),
            Scene.table("conversion_enchanted_sword_on", true, GearConversionHarnessCaptures::sword),
            Scene.table("conversion_enchanted_sword_off", false, GearConversionHarnessCaptures::sword),
            Scene.table("conversion_iron_chestplate", false, registries -> new ItemStack(Items.IRON_CHESTPLATE)),
            Scene.table("conversion_dyed_tunic", false, registries -> {
                ItemStack tunic = new ItemStack(Items.LEATHER_CHESTPLATE);
                tunic.set(DataComponents.DYED_COLOR, new DyedItemColor(0x3366CC, true));
                return tunic;
            }),
            // Another mod's, when its jar is in the harness's mods folder.
            Scene.table("conversion_other_mod", false, registries -> new ItemStack(otherMods())),
            new Scene("conversion_swap_warning", false, ForgeweaveBlocks.TOOL_STATION.get(), registries -> {
                ItemStack head = new ItemStack(ForgeweaveItems.PART_SHOVEL_HEAD.get());
                head.set(ForgeweaveDataComponents.MATERIAL.get(), ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "cobalt"));
                return List.of(GearConversion.of(registries, new ItemStack(Items.IRON_SHOVEL)).orElseThrow().output(), head);
            }, ToolStationMenu.HEAD_SLOT, ELSEWHERE),
            new Scene("conversion_viewer", false, Blocks.CRAFTING_TABLE, registries -> List.of(new ItemStack(Items.IRON_PICKAXE)), 5, VIEWER));

    private static int index;
    private static int ticks;

    /** @return whether every scene is captured */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        Scene scene = SCENES.get(index);
        if (ticks++ == 0) {
            mc.setScreen(null);
            mc.options.guiScale().set(GUI_SCALE);
            mc.resizeDisplay();
            stage(mc, origin, scene);
        }
        if (ticks == SETTLE_TICKS) {
            if (scene.hover() == VIEWER) {
                if (!ModList.get().isLoaded("jei") && ModList.get().isLoaded("emi")) {
                    EmiScreenshotHarness.openUses(new ItemStack(Items.IRON_PICKAXE));
                } else if (!JeiScreenshotHarness.openUses(new ItemStack(Items.IRON_PICKAXE))) {
                    failCheck.accept("{} FAILED: no viewer", new Object[] {scene.name()});
                }
            } else if (mc.screen instanceof AbstractContainerScreen<?> screen) {
                Slot slot = screen.getMenu().getSlot(scene.hover() == ELSEWHERE ? ToolStationMenu.OUTPUT_SLOT : scene.hover());
                if (!slot.hasItem()) {
                    failCheck.accept("{} FAILED: no result", new Object[] {scene.name()});
                }
                boolean elsewhere = scene.hover() == ELSEWHERE;
                PlannerHarnessCaptures.point(mc, elsewhere ? 0 : screen.getGuiLeft() + slot.x + 8,
                        elsewhere ? 0 : screen.getGuiTop() + slot.y + 8,
                        message -> failCheck.accept(message, new Object[0]));
            } else {
                failCheck.accept("{} FAILED: no screen", new Object[] {scene.name()});
            }
        }
        if (ticks == 2 * SETTLE_TICKS - 5) {
            mc.getToasts().clear(); // The items being handed out make advancements. The capture has the frame before it.
        }
        if (ticks < 2 * SETTLE_TICKS) {
            return false;
        }
        ScreenshotHarness.capture(mc, scene.name());
        ticks = 0;
        return ++index == SCENES.size();
    }

    private static void stage(Minecraft mc, BlockPos origin, Scene scene) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING.set(scene.enchanting());
            player.closeContainer();
            player.serverLevel().setBlockAndUpdate(origin, scene.station().defaultBlockState());
            if (player.serverLevel().getBlockEntity(origin) instanceof StationMenuHost station) {
                station.open(player);
            } else {
                player.openMenu(player.serverLevel().getBlockState(origin).getMenuProvider(player.serverLevel(), origin));
            }
            List<ItemStack> items = scene.items().apply(player.registryAccess());
            for (int slot = 0; slot < items.size(); slot++) {
                player.containerMenu.getSlot(scene.firstSlot() + slot).set(items.get(slot));
            }
            player.containerMenu.broadcastChanges();
        });
    }

    private static ItemStack worn(Item item, int damage) {
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(damage);
        return stack;
    }

    private static ItemStack sword(HolderLookup.Provider registries) {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        for (ResourceKey<Enchantment> enchantment : List.of(Enchantments.SHARPNESS, Enchantments.LOOTING)) {
            sword.enchant(registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment), 3);
        }
        return sword;
    }

    private static Item otherMods() {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("immersiveengineering", "pickaxe_steel"))
                .orElse(Items.IRON_PICKAXE);
    }

    private GearConversionHarnessCaptures() {}
}
