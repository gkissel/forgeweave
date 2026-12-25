package dev.gkissel.forgeweave.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The Alloy Caster (issue #986). See {@link AlloyCasterBlockEntity} for what it does. */
public class AlloyCasterBlock extends CasterBlock {
    public static final MapCodec<AlloyCasterBlock> CODEC = simpleCodec(AlloyCasterBlock::new);

    public AlloyCasterBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<AlloyCasterBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ForgeweaveBlockEntities.ALLOY_CASTER.get().create(pos, state);
    }
}
