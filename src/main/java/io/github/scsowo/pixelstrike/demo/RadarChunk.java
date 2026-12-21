package io.github.scsowo.pixelstrike.demo;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.FluidState;
import java.util.HashMap;
import java.util.Map;

/** Read only the saved block palettes intersecting the same vertical slice as the live radar. */
final class RadarChunk implements BlockGetter {
    private static final Codec<PalettedContainer<BlockState>> STATES=PalettedContainer.codecRW(
            Block.BLOCK_STATE_REGISTRY,BlockState.CODEC,PalettedContainer.Strategy.SECTION_STATES,
            Blocks.AIR.defaultBlockState());
    private final Map<Integer,PalettedContainer<BlockState>> sections=new HashMap<>();
    private final int bottom,chunkX,chunkZ;
    RadarChunk(CompoundTag chunk,int base) {
        bottom=base-7;
        chunkX=chunk.getInt("xPos");
        chunkZ=chunk.getInt("zPos");
        for(var tag:chunk.getList("sections",Tag.TAG_COMPOUND)) {
            var section=(CompoundTag)tag;
            int y=section.getByte("Y");
            if(y<(bottom>>4) || y>((bottom+25)>>4) || !section.contains("block_states")) continue;
            STATES.parse(NbtOps.INSTANCE,section.getCompound("block_states")).result()
                    .ifPresent(states->sections.put(y,states));
        }
    }

    @Override public int getHeight() { return 26; }
    @Override public int getMinBuildHeight() { return bottom; }
    @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public BlockState getBlockState(BlockPos pos) {
        if((pos.getX()>>4)!=chunkX || (pos.getZ()>>4)!=chunkZ) return Blocks.AIR.defaultBlockState();
        var states=sections.get(pos.getY()>>4);
        return states==null?Blocks.AIR.defaultBlockState():states.get(pos.getX()&15,pos.getY()&15,pos.getZ()&15);
    }
}
