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
    private static final double MIN_DISTANCE=2.5, ANCHOR_DISTANCE=MIN_DISTANCE*2;
    private static final int MAX_FLOORS=3, HISTORY_TICKS=100;
    private final int[] bounds;
    private final List<Vec3> points=new ArrayList<>();
    private final List<Vec3> anchors=new ArrayList<>(), refreshed=new ArrayList<>();
    private final ServerLevel level;
    private final int low,high;
    private int nextCell;
    private long refreshAfter;
    private record Hotspot(Vec3 pos,long time,double weight) {}
    private final Deque<Hotspot> recent=new ArrayDeque<>();

    FfaSpawns(ServerLevel level,CompoundTag map,CompoundTag recorded) {
        this.level=level;
        bounds=map.getIntArray("bounds");
        // A flat two-corner selection records feet, not the top of the world.
        int margin=bounds[2]==bounds[3]?4:0;
        low=(int)Math.max(level.getMinBuildHeight()+1L,Math.min(level.getMaxBuildHeight(),(long)bounds[2]-margin));
        high=(int)Math.min(level.getMaxBuildHeight()-2L,Math.max(level.getMinBuildHeight(),(long)bounds[3]+margin));
        sample(points,400);
        for(String side:List.of("t","ct")) for(Spawn saved:SpawnPoints.list(recorded,side))
            if(saved.finite() && clear(saved.pos())) points.add(saved.pos());
        findAnchors();
    }

    private void sample(List<Vec3> out,int budget) {
        if(low>high) return;
        int width=bounds[1]-bounds[0]+1,depth=bounds[5]-bounds[4]+1;
        int nx=Math.min(width,20),nz=Math.min(depth,20);
        boolean flat=bounds[2]==bounds[3];
        for(int n=0;n<Math.min(nx*nz,budget);n++) {
            int i=nextCell/nz,j=nextCell%nz;
            nextCell=(nextCell+1)%(nx*nz);
            int x=bounds[0]+level.random.nextInt(i*width/nx,(i+1)*width/nx);
            int z=bounds[4]+level.random.nextInt(j*depth/nz,(j+1)*depth/nz);
            // Flat selections want the nearest floor, not a roof. With an explicit
            // height range keep several floors and vary the starting height per cell.
            int base=flat?bounds[2]:level.random.nextInt(low,high+1);
            column(out,x,z,base,flat?1:MAX_FLOORS);
        }
    }
    private void column(List<Vec3> out,int x,int z,int base,int limit) {
        if(x<bounds[0] || x>bounds[1] || z<bounds[4] || z>bounds[5] || low>high) return;
        int start=Math.max(low,Math.min(high,base));
        var p=new BlockPos.MutableBlockPos();
        for(int offset=0;start+offset<=high || start-offset>=low;offset++) {
            for(int sign=1;sign>=-1;sign-=2) {
                int y=start+sign*offset;
                if(y<low || y>high || offset==0 && sign<0) continue;
                p.set(x,y-1,z);
                var floor=level.getBlockState(p);
                if(floor.isAir()) continue;
                // Avoid a full player collision query inside every solid layer.
                p.set(x,y,z);
                if(level.getBlockState(p).isCollisionShapeFullBlock(level,p)) continue;
                p.set(x,y-1,z);
                var shape=floor.getCollisionShape(level,p);
                if(shape.isEmpty()) continue;
                var pos=new Vec3(x+.5,y-1+shape.max(Direction.Axis.Y),z+.5);
                if(clear(pos)) {
                    out.add(pos);
                    if(--limit==0) return;
                }
            }
        }
    }

    private boolean hazard(BlockPos pos) {
        var block=level.getBlockState(pos);
        return !block.getFluidState().isEmpty() || block.is(BlockTags.FIRE) || block.is(Blocks.MAGMA_BLOCK)
                || block.is(Blocks.CAMPFIRE) || block.is(Blocks.SOUL_CAMPFIRE) || block.is(Blocks.CACTUS)
                || block.is(Blocks.POWDER_SNOW) || block.is(Blocks.WITHER_ROSE) || block.is(Blocks.SWEET_BERRY_BUSH);
    }
    // Recorded points can have fractional coordinates or predate a boundary edit.
    boolean insideSpawn(Vec3 pos) {
        var box=SpawnPoints.body(pos);
        return box.minX>=bounds[0] && box.maxX<=bounds[1]+1.0
                && box.minZ>=bounds[4] && box.maxZ<=bounds[5]+1.0
                && pos.y>=low && pos.y<high+1.0;
    }
    private boolean walkable(Vec3 pos) {
        var feet=BlockPos.containing(pos);
        return insideSpawn(pos) && SpawnPoints.safe(level,pos)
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
        if(distance<MIN_DISTANCE) return Double.NEGATIVE_INFINITY;
        // Prefer a short walk to a fight. A small map can relax distance before cover.
        return -Math.abs(distance-16)-Math.max(0,9-distance)*6-Math.max(0,distance-26)*2-visible*12;
    }
    private Spawn facing(Vec3 pos) {
        double dx=.5*(bounds[0]+bounds[1]+1)-pos.x,dz=.5*(bounds[4]+bounds[5]+1)-pos.z;
        return new Spawn(pos,(float)Math.toDegrees(Math.atan2(-dx,dz)),0);
    }
    // With N such points, N-1 opponents can never block every point on unchanged
    // terrain. Try the grid order first so tight maps don't depend on a lucky draw.
    private void findAnchors() {
        var ordered=new ArrayList<>(points);
        for(int pass=0;pass<6;pass++) {
            if(pass>0) Collections.shuffle(ordered);
            var chosen=new ArrayList<Vec3>();
            for(var point:ordered) {
                if(nearest(point,chosen)>=ANCHOR_DISTANCE) chosen.add(point);
                if(chosen.size()==2*MatchSeats.CASUAL) break;
            }
            if(chosen.size()>anchors.size()) {
                anchors.clear();
                anchors.addAll(chosen);
            }
            if(anchors.size()==2*MatchSeats.CASUAL) break;
        }
    }
    int capacity() {return anchors.size();}
    boolean opening(Set<UUID> roster,Map<UUID,Spawn> spawns) {
        spawns.clear();
        if(roster.size()>capacity()) return false;
        var used=new ArrayList<Vec3>();
        while(used.size()<roster.size()) {
            Vec3 best=null;
            double top=Double.NEGATIVE_INFINITY;
            for(var point:points) {
                double d=nearest(point,used);
                if(d<ANCHOR_DISTANCE) continue;
                double value=score(d,0)+level.random.nextDouble()*3;
                if(value>top) {top=value;best=point;}
            }
            if(best==null) {
                // The first roll can split a small arena into unusable halves.
                used=new ArrayList<>(anchors);
                Collections.shuffle(used);
                break;
            }
            used.add(best);
        }
        int i=0;
        for(UUID id:roster) {
            Vec3 point=used.get(i++);
            spawns.put(id,facing(point));
            remember(point,8);
        }
        return true;
    }

    void death(Vec3 pos) {remember(pos,16);}
    private void remember(Vec3 pos,double weight) {
        if(recent.size()>=24) recent.removeFirst();
        recent.addLast(new Hotspot(pos,level.getGameTime(),weight));
    }
    private double penalty(Vec3 point,long now) {
        double cost=0;
        for(var spot:recent) {
            if(Math.abs(spot.pos.y-point.y)>=3) continue;
            double fade=1-(now-spot.time)/(double)HISTORY_TICKS;
            cost=Math.max(cost,spot.weight*fade*(1-spot.pos.distanceToSqr(point)/36));
        }
        return cost;
    }
    Spawn respawn(List<LivingEntity> enemies) {
        long now=level.getGameTime();
        while(!recent.isEmpty() && now-recent.getFirst().time>=HISTORY_TICKS) recent.removeFirst();
        var others=enemies.stream().map(LivingEntity::position).toList();
        var candidates=new ArrayList<>(points);
        candidates.addAll(refreshed);
        // Include fresh nearby columns on large or changed maps, even between grid samples.
        if(!others.isEmpty()) for(int i=0;i<24;i++) {
            Vec3 origin=others.get(level.random.nextInt(others.size()));
            double angle=level.random.nextDouble()*2*Math.PI,d=10+level.random.nextDouble()*12;
            column(candidates,(int)Math.floor(origin.x+Math.cos(angle)*d),
                    (int)Math.floor(origin.z+Math.sin(angle)*d),(int)Math.floor(origin.y),1);
        }
        var best=choose(candidates,enemies,others,now);
        if(best==null && now>=refreshAfter) {
            // A door or passage may have opened since the initial sample. Share
            // this sweep across all waiting players and advance through the grid.
            refreshAfter=now+10;
            refreshed.clear();
            sample(refreshed,32);
            best=choose(refreshed,enemies,others,now);
        }
        if(best!=null) remember(best.pos(),8);
        return best;
    }
    private Spawn choose(List<Vec3> candidates,List<LivingEntity> enemies,List<Vec3> others,long now) {
        record Choice(Vec3 point,double distance,double score) {}
        var ranked=new ArrayList<Choice>();
        for(var point:candidates) {
            double distance=nearest(point,others);
            double estimate=score(distance,0)-penalty(point,now);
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
