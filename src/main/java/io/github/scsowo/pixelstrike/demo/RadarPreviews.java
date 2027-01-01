package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Server-thread queue for static terrain, independent of live match visibility. */
public final class RadarPreviews {
    public static final int MAX_SIZE=640;
    private record Target(ServerLevel level,int slot,int key) {
        CompoundTag map() { return Arena.get(level).slots.getCompound(Integer.toString(slot)); }
    }
    private record Cached(long until,CompoundTag image) {}
    private static final Map<ServerLevel,LinkedHashMap<Integer,Cached>> cache=new WeakHashMap<>();
    private static final Map<ServerPlayer,Target> pending=new LinkedHashMap<>();
    private static final Map<ServerPlayer,Integer> last=new WeakHashMap<>();
    private static Scan scan;

    private RadarPreviews() {}

    public static void request(ServerPlayer player,int slot,String value) {
        if(slot<1 || player.tickCount-last.getOrDefault(player,-10)<3) return;
        var world=player.serverLevel();
        var map=Arena.get(world).slots.getCompound(Integer.toString(slot));
        int key=Arena.radarKey(map);
        if(!Integer.toString(key).equals(value) || !(Arena.ready(map) || Arena.ffaReady(map))) return;
        last.put(player,player.tickCount);
        pending.remove(player);
        var item=cache.computeIfAbsent(world,w->new LinkedHashMap<>(16,0.75f,true)).get(slot);
        if(item!=null && item.until>world.getGameTime() && item.image.getInt("radar")==key) {
            ArenaPackets.send(player,new ArenaPackets.Menu(item.image));
            return;
        }
        pending.put(player,new Target(world,slot,key));
    }

    public static void clear() {
        pending.clear();
        last.clear();
        cache.clear();
        scan=null;
    }
    public static void tick() {
        if(pending.isEmpty() && scan==null) return;
        pending.entrySet().removeIf(e->e.getKey().isRemoved() || e.getKey().serverLevel()!=e.getValue().level);
        if(scan!=null && !pending.containsValue(scan.target)) scan=null;
        if(pending.isEmpty()) return;
        if(scan==null) {
            var next=pending.values().iterator().next();
            var map=next.map();
            if(!(Arena.ready(map) || Arena.ffaReady(map)) || Arena.radarKey(map)!=next.key) {
                pending.values().removeIf(next::equals);
                return;
            }
            scan=new Scan(next,map);
        }
        var target=scan.target;
        CompoundTag image;
        try {
            image=scan.step();
        } catch(RuntimeException ex) {
            PixelStrike.LOGGER.warn("Could not preview radar for slot {}",target.slot,ex);
            image=scan.header();
        }
        if(image==null) return;
        if(Arena.radarKey(target.map())==target.key) {
            var previews=cache.get(target.level);
            previews.put(target.slot,new Cached(target.level.getGameTime()+1200,image));
            if(previews.size()>32) previews.remove(previews.keySet().iterator().next());
            for(var entry:pending.entrySet()) if(target.equals(entry.getValue()))
                ArenaPackets.send(entry.getKey(),new ArenaPackets.Menu(image));
        }
        pending.values().removeIf(target::equals);
        scan=null;
    }

    private record Read(ChunkPos pos,CompletableFuture<Optional<CompoundTag>> data) {}
    private static final class Scan {
        final Target target;
        final CompoundTag map;
        final RadarFloor.Area area;
        final RadarFloor floor;
        final BlockPos.MutableBlockPos cursor=new BlockPos.MutableBlockPos();
        final Queue<Read> reads=new ArrayDeque<>();
        final int firstX,lastX,lastZ;
        int cx,cz;
        CompletableFuture<CompoundTag> result;

        Scan(Target target,CompoundTag map) {
            this.target=target;
            this.map=new CompoundTag();
            for(String key:Arena.KEYS) if(map.contains(key)) this.map.putIntArray(key,map.getIntArray(key).clone());
            area=RadarFloor.area(map,BlockPos.ZERO);
            floor=area.size()<=MAX_SIZE?new RadarFloor(area.size()):null;
            firstX=cx=area.left()>>4;
            cz=area.top()>>4;
            lastX=(area.left()+area.size()-1)>>4;
            lastZ=(area.top()+area.size()-1)>>4;
        }

        // Bound both the work per tick and the number of outstanding region-file reads.
        CompoundTag step() {
            if(floor==null) return header();
            if(result!=null) return result.getNow(null);
            var source=target.level.getChunkSource();
            long until=System.nanoTime()+2_000_000;
            for(int i=0;i<20;i++) {
                if(!reads.isEmpty() && reads.peek().data.isDone()) {
                    var read=reads.remove();
                    read.data.getNow(Optional.empty()).ifPresent(n->{
                        if(n.contains("sections"))
                            sample(read.pos,new RadarChunk(n,area.base()));
                    });
                } else if(cz<=lastZ && reads.size()<16) {
                    var pos=new ChunkPos(cx,cz);
                    var chunk=source.getChunkNow(cx,cz);
                    if(chunk!=null) sample(pos,chunk);
                    else reads.add(new Read(pos,source.chunkMap.read(pos).exceptionally(ex->Optional.empty())));
                    if(++cx>lastX) {cx=firstX;cz++;}
                } else break;
                if(System.nanoTime()>=until) break;
            }
            // Only the private floor arrays and copied zones are used off the server thread.
            if(cz>lastZ && reads.isEmpty()) result=CompletableFuture.supplyAsync(this::image,Util.backgroundExecutor());
            return null;
        }

        void sample(ChunkPos pos,BlockGetter blocks) {
            int left=area.left(),top=area.top(),n=area.size();
            int endX=Math.min(left+n,pos.getMaxBlockX()+1),endZ=Math.min(top+n,pos.getMaxBlockZ()+1);
            for(int z=Math.max(top,pos.getMinBlockZ());z<endZ;z++)
                for(int x=Math.max(left,pos.getMinBlockX());x<endX;x++)
                    floor.sample(blocks,cursor,x,z,(z-top)*n+x-left,area.base());
        }

        CompoundTag header() {
            var data=new CompoundTag();
            data.putString("msg","mapRadar");
            data.putInt("slot",target.slot);
            data.putInt("radar",target.key);
            return data;
        }
        CompoundTag image() {
            var data=header();
            floor.rebuild(map,area,null);
            byte[] shades=new byte[floor.paths.length];
            boolean visible=false;
            for(int i=0;i<shades.length;i++) {
                shades[i]=floor.shade(i);
                visible|=shades[i]!=0;
            }
            if(!visible) return data;
            data.putInt("size",area.size());
            data.putByteArray("floor",shades);
            for(String key:List.of("t","ct","a","b")) {
                int[] q=map.getIntArray(key);
                if(q.length!=6) continue;
                data.putIntArray(key,new int[]{q[0]-area.left(),q[1]-area.left(),0,0,
                        q[4]-area.top(),q[5]-area.top()});
            }
            return data;
        }
    }
}
