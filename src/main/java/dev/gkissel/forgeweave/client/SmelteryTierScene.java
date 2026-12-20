package dev.gkissel.forgeweave.client;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedChannelBlock;
import dev.gkissel.forgeweave.block.SearedChannelBlock.ChannelConnection;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;

/**
 * The harness's {@code smeltery_tier_<tier>.png} and {@code ..._close.png} scenes: one formed smeltery per core tier whose front
 * wall holds every block that has to match the tier's brick, so a texture that stands out shows up
 * next to the brick it should match. The close-up looks at the drain, its faucet and the basin. Every
 * shot is built on the same spot, one after another.
 */
final class SmelteryTierScene {
    private static final int HALF_WIDTH = 3;
    private static final int DEPTH = 3;
    private static final int HEIGHT = 3;

    private SmelteryTierScene() {}

    static String fileName(SmelteryCore tier, boolean closeUp) {
        return "smeltery_tier_" + tier.getSerializedName() + (closeUp ? "_close" : "");
    }

    /** @return whether the smeltery formed */
    static boolean place(ServerPlayer player, BlockPos corePos, SmelteryCore tier, boolean closeUp) {
        ServerLevel level = player.level();
        for (BlockPos pos : BlockPos.betweenClosed(corePos.offset(-HALF_WIDTH - 1, 0, -DEPTH - 1),
                corePos.offset(HALF_WIDTH + 1, HEIGHT, 2))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (int x = -HALF_WIDTH - 1; x <= HALF_WIDTH + 1; x++) {
            for (int z = -DEPTH - 1; z <= 0; z++) {
                set(level, corePos.offset(x, -1, z), ForgeweaveBlocks.SEARED_BRICKS.get(), tier);
                boolean wall = Math.abs(x) == HALF_WIDTH + 1 || z == 0 || z == -DEPTH - 1;
                for (int y = 0; wall && y < HEIGHT; y++) {
                    set(level, corePos.offset(x, y, z), ForgeweaveBlocks.SEARED_BRICKS.get(), tier);
                }
            }
        }
        Block brick = ForgeweaveBlocks.SEARED_BRICKS.get();
        Block[][] front = { // bottom course first, west to east, the core in the middle of the lowest
                {ForgeweaveBlocks.SEARED_TANK.get(), brick, ForgeweaveBlocks.SEARED_COBBLESTONE.get(), brick,
                        ForgeweaveBlocks.ENERGIZED_TANK.get(), ForgeweaveBlocks.SEARED_GAUGE.get(), brick},
                {ForgeweaveBlocks.SEARED_DRAIN.get(), brick, ForgeweaveBlocks.SEARED_DUCT.get(), brick,
                        ForgeweaveBlocks.SEARED_CHUTE.get(), brick, ForgeweaveBlocks.SEARED_SMALL_BRICKS.get()},
                {ForgeweaveBlocks.SEARED_GLASS.get(), ForgeweaveBlocks.SEARED_GLASS.get(), brick,
                        ForgeweaveBlocks.SEARED_WINDOW.get(), brick, ForgeweaveBlocks.SEARED_TANK.get(), brick}};
        for (int y = 0; y < HEIGHT; y++) {
            for (int i = 0; i < front[y].length; i++) {
                BlockPos pos = corePos.offset(i - HALF_WIDTH, y, 0);
                set(level, pos, front[y][i], tier);
                if (level.getBlockEntity(pos) instanceof SearedTankBlockEntity tank) {
                    tank.tank().fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY / 2),
                            false);
                }
            }
        }
        BlockState faucet = ForgeweaveBlocks.FAUCET.get().defaultBlockState().setValue(FaucetBlock.FACING, Direction.NORTH);
        BlockPos drainFaucet = corePos.offset(-HALF_WIDTH, 1, 1);
        follow(level, drainFaucet, faucet);
        level.setBlockAndUpdate(drainFaucet.below(), ForgeweaveBlocks.CASTING_BASIN.get().defaultBlockState());
        // The other faucet pours from the tank into a channel run that ends over the casting table.
        BlockPos tankFaucet = corePos.offset(HALF_WIDTH - 1, 2, 1);
        BlockPos run = tankFaucet.below();
        BlockState channel = ForgeweaveBlocks.SEARED_CHANNEL.get().defaultBlockState();
        follow(level, tankFaucet, faucet);
        level.setBlockAndUpdate(run.east().below(), ForgeweaveBlocks.CASTING_TABLE.get().defaultBlockState());
        follow(level, run, channel);
        // Opens the first channel's east arm, and the update that follows brings the tier back here.
        level.setBlockAndUpdate(run.east(), channel.setValue(SearedChannelBlock.WEST, ChannelConnection.IN)
                .setValue(SearedChannelBlock.DOWN, true));
        level.setBlockAndUpdate(corePos, core(tier).defaultBlockState().setValue(SmelteryControllerBlock.FACING, Direction.SOUTH));

        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        if (closeUp) {
            player.teleportTo(corePos.getX() - 0.7, corePos.getY() + 0.5, corePos.getZ() + 3.6);
            player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(drainFaucet).subtract(0, 0.3, 0.4));
        } else {
            player.teleportTo(corePos.getX() + 2.5, corePos.getY() + 1.2, corePos.getZ() + 5.0);
            player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(corePos.above()));
        }
        if (!(level.getBlockEntity(corePos) instanceof SmelteryControllerBlockEntity controller)) {
            return false;
        }
        controller.updateStructure();
        return controller.isFormed();
    }

    /** Places a faucet or channel and lets it take the tier of whatever feeds it. */
    private static void follow(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(state, level, pos));
    }

    private static Block core(SmelteryCore tier) {
        return switch (tier) {
            case STANDARD -> ForgeweaveBlocks.STANDARD_CORE.get();
            case NETHER -> ForgeweaveBlocks.NETHER_CORE.get();
            case END -> ForgeweaveBlocks.END_CORE.get();
            case DEEP -> ForgeweaveBlocks.DEEP_CORE.get();
        };
    }

    /** Places {@code block} facing the camera and already at {@code tier}, so no tier wave has to run. */
    private static void set(ServerLevel level, BlockPos pos, Block block, SmelteryCore tier) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(SearedTier.TIER)) {
            state = state.setValue(SearedTier.TIER, tier);
        }
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
        }
        level.setBlockAndUpdate(pos, state);
    }
}
