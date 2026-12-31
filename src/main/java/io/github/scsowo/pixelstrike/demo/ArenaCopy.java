package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;

/** Server-thread column copy. Match worlds are dedicated void dimensions, never edit the source. */
final class ArenaCopy {
    private static final class Footprint extends SavedData {
        int[] area=new int[0];
        static Footprint load(CompoundTag n) {
            var f=new Footprint();
            f.area=n.getIntArray("area");
            return f;
        }
        public CompoundTag save(CompoundTag n) {n.putIntArray("area",area);return n;}
    }
    private final ServerLevel source,target;
    private final Footprint saved;
    private final int[] next;
    private int[] box;
    private int x,z,y;
    private boolean clearing,done;
    private final BlockPos.MutableBlockPos cursor=new BlockPos.MutableBlockPos();
    private LevelChunk from,to;

    ArenaCopy(ServerLevel source,ServerLevel target,int[] bounds) {
        if(!Rooms.instance(target) || source!=target.getServer().overworld() || source==target
                || !target.players().isEmpty() || !Arena.valid(bounds,true)) throw new IllegalArgumentException();
        this.source=source;
        this.target=target;
        next=bounds.clone();
        saved=target.getDataStorage().computeIfAbsent(Footprint::load,Footprint::new,"pixelstrike_copy");
        clearing=Arena.valid(saved.area,true);
        if(clearing) start(saved.area);
        else beginCopy();
    }

    private void beginCopy() {
        saved.area=next;
        saved.setDirty();
        clearing=false;
        start(next);
    }
    private void start(int[] bounds) {
        box=bounds;
        x=box[0];z=box[4];y=target.getMinBuildHeight();
        from=to=null;
    }
    // Arena bounds are horizontal. Include foundations, roofs and fixed spawns at any height.
    boolean step(long deadline) {
        if(!target.players().isEmpty()) throw new IllegalStateException("occupied instance");
        int budget=65536;
        do {
            if(to==null || to.getPos().x!=(x>>4) || to.getPos().z!=(z>>4)) {
                to=target.getChunk(x>>4,z>>4);
                from=clearing?null:source.getChunk(x>>4,z>>4);
            }
            int index=target.getSectionIndex(y);
            if(to.getSection(index).hasOnlyAir() && (clearing || from.getSection(index).hasOnlyAir())) {
                y=(y|15)+1;
            } else {
                cursor.set(x,y++,z);
                copyBlock();
            }
            if(y>=target.getMaxBuildHeight()) {
                y=target.getMinBuildHeight();
                if(++x>box[1]) {x=box[0];z++;}
                if(z>box[5]) {
                    if(clearing) beginCopy();
                    else done=true;
                }
            }
        } while(!done && --budget>0 && (budget%128!=0 || System.nanoTime()<deadline));
        return done;
    }

    private void copyBlock() {
        var old=to.getBlockState(cursor);
        var block=clearing?Blocks.AIR.defaultBlockState():from.getBlockState(cursor);
        // Never import executable logic or transport players outside the room.
        if(block.getBlock() instanceof GameMasterBlock || block.is(Blocks.END_PORTAL)
                || block.is(Blocks.NETHER_PORTAL) || block.is(Blocks.END_GATEWAY))
            block=Blocks.AIR.defaultBlockState();
        if(old==block && !block.hasBlockEntity()) return;
        var pos=cursor.immutable();
        if(old.hasBlockEntity()) {
            target.removeBlockEntity(pos);
            target.setBlock(pos,Blocks.AIR.defaultBlockState(),BlockSnapshot.TEMPORARY);
        }
        if(block!=old || old.hasBlockEntity()) target.setBlock(pos,block,BlockSnapshot.TEMPORARY);
        // Preserve decorative text and patterns. Do not duplicate container contents or mod capabilities.
        if(block.getBlock() instanceof SignBlock || block.getBlock() instanceof AbstractBannerBlock) {
            var src=from.getBlockEntity(pos);
            var dst=to.getBlockEntity(pos);
            if(src!=null && dst!=null && src.getType()==dst.getType()) {
                var n=src.saveWithoutMetadata();
                n.remove("ForgeCaps");
                n.remove("ForgeData");
                dst.load(n);
                dst.setChanged();
            }
        }
    }
}
