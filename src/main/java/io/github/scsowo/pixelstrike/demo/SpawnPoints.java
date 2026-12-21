package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Per-map, per-side starting positions. The editable list never enters radar packets. */
public final class SpawnPoints {
    public static final String KEY="spawnPoints";
    public static final int LIMIT=16;
    private static final List<String> SIDES=List.of("t","ct");

    public record Spawn(Vec3 pos,float yaw,float pitch) {
        private CompoundTag save() {
            var n=new CompoundTag();
            n.putDouble("x",pos.x);
            n.putDouble("y",pos.y);
            n.putDouble("z",pos.z);
            n.putFloat("yaw",yaw);
            n.putFloat("pitch",pitch);
            return n;
        }
        private static Spawn read(CompoundTag n) {
            return new Spawn(new Vec3(n.getDouble("x"),n.getDouble("y"),n.getDouble("z")),
                    n.getFloat("yaw"),n.getFloat("pitch"));
        }
        boolean finite() {
            return Double.isFinite(pos.x) && Double.isFinite(pos.y) && Double.isFinite(pos.z)
                    && Float.isFinite(yaw) && Float.isFinite(pitch) && Math.abs(pitch)<=90;
        }
    }

    public static List<Spawn> list(CompoundTag data,String side) {
        var tags=data.getList(side,Tag.TAG_COMPOUND);
        var points=new ArrayList<Spawn>();
        for(int i=0;i<Math.min(tags.size(),LIMIT);i++) points.add(Spawn.read(tags.getCompound(i)));
        return points;
    }

    // The revision covers both sides. A delayed click must never edit a shifted row.
    public static String selection(CompoundTag data,String side,int index) {
        return side+":"+index+":"+data.getInt("revision");
    }

    static AABB body(Vec3 feet) {
        return new AABB(feet.x-.3,feet.y,feet.z-.3,feet.x+.3,feet.y+1.8,feet.z+.3);
    }

    static boolean safe(ServerLevel world,Vec3 feet) {
        var box=body(feet).deflate(1e-6);
        if(box.minY<world.getMinBuildHeight() || box.maxY>world.getMaxBuildHeight()
                || !world.getWorldBorder().isWithinBounds(BlockPos.containing(box.minX,box.minY,box.minZ))
                || !world.getWorldBorder().isWithinBounds(BlockPos.containing(box.maxX,box.maxY,box.maxZ))) return false;
        // Read the block states before collision queries, which may skip unloaded chunks.
        // Ignore the recording OP and players still standing at last round's positions.
        return !world.containsAnyLiquid(box) && !world.getBlockCollisions(null,box).iterator().hasNext()
                && world.getBlockCollisions(null,box.move(0,-.001,0)).iterator().hasNext();
    }

    static boolean inZone(CompoundTag map,String side,Spawn point) {
        if(!point.finite()) return false;
        var feet=BlockPos.containing(point.pos);
        return map.contains("bounds") ? Arena.inside(map.getIntArray("bounds"),feet,true)
                : Arena.inside(map.getIntArray(side),feet,false);
    }

    public static String edit(ServerLevel world,CompoundTag map,String action,String value,Spawn here) {
        var data=map.getCompound(KEY);
        String[] fields=value.split(":",-1);
        if(fields.length!=3 || !SIDES.contains(fields[0])) return "refresh";
        String side=fields[0];
        int index;
        try { index=Integer.parseInt(fields[1]); }
        catch(NumberFormatException e) { return "refresh"; }
        var tags=data.getList(side,Tag.TAG_COMPOUND);
        boolean add=action.equals("spawnAdd");
        if(!value.equals(selection(data,side,index)) || index<0 || index>=LIMIT
                || (add ? index!=tags.size() : index>=tags.size())) return "refresh";
        if(action.equals("spawnRemove")) tags.remove(index);
        else {
            if(!add && !action.equals("spawnUpdate")) return "refresh";
            if(!inZone(map,side,here)) return map.contains("bounds") ? "spawn_invalid" : "spawn_zone";
            if(!safe(world,here.pos)) return "spawn_invalid";
            for(String key:SIDES) {
                var points=list(data,key);
                for(int i=0;i<points.size();i++) {
                    if(key.equals(side) && index==i) continue;
                    if(body(points.get(i).pos).intersects(body(here.pos))) return "spawn_overlap";
                }
            }
            if(add) tags.add(here.save());
            else tags.set(index,here.save());
        }
        data.put(side,tags);
        data.putInt("revision",data.getInt("revision")+1);
        map.put(KEY,data);
        return "saved";
    }

    static boolean configured(CompoundTag data) {
        return !data.getList("t",Tag.TAG_COMPOUND).isEmpty() || !data.getList("ct",Tag.TAG_COMPOUND).isEmpty();
    }

    /** Snapshot valid spots once per round, including unused spots in the team's buy area. */
    static SpawnPoints available(ServerLevel world,CompoundTag map,CompoundTag data) {
        var spots=new HashMap<String,List<Spawn>>();
        for(String side:SIDES) {
            spots.put(side,list(data,side).stream().filter(point->inZone(map,side,point)
                    && safe(world,point.pos)).toList());
        }
        return new SpawnPoints(spots);
    }

    static final SpawnPoints EMPTY=new SpawnPoints(Map.of());
    private final Map<String,List<Spawn>> spots;

    private SpawnPoints(Map<String,List<Spawn>> spots) { this.spots=spots; }

    boolean canBuy(CompoundTag map,String side,Vec3 pos) {
        var feet=BlockPos.containing(pos);
        if(Arena.inside(map.getIntArray(side),feet,false)) return true;
        if(map.contains("bounds") && !Arena.inside(map.getIntArray("bounds"),feet,true)) return false;
        for(var point:spots.getOrDefault(side,List.of()))
            if(point.pos.distanceToSqr(pos)<=25) return true;
        return false;
    }

    /** Draw both sides before filling gaps, so an automatic spot cannot steal a fixed one. */
    Map<UUID,Spawn> draw(ServerLevel world,CompoundTag map,Map<UUID,Boolean> roster,boolean swap) {
        int attackers=Collections.frequency(roster.values(),!swap);
        var counts=Map.of("t",attackers,"ct",roster.size()-attackers);
        var occupied=new ArrayList<AABB>();
        var homes=new HashMap<String,List<Spawn>>();
        for(String side:SIDES) {
            var points=new ArrayList<>(spots.getOrDefault(side,List.of()));
            Collections.shuffle(points);
            var selected=new ArrayList<Spawn>();
            for(var candidate:points) {
                if(selected.size()>=counts.get(side)) break;
                var box=body(candidate.pos);
                if(occupied.stream().anyMatch(box::intersects)) continue;
                occupied.add(box);
                selected.add(candidate);
            }
            homes.put(side,selected);
        }
        var taken=new HashSet<BlockPos>();
        for(String side:SIDES) {
            var selected=homes.get(side);
            int[] zone=map.getIntArray(side);
            float yaw=map.contains(side+"Yaw") ? map.getFloat(side+"Yaw") : side.equals("t") ? 180 : 0;
            while(selected.size()<counts.get(side)) {
                var pos=Arena.spawn(world,zone,taken,v->Arena.inside(zone,BlockPos.containing(v),false)
                        && occupied.stream().noneMatch(body(v)::intersects) && safe(world,v));
                if(pos==null) return Map.of();
                occupied.add(body(pos));
                selected.add(new Spawn(pos,yaw,0));
            }
            // With fewer fixed spots than players, rotate who gets an automatic spot too.
            Collections.shuffle(selected);
        }
        var result=new LinkedHashMap<UUID,Spawn>();
        roster.forEach((id,t)->{
            var points=homes.get((t^swap)?"t":"ct");
            result.put(id,points.remove(points.size()-1));
        });
        return result;
    }
}
