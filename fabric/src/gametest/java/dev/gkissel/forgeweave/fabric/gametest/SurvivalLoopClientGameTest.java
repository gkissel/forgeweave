package dev.gkissel.forgeweave.fabric.gametest;

import static dev.gkissel.forgeweave.fabric.gametest.support.RealPlayer.check;
import static dev.gkissel.forgeweave.fabric.gametest.support.RealPlayer.part;

import java.util.Map;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import dev.gkissel.forgeweave.block.CastingBlockEntity;
import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.client.PartBuilderScreen;
import dev.gkissel.forgeweave.client.SmelteryScreen;
import dev.gkissel.forgeweave.client.StencilTableScreen;
import dev.gkissel.forgeweave.client.ToolStationScreen;
import dev.gkissel.forgeweave.fabric.gametest.support.RealPlayer;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.menu.PartBuilderMenu;
import dev.gkissel.forgeweave.menu.StencilTableMenu;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;
import dev.gkissel.forgeweave.tool.ToolLevel;

/**
 * The whole way through the mod in survival on a dedicated server: patterns, parts, a stone pickaxe, a
 * smeltery, a gold cast, an iron pickaxe, armor, a modifier and a tool level. The player starts with the raw
 * materials and finds the stations and the smeltery's walls standing. Everything after that is clicks and keys.
 */
public final class SurvivalLoopClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.getInput().resizeWindow(1920, 1080);
        try (TestDedicatedServerContext server = context.worldBuilder().createServer();
                TestDedicatedServerConnection connection = server.connect()) {
            connection.waitForChunksRender();
            server.runCommand("time set noon");
            server.runCommand("gamerule spawn_mobs false");
            server.runCommand("gamemode survival @a");
            new Run(new RealPlayer(context, server, "loop_")).play();
        }
    }

    private static final class Run {
        private final RealPlayer player;
        private final BlockPos start;
        private final BlockPos stencilTable;
        private final BlockPos partBuilder;
        private final BlockPos toolStation;
        private final BlockPos core;
        private final BlockPos lavaTank;
        private final BlockPos faucet;
        private final BlockPos castingTable;

        Run(RealPlayer player) {
            this.player = player;
            start = player.feet();
            stencilTable = start.offset(-2, 0, 2);
            partBuilder = start.offset(0, 0, 2);
            toolStation = start.offset(2, 0, 2);
            core = start.offset(8, 0, 0);
            lavaTank = core.west();
            faucet = core.offset(1, 1, 1);
            castingTable = faucet.below();
        }

        void play() {
            build();
            player.give(new ItemStack(ForgeweaveItems.PATTERN_BLANK.get(), 3), new ItemStack(Items.COBBLESTONE, 8),
                    new ItemStack(Items.OAK_PLANKS, 8), new ItemStack(Items.LAVA_BUCKET), new ItemStack(Items.RAW_GOLD, 4),
                    new ItemStack(ForgeweaveItems.STANDARD_CORE.get()), new ItemStack(Items.REDSTONE, 16));
            partsAndTool();
            smeltery();
            castAndIronPickaxe();
            armor();
            modifierAndLevel();
        }

        /** The stations, a rock face with iron ore in it, and a smeltery that only lacks its core and its lava. */
        private void build() {
            player.onServer(server -> {
                Level level = server.level();
                level.setBlockAndUpdate(stencilTable, ForgeweaveBlocks.STENCIL_TABLE.get().defaultBlockState());
                level.setBlockAndUpdate(partBuilder, ForgeweaveBlocks.PART_BUILDER.get().defaultBlockState());
                level.setBlockAndUpdate(toolStation, ForgeweaveBlocks.TOOL_STATION.get().defaultBlockState());
                for (int x = -2; x <= 2; x++) {
                    level.setBlockAndUpdate(ore(x), Blocks.IRON_ORE.defaultBlockState());
                    level.setBlockAndUpdate(ore(x).above(), Blocks.STONE.defaultBlockState());
                }
                BlockState brick = ForgeweaveBlocks.SEARED_BRICKS.get().defaultBlockState();
                for (int x = -2; x <= 2; x++) {
                    for (int z = -2; z <= 0; z++) {
                        for (int y = -1; y <= 1; y++) {
                            boolean inside = Math.abs(x) < 2 && z == -1 && y >= 0;
                            level.setBlockAndUpdate(core.offset(x, y, z), inside ? Blocks.AIR.defaultBlockState() : brick);
                        }
                    }
                }
                level.setBlockAndUpdate(core, Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(lavaTank, ForgeweaveBlocks.SEARED_TANK.get().defaultBlockState());
                level.setBlockAndUpdate(faucet.north(), ForgeweaveBlocks.SEARED_DRAIN.get().defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
                level.setBlockAndUpdate(faucet, ForgeweaveBlocks.FAUCET.get().defaultBlockState()
                        .setValue(FaucetBlock.FACING, Direction.NORTH));
                level.setBlockAndUpdate(castingTable, ForgeweaveBlocks.CASTING_TABLE.get().defaultBlockState());
            });
        }

        private BlockPos ore(int x) {
            return start.offset(x, 0, -2);
        }

        private void partsAndTool() {
            Map<Item, Item> patterns = Map.of(ForgeweaveItems.PATTERN_PICKAXE_HEAD.get(), Items.COBBLESTONE,
                    ForgeweaveItems.PATTERN_TOOL_BINDING.get(), Items.OAK_PLANKS,
                    ForgeweaveItems.PATTERN_TOOL_HANDLE.get(), Items.OAK_PLANKS);
            player.open(stencilTable, StencilTableScreen.class);
            for (Item pattern : patterns.keySet()) {
                player.putIn(ForgeweaveItems.PATTERN_BLANK.get());
                for (int button = 0; button < StencilTableMenu.PATTERNS.size(); button++) {
                    if (StencilTableMenu.PATTERNS.get(button).get() == pattern) {
                        player.press(button);
                    }
                }
                player.quickMove(slot -> slot.index == StencilTableMenu.OUTPUT_SLOT);
                check("no " + pattern, player.has(stack -> stack.is(pattern)));
            }
            player.picture("01_stencil_table");
            player.close();

            player.open(partBuilder, PartBuilderScreen.class);
            patterns.forEach((pattern, material) -> {
                player.putIn(pattern);
                player.putIn(material);
                if (pattern == ForgeweaveItems.PATTERN_PICKAXE_HEAD.get()) {
                    player.picture("02_part_builder");
                }
                player.takeOut(PartBuilderMenu.OUTPUT_SLOT);
                player.quickMove(slot -> slot.index < PartBuilderMenu.CONTAINER_SLOTS);
            });
            player.close();
            check("a stone pickaxe head", player.has(stack -> isPart(stack, ForgeweaveItems.PART_PICKAXE_HEAD.get(), "stone")));

            buildPickaxe("03_stone_pickaxe");
            player.hold(ForgeweaveItems.TOOL_PICKAXE.get());
            for (int x = -1; x <= 1; x++) {
                player.lookAt(ore(x));
                player.startMining(ore(x));
                if (x == 0) {
                    player.picture("04_mining_iron_ore");
                }
                player.finishMining(ore(x), 300);
            }
            player.give(new ItemStack(Items.RAW_IRON, 9)); // what a few more of the same would bring
        }

        private void buildPickaxe(String picture) {
            player.open(toolStation, ToolStationScreen.class);
            player.press(ToolStationTabs.indexOfTool(ForgeweaveItems.TOOL_PICKAXE.get()));
            player.putIn(stack -> stack.getItem() instanceof PartItem);
            player.hover(ToolStationMenu.OUTPUT_SLOT, 176, 171);
            player.picture(picture);
            player.takeOut(ToolStationMenu.OUTPUT_SLOT);
            player.close();
            check("a pickaxe", player.has(stack -> stack.is(ForgeweaveItems.TOOL_PICKAXE.get())));
        }

        private void smeltery() {
            player.standAt(core.offset(0, 0, 3));
            player.hold(ForgeweaveItems.STANDARD_CORE.get());
            player.use(core.north().below()); // seen through the gap the core goes in
            check("the core must stand in the wall", player.blockAt(core).is(ForgeweaveBlocks.STANDARD_CORE.get()));
            player.hold(Items.LAVA_BUCKET);
            player.use(lavaTank);
            check("the lava must be in the tank", player.held().is(Items.BUCKET));
            player.waitFor("the lava to be 1000 mB", server -> server.level().getBlockEntity(lavaTank)
                    instanceof SearedTankBlockEntity tank && tank.tank().getAmountAsInt(0) == 1000, 20);
            player.waitFor("the smeltery to form", server -> core(server).isFormed(), 100);

            player.hold(ItemStack::isEmpty);
            player.open(core, SmelteryScreen.class);
            player.putIn(Items.RAW_GOLD);
            player.waitTicks(20);
            player.picture("05_melting_gold");
            player.close();
            player.waitFor("288 mB of gold", server -> molten(server, ForgeweaveFluids.GOLD) >= 288, 1200);
        }

        private void castAndIronPickaxe() {
            // A spare head to shape the cast with.
            player.give(part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "wood"));
            cast(ForgeweaveItems.PART_PICKAXE_HEAD.get(), ForgeweaveItems.CAST_PICKAXE_HEAD.get(), "06_pouring_the_cast");
            player.hold(ItemStack::isEmpty);
            player.open(core, SmelteryScreen.class);
            player.putIn(Items.RAW_IRON);
            player.waitTicks(40);
            player.picture("07_melting_iron");
            player.close();
            player.waitFor("864 mB of iron", server -> molten(server, ForgeweaveFluids.IRON) >= 864, 2400);
            // The gold that is left would pour first, so the player picks the iron in the tank.
            int[] iron = new int[1];
            player.onServer(server -> {
                var fluids = core(server).tank().fluids();
                while (!fluids.get(iron[0]).is(ForgeweaveFluids.IRON.still().get())) {
                    iron[0]++;
                }
            });
            player.open(core, SmelteryScreen.class);
            player.press(iron[0]);
            player.close();
            cast(ForgeweaveItems.CAST_PICKAXE_HEAD.get(), ForgeweaveItems.PART_PICKAXE_HEAD.get(), "08_pouring_iron");
            check("an iron pickaxe head", player.has(stack -> isPart(stack, ForgeweaveItems.PART_PICKAXE_HEAD.get(), "iron")));
        }

        /** Puts {@code shape} on the casting table, opens the faucet, and takes {@code result} off once it is hard. */
        private void cast(Item shape, Item result, String picture) {
            player.standAt(castingTable.offset(0, 0, 2));
            player.hold(shape);
            player.use(castingTable);
            player.hold(ItemStack::isEmpty);
            player.use(faucet);
            player.lookAt(castingTable);
            player.waitTicks(6);
            player.picture(picture);
            player.waitFor(result + " on the table", server -> table(server).output().is(result) || table(server).input().is(result), 600);
            player.use(castingTable);
            check("no " + result + " in the inventory", player.has(stack -> stack.is(result)));
            if (!tableEmpty()) {
                player.use(castingTable); // the cast itself
            }
        }

        private boolean tableEmpty() {
            boolean[] empty = new boolean[1];
            player.onServer(server -> empty[0] = table(server).input().isEmpty());
            return empty[0];
        }

        private void armor() {
            Item clayBoots = ForgeweaveItems.CLAY_CASTS.get("plating_boots").get();
            Item clayMaille = ForgeweaveItems.CLAY_CASTS.get("maille").get();
            player.give(new ItemStack(clayBoots), new ItemStack(clayMaille));
            cast(clayBoots, ForgeweaveItems.PART_PLATING_BOOTS.get(), "09_casting_a_plating");
            cast(clayMaille, ForgeweaveItems.PART_MAILLE.get(), "10_casting_maille");

            player.standAt(start);
            player.open(toolStation, ToolStationScreen.class);
            player.press(ToolStationTabs.indexOfTool(ForgeweaveItems.ARMOR_BOOTS.get()));
            player.putIn(ForgeweaveItems.PART_PLATING_BOOTS.get());
            player.putIn(ForgeweaveItems.PART_MAILLE.get());
            player.hover(ToolStationMenu.OUTPUT_SLOT, 176, 171);
            player.picture("11_boots_at_the_station");
            player.takeOut(ToolStationMenu.OUTPUT_SLOT);
            player.close();
            player.hold(ForgeweaveItems.ARMOR_BOOTS.get());
            player.use(start.offset(0, -1, 1)); // the ground: a right click puts them on
            player.waitFor("the boots to be worn", server ->
                    server.getItemBySlot(EquipmentSlot.FEET).is(ForgeweaveItems.ARMOR_BOOTS.get()) && server.getArmorValue() > 0, 40);
        }

        private void modifierAndLevel() {
            player.onServer(server -> { // the stone one has done its work
                for (int slot = 0; slot < server.getInventory().getContainerSize(); slot++) {
                    if (server.getInventory().getItem(slot).is(ForgeweaveItems.TOOL_PICKAXE.get())) {
                        server.getInventory().setItem(slot, ItemStack.EMPTY);
                    }
                }
            });
            player.give(part(ForgeweaveItems.PART_TOOL_BINDING.get(), "wood"), part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "wood"));
            buildPickaxe("12_iron_pickaxe");

            player.open(toolStation, ToolStationScreen.class);
            player.press(ToolStationTabs.REPAIR);
            player.putIn(ForgeweaveItems.TOOL_PICKAXE.get());
            player.putIn(Items.REDSTONE);
            player.hover(ToolStationMenu.OUTPUT_SLOT, 176, 171);
            player.picture("13_haste_at_the_station");
            player.takeOut(ToolStationMenu.OUTPUT_SLOT);
            player.close();
            player.hold(ForgeweaveItems.TOOL_PICKAXE.get());
            check("the pickaxe must have haste", !player.held().getOrDefault(
                    ForgeweaveDataComponents.MODIFIERS.get(), java.util.List.of()).isEmpty());

            // Two short of a level, so that two blocks of stone bring it.
            player.onServer(server -> server.getMainHandItem().set(ForgeweaveDataComponents.TOOL_LEVEL.get(), new ToolLevel(0, 498, 0)));
            player.mine(ore(0).above(), 200);
            player.mine(ore(1).above(), 200);
            player.picture("14_level_up");
            check("the pickaxe must be level 1, is " + ToolLevel.of(player.held()), ToolLevel.of(player.held()).level() == 1);
        }

        private SmelteryControllerBlockEntity core(ServerPlayer server) {
            return (SmelteryControllerBlockEntity) server.level().getBlockEntity(core);
        }

        private CastingBlockEntity table(ServerPlayer server) {
            return (CastingBlockEntity) server.level().getBlockEntity(castingTable);
        }

        private int molten(ServerPlayer server, ForgeweaveFluids.MoltenMetal metal) {
            return core(server).tank().fluids().stream().filter(fluid -> fluid.is(metal.still().get()))
                    .mapToInt(fluid -> fluid.getAmount()).sum();
        }

        private static boolean isPart(ItemStack stack, Item part, String material) {
            return ItemStack.isSameItemSameComponents(stack, part(part, material));
        }
    }
}
