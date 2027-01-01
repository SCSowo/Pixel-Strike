package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import io.github.scsowo.pixelstrike.demo.SpawnPoints.Spawn;

/** Room-local walkable samples. No need to enumerate every block in a 512 by 512 map. */
final class FfaSpawns {
    private final int[] bounds;
    private final List<Vec3> points=new ArrayList<>();
    private final ServerLevel level;
    private final int low,high;

    FfaSpawns(ServerLevel level,CompoundTag map,CompoundTag recorded) {
        this.level=level;
        bounds=map.getIntArray("bounds");
        // A flat two-corner selection records feet, not the top of the world.
        int margin=bounds[2]==bounds[3]?4:0;
        low=(int)Math.max(level.getMinBuildHeight()+1L,Math.min(level.getMaxBuildHeight(),(long)bounds[2]-margin));
        high=(int)Math.min(level.getMaxBuildHeight()-2L,Math.max(level.getMinBuildHeight(),(long)bounds[3]+margin));
        for(String side:List.of("t","ct")) for(Spawn saved:SpawnPoints.list(recorded,side))
            if(saved.finite() && clear(saved.pos())) points.add(saved.pos());
        sample();
    }

    private void sample() {
        int width=bounds[1]-bounds[0]+1,depth=bounds[5]-bounds[4]+1;
        int nx=Math.min(width,20),nz=Math.min(depth,20);
        // One random column per cell covers both narrow corridors and large open maps.
        for(int i=0;i<nx;i++) for(int j=0;j<nz;j++) {
            int x=bounds[0]+level.random.nextInt(i*width/nx,(i+1)*width/nx);
            int z=bounds[4]+level.random.nextInt(j*depth/nz,(j+1)*depth/nz);
            Vec3 point=column(x,z,bounds[2]);
            if(point!=null) points.add(point);
        }
    }
    private Vec3 column(int x,int z,int base) {
        if(x<bounds[0] || x>bounds[1] || z<bounds[4] || z>bounds[5] || low>high) return null;
        int start=Math.max(low,Math.min(high,base));
        var p=new BlockPos.MutableBlockPos();
        for(int offset=0;start+offset<=high || start-offset>=low;offset++) {
            for(int sign=1;sign>=-1;sign-=2) {
                int y=start+sign*offset;
                if(y<low || y>high || offset==0 && sign<0) continue;
                p.set(x,y-1,z);
                var floor=level.getBlockState(p);
                if(floor.isAir()) continue;
                var shape=floor.getCollisionShape(level,p);
                if(shape.isEmpty()) continue;
                var pos=new Vec3(x+.5,y-1+shape.max(Direction.Axis.Y),z+.5);
                if(clear(pos)) return pos;
            }
        }
        return null;
    }

    private boolean hazard(BlockPos pos) {
        var block=level.getBlockState(pos);
        return !block.getFluidState().isEmpty() || block.is(BlockTags.FIRE) || block.is(Blocks.MAGMA_BLOCK)
                || block.is(Blocks.CAMPFIRE) || block.is(Blocks.SOUL_CAMPFIRE) || block.is(Blocks.CACTUS)
                || block.is(Blocks.POWDER_SNOW) || block.is(Blocks.WITHER_ROSE) || block.is(Blocks.SWEET_BERRY_BUSH);
    }
    private boolean walkable(Vec3 pos) {
        var feet=BlockPos.containing(pos);
        return Arena.inside(bounds,feet,true) && SpawnPoints.safe(level,pos)
                && !hazard(feet.below()) && !hazard(feet) && !hazard(feet.above())
                && !hazard(BlockPos.containing(pos.add(0,1.79,0)));
    }
    private boolean clear(Vec3 pos) {
        if(!walkable(pos)) return false;
        // Reject sealed shafts and tops of isolated pillars.
        for(var direction:Direction.Plane.HORIZONTAL) {
            var adjacent=pos.relative(direction,1);
            if(walkable(adjacent)
                    || walkable(adjacent.add(0,-1,0)) && level.noCollision(SpawnPoints.body(adjacent))
                    || walkable(adjacent.add(0,1,0)) && level.noCollision(SpawnPoints.body(pos.add(0,1,0)))) return true;
        }
        return false;
    }
    private static double nearest(Vec3 pos,Collection<Vec3> others) {
        double d=Double.POSITIVE_INFINITY;
        for(var p:others) d=Math.min(d,pos.distanceToSqr(p));
        return Math.sqrt(d);
    }
    static double score(double distance,int visible) {
        if(!Double.isFinite(distance)) return 0;
        if(distance<2.5) return Double.NEGATIVE_INFINITY;
        // Prefer a short walk to a fight. A small map can relax distance before cover.
        return -Math.abs(distance-16)-Math.max(0,9-distance)*6-Math.max(0,distance-26)*2-visible*12;
    }
    private Spawn facing(Vec3 pos) {
        double dx=.5*(bounds[0]+bounds[1]+1)-pos.x,dz=.5*(bounds[4]+bounds[5]+1)-pos.z;
        return new Spawn(pos,(float)Math.toDegrees(Math.atan2(-dx,dz)),0);
    }
    boolean opening(Set<UUID> roster,Map<UUID,Spawn> spawns) {
        // The first random spot can divide a compact room into unusable halves.
        for(int i=0;i<6;i++) {
            if(place(roster,spawns)) return true;
        }
        return false;
    }
    private boolean place(Set<UUID> roster,Map<UUID,Spawn> spawns) {
        var used=new ArrayList<Vec3>();
        for(UUID id:roster) {
            Vec3 best=null;
            double top=Double.NEGATIVE_INFINITY;
            for(var point:points) {
                double d=nearest(point,used);
                double value=score(d,0)+level.random.nextDouble()*3;
                if(value>top) {top=value;best=point;}
            }
            if(best==null) {spawns.clear();return false;}
            used.add(best);
            spawns.put(id,facing(best));
        }
        return true;
    }
    Spawn respawn(List<LivingEntity> enemies) {
        var others=enemies.stream().map(LivingEntity::position).toList();
        var candidates=new ArrayList<>(points);
        // Include fresh nearby columns on large or changed maps, even between grid samples.
        if(!others.isEmpty()) for(int i=0;i<24;i++) {
            Vec3 origin=others.get(level.random.nextInt(others.size()));
            double angle=level.random.nextDouble()*2*Math.PI,d=10+level.random.nextDouble()*12;
            Vec3 pos=column((int)Math.floor(origin.x+Math.cos(angle)*d),
                    (int)Math.floor(origin.z+Math.sin(angle)*d),(int)Math.floor(origin.y));
            if(pos!=null) candidates.add(pos);
        }
        record Choice(Vec3 point,double distance,double score) {}
        var ranked=new ArrayList<Choice>();
        for(var point:candidates) {
            double distance=nearest(point,others);
            double estimate=score(distance,0);
            if(Double.isFinite(estimate)) ranked.add(new Choice(point,distance,estimate+level.random.nextDouble()*4));
        }
        // Reserve close quarters for cramped maps where every better option is blocked.
        ranked.sort(Comparator.comparing((Choice c)->c.distance<8)
                .thenComparing(Comparator.comparingDouble(Choice::score).reversed()));
        Spawn best=null;
        double top=Double.NEGATIVE_INFINITY;
        int tested=0;
        for(var choice:ranked) {
            if(best!=null && choice.distance<8 && nearest(best.pos(),others)>=8) break;
            if(choice.score()<=top || tested>=32) break;
            var point=choice.point();
            if(!clear(point)) continue;
            tested++;
            double value=choice.score();
            for(var enemy:enemies) {
                if(enemy.distanceToSqr(point)>40*40) continue;
                if(level.clip(new ClipContext(enemy.getEyePosition(),point.add(0,1.5,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,enemy)).getType()==HitResult.Type.MISS)
                    value-=12;
                if(value<=top) break;
            }
            if(value>top) {top=value;best=facing(point);}
        }
        return best;
    }
}
