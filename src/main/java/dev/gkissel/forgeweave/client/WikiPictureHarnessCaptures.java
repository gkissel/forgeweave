package dev.gkissel.forgeweave.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.stream.StreamSupport;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

/**
 * {@link ScreenshotHarness}'s pictures for the wiki, {@code -PharnessWikiPictures=<list>}: every item of
 * the list as an inventory slot draws it, on a transparent ground, and a first smeltery in the world.
 *
 * <p>The list has one entry a line. {@code minecraft:gravel} draws that item. {@code #minecraft:planks 4}
 * draws up to four items of the tag, and {@code tags.txt} next to the pictures says which they were.
 * {@code tool forgeweave:pickaxe cobalt} draws a tool with a head of that material. The wiki's
 * {@code scripts/pictures.mjs} writes the list and takes in the result.
 */
final class WikiPictureHarnessCaptures {

    /** Sixteen times the size of a slot at GUI scale 2; the wiki's script averages it down. */
    private static final int SIZE = 512;
    private static final int SETTLE_TICKS = 100;

    private static int ticks;

    /** @return whether every picture is taken */
    static boolean tick(Minecraft mc, BlockPos origin, File screenshots, BiConsumer<String, Object[]> failCheck) {
        BlockPos base = origin.offset(-2, 0, 4);
        if (ticks++ == 0) {
            drawList(mc, new File(screenshots, "wiki"), failCheck);
            stageSmeltery(mc, base);
        }
        if (ticks == SETTLE_TICKS / 2) {
            mc.getSingleplayerServer().execute(() -> {
                ServerLevel level = mc.getSingleplayerServer().getPlayerList().getPlayers().get(0).serverLevel();
                if (level.getBlockEntity(base.offset(2, 1, 4)) instanceof SmelteryControllerBlockEntity core) {
                    core.tank().fill(new FluidStack(ForgeweaveFluids.GOLD.still().get(), 4 * 1152), IFluidHandler.FluidAction.EXECUTE);
                }
            });
        }
        mc.options.hideGui = true;
        mc.getToasts().clear();
        ArmorStand camera = new ArmorStand(mc.level, base.getX() + 6.2, base.getY() + 2.9, base.getZ() + 8.6);
        camera.setInvisible(true);
        camera.moveTo(camera.getX(), camera.getY(), camera.getZ(), 149.0F, 31.0F);
        camera.setYHeadRot(149.0F);
        camera.yHeadRotO = 149.0F;
        camera.xRotO = 31.0F;
        mc.setCameraEntity(camera);
        if (ticks < SETTLE_TICKS) {
            return false;
        }
        ScreenshotHarness.capture(mc, "wiki_first_smeltery");
        mc.setCameraEntity(mc.player);
        return true;
    }

    private static void drawList(Minecraft mc, File dir, BiConsumer<String, Object[]> failCheck) {
        List<String> tags = new ArrayList<>();
        try {
            Files.createDirectories(dir.toPath());
            for (String line : Files.readAllLines(Path.of(System.getProperty("forgeweave.screenshot_harness_wiki_pictures")))) {
                String[] words = line.strip().split(" ");
                if (words[0].isEmpty()) {
                    continue;
                }
                if (words[0].equals("tool")) {
                    ServerPlayer player = mc.getSingleplayerServer().getPlayerList().getPlayers().get(0);
                    ItemStack tool = ScreenshotHarness.assembleForDisplay(player, item(words[1]), words[2]);
                    draw(mc, tool, new File(dir, words[1].split(":")[1] + "_of_" + words[2] + ".png"));
                } else if (words[0].startsWith("#")) {
                    TagKey<Item> tag = TagKey.create(Registries.ITEM, ResourceLocation.parse(words[0].substring(1)));
                    List<Item> items = StreamSupport.stream(BuiltInRegistries.ITEM.getTagOrEmpty(tag).spliterator(), false)
                            .map(holder -> holder.value()).limit(Integer.parseInt(words[1])).toList();
                    for (Item item : items) {
                        draw(mc, new ItemStack(item), new File(dir, fileName(item)));
                    }
                    tags.add(words[0] + " " + String.join(" ", items.stream().map(i -> BuiltInRegistries.ITEM.getKey(i).toString()).toList()));
                } else {
                    Item item = item(words[0]);
                    draw(mc, new ItemStack(item), new File(dir, fileName(item)));
                }
            }
            Files.write(dir.toPath().resolve("tags.txt"), tags);
        } catch (IOException e) {
            failCheck.accept("wiki pictures: {}", new Object[] {e});
        }
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id))
                .orElseThrow(() -> new IllegalArgumentException("no item " + id));
    }

    private static String fileName(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return id.getNamespace() + "_" + id.getPath() + ".png";
    }

    /** Draws a stack the way a slot does, into a picture of its own with nothing behind it. */
    private static void draw(Minecraft mc, ItemStack stack, File file) throws IOException {
        TextureTarget target = new TextureTarget(SIZE, SIZE, true, Minecraft.ON_OSX);
        target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0F, 16.0F, 16.0F, 0.0F, 1000.0F, 21000.0F), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.translation(0.0F, 0.0F, -11000.0F);
        RenderSystem.applyModelViewMatrix();
        Lighting.setupFor3DItems();
        GuiGraphics graphics = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        graphics.renderItem(stack, 0, 0);
        graphics.flush();
        try (NativeImage image = new NativeImage(SIZE, SIZE, false)) {
            RenderSystem.bindTexture(target.getColorTextureId());
            image.downloadTexture(0, false);
            image.flipY();
            image.writeToFile(file);
        } finally {
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            target.destroyBuffers();
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    /** The smallest smeltery the guide book draws, 3x3 inside, with a faucet over a Casting Table. */
    private static void stageSmeltery(Minecraft mc, BlockPos base) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            ServerLevel level = player.serverLevel();
            level.setDayTime(5000);
            BlockState bricks = ForgeweaveBlocks.SEARED_BRICKS.get().defaultBlockState();
            for (int x = -6; x <= 10; x++) {
                for (int z = -8; z <= 9; z++) {
                    level.setBlockAndUpdate(base.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState());
                    for (int y = 0; y <= 7; y++) {
                        level.setBlockAndUpdate(base.offset(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            for (int x = 0; x <= 4; x++) {
                for (int z = 0; z <= 4; z++) {
                    boolean inside = x > 0 && x < 4 && z > 0 && z < 4;
                    boolean corner = (x == 0 || x == 4) && (z == 0 || z == 4);
                    if (inside) {
                        level.setBlockAndUpdate(base.offset(x, 0, z), bricks);
                    } else if (!corner) {
                        level.setBlockAndUpdate(base.offset(x, 1, z), bricks);
                        level.setBlockAndUpdate(base.offset(x, 2, z), bricks);
                    }
                }
            }
            level.setBlockAndUpdate(base.offset(1, 1, 4), ForgeweaveBlocks.SEARED_TANK.get().defaultBlockState());
            level.setBlockAndUpdate(base.offset(2, 1, 4), facing(ForgeweaveBlocks.STANDARD_CORE.get(), Direction.SOUTH));
            level.setBlockAndUpdate(base.offset(3, 1, 4), facing(ForgeweaveBlocks.SEARED_DRAIN.get(), Direction.SOUTH));
            // A faucet faces the block it hangs on.
            level.setBlockAndUpdate(base.offset(3, 1, 5), facing(ForgeweaveBlocks.FAUCET.get(), Direction.NORTH));
            level.setBlockAndUpdate(base.offset(3, 0, 5), ForgeweaveBlocks.CASTING_TABLE.get().defaultBlockState());
            if (level.getBlockEntity(base.offset(1, 1, 4)) instanceof SearedTankBlockEntity tank) {
                tank.tank().fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
            }
        });
    }

    private static BlockState facing(Block block, Direction direction) {
        BlockState state = block.defaultBlockState();
        for (Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty facing) {
                return state.setValue(facing, direction);
            }
        }
        throw new IllegalArgumentException(block + " has no direction");
    }

    private WikiPictureHarnessCaptures() {}
}
