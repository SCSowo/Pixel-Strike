package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraftforge.gametest.*;
import java.util.Arrays;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class RadarPreviewGameTest {
    @GameTest(template="rollback",timeoutTicks=60)
    public static void savedRadar(GameTestHelper h) {
        var level=h.getLevel();
        // A detached chunk with a wall and a roof, crossing a section boundary below Y=0.
        var pos=new ChunkPos(-12,15);
        var chunk=new LevelChunk(level,pos);
        for(int x=0;x<16;x++) for(int z=0;z<16;z++) {
            for(int y=-33;y<=-23;y++) {
                if(y!=-33 && y!=-23 && (x!=7 || z==8 || y>-29)) continue;
                chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x,y&15,z,Blocks.STONE.defaultBlockState());
            }
        }
        var saved=new RadarChunk(ChunkSerializer.write(level,chunk),-32);
        var live=new RadarFloor(16);
        var preview=new RadarFloor(16);
        var cursor=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++) {
            int x=pos.getMinBlockX()+i%16,z=pos.getMinBlockZ()+i/16;
            live.sample(chunk,cursor,x,z,i,-32);
            preview.sample(saved,cursor,x,z,i,-32);
        }
        h.assertTrue(Arrays.equals(live.floors,preview.floors),"saved section decoding");
        var area=new RadarFloor.Area(pos.getMinBlockX(),pos.getMinBlockZ(),16,-32);
        var map=new CompoundTag();
        map.putIntArray("t",Arena.zone(new BlockPos(area.left()+1,-32,area.top()+1),
                new BlockPos(area.left()+3,-32,area.top()+3)));
        live.rebuild(map,area,new BlockPos(area.left()+2,-32,area.top()+2));
        preview.rebuild(map,area,null);
        h.assertTrue(preview.paths[7]==0 && preview.paths[8*16+7]!=0 && preview.paths[15]==1<<6,"door and wall");
        for(int i=0;i<256;i++)
            h.assertTrue(live.color(i)==RadarFloor.rgba(preview.shade(i)),"radar colour "+i);
        h.succeed();
    }
}
