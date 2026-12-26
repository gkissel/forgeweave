package dev.gkissel.forgeweave.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The seared Caster (issue #986). See {@link SearedCasterBlockEntity} for what it does. */
public class SearedCasterBlock extends CasterBlock {
    public static final MapCodec<SearedCasterBlock> CODEC = simpleCodec(SearedCasterBlock::new);

    public SearedCasterBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<SearedCasterBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ForgeweaveBlockEntities.SEARED_CASTER.get().create(pos, state);
    }
}
