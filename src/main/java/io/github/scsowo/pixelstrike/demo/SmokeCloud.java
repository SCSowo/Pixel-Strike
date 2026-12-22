package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.*;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.Predicate;

/** One connected volume. The server supplies the reachable cells and transient
 * openings. Both visibility sampling and the client use this density function. */
public final class SmokeCloud {
    public static final int R=6, SIZE=2*R+1, LIFE=360;
    private static final double RADIUS=5.55;
    private static final int CELLS=SIZE*SIZE*SIZE;
    private final BlockPos origin;
    public final Vec3 center;
    private final BitSet filled;
    private final List<Cut> cuts=new ArrayList<>();
    private int age;

    private SmokeCloud(BlockPos origin,BitSet filled) {
        this.origin=origin;
        this.center=Vec3.atCenterOf(origin);
        this.filled=filled;
    }

    private static int index(int x,int y,int z) {
        return ((y+R)*SIZE+z+R)*SIZE+x+R;
    }

    // A grenade can rest inside the unoccupied part of a pane, stair or slab.
    // Move only into adjacent air with an unobstructed path from the actual impact.
    static SmokeCloud spreadFrom(Vec3 at,Predicate<BlockPos> open,Predicate<Vec3> visible) {
        var cell=BlockPos.containing(at);
        if(open.test(cell)) return spread(cell,open);
        BlockPos nearest=null;
        double best=Double.POSITIVE_INFINITY;
        for(var side:Direction.values()) {
            var p=cell.relative(side);
            var center=Vec3.atCenterOf(p);
            double distance=at.distanceToSqr(center);
            if(distance<best && open.test(p) && visible.test(center)) {
                best=distance;
                nearest=p;
            }
        }
        return nearest==null?null:spread(nearest,open);
    }

    static SmokeCloud spread(BlockPos start,Predicate<BlockPos> open) {
        if(!open.test(start)) return null;
        var seen=new BitSet(CELLS);
        var filled=new BitSet(CELLS);
        var queue=new ArrayDeque<BlockPos>();
        queue.add(start);
        seen.set(index(0,0,0));
        for(int depth=0;depth<=10 && !queue.isEmpty();depth++) {
            for(int n=queue.size();n>0;n--) {
                var p=queue.remove();
                filled.set(index(p.getX()-start.getX(),p.getY()-start.getY(),p.getZ()-start.getZ()));
                for(var dir:Direction.values()) {
                    var q=p.relative(dir);
                    int x=q.getX()-start.getX(),y=q.getY()-start.getY(),z=q.getZ()-start.getZ();
                    if(Math.abs(y)>R || x*x+z*z+1.65*(y-1)*(y-1)>42) continue;
                    int cell=index(x,y,z);
                    if(seen.get(cell)) continue;
                    seen.set(cell);
                    if(open.test(q)) queue.add(q);
                }
            }
        }
        return new SmokeCloud(start,filled);
    }

    public boolean tick() {
        age++;
        cuts.removeIf(c->age>=c.end);
        return age>=LIFE;
    }

    private boolean contains(double x,double y,double z) {
        int i=(int)Math.floor(x)-origin.getX(),j=(int)Math.floor(y)-origin.getY(),k=(int)Math.floor(z)-origin.getZ();
        return Math.abs(i)<=R && Math.abs(j)<=R && Math.abs(k)<=R && filled.get(index(i,j,k));
    }

    boolean extinguishes(Vec3 point) {
        return contains(point.x,point.y,point.z) && center.distanceToSqr(point)<31;
    }

    private record Cut(Vec3 a,Vec3 delta,double lengthSqr,int end,boolean blast) {
        double distanceSqr(double x,double y,double z) {
            x-=a.x; y-=a.y; z-=a.z;
            double t=lengthSqr==0?0:clamp((x*delta.x+y*delta.y+z*delta.z)/lengthSqr);
            x-=delta.x*t; y-=delta.y*t; z-=delta.z*t;
            return x*x+y*y+z*z;
        }
    }
    private static double clamp(double v) {return Math.max(0,Math.min(1,v));}

    // Clip the segment to the cloud before syncing. Never send the shooter's location.
    boolean pierce(Vec3 from,Vec3 to) {
        var delta=to.subtract(from);
        double length=delta.length();
        if(length<.001) return false;
        var unit=delta.scale(1/length);
        var offset=center.subtract(from);
        double along=offset.dot(unit);
        double reach=43-(offset.lengthSqr()-along*along);
        if(reach<=0) return false;
        double half=Math.sqrt(reach),a=Math.max(0,along-half),b=Math.min(length,along+half);
        if(b<=a) return false;
        add(from.add(unit.scale(a)),from.add(unit.scale(b)),age+11,false);
        return true;
    }

    boolean blast(Vec3 at) {
        if(at.distanceToSqr(center)>100) return false;
        add(at,at,age+42,true);
        return true;
    }

    private void add(Vec3 a,Vec3 b,int end,boolean blast) {
        if(cuts.size()>=20) {
            int i=0;
            while(i<cuts.size() && cuts.get(i).blast) i++;
            cuts.remove(i==cuts.size()?0:i);
        }
        var delta=b.subtract(a);
        cuts.add(new Cut(a,delta,delta.lengthSqr(),end,blast));
    }

    public double density(double x,double y,double z) {
        if(!contains(x,y,z)) return 0;
        double dx=x-center.x,dy=y-center.y-.7,dz=z-center.z;
        double d=dx*dx+dz*dz+1.65*dy*dy;
        double growth=clamp(age/24.0),radius=1+(RADIUS-1)*growth;
        // Distort the outer shell only. Keep the core opaque and let the same
        // moving boundary govern radar, guard vision and the rendered slices.
        if(d>(radius-1.6)*(radius-1.6)) {
            double t=age*.032;
            double billow=Math.sin(1.6*dx+1.3*dy+t)*Math.cos(1.2*dz-1.5*dy-t)
                    +.65*Math.cos(2.3*dz+1.1*dx+t)*Math.sin(2.5*dy-1.2*dx-t)
                    +.28*Math.sin(dx*4.5+dy*4+dz*3+t);
            radius+=.4*growth*billow;
        }
        double value=clamp((radius*radius-d)/(radius*1.65))*clamp((LIFE-age)/48.0);
        if(value<=0) return 0;
        for(var c:cuts) {
            double r=c.blast?RADIUS*clamp((c.end-age)/28.0):.55*clamp((c.end-age)/8.0);
            value*=clamp((c.distanceSqr(x,y,z)-r*r)/(.1+.32*r));
            if(value==0) break;
        }
        return value;
    }

    double opticalDepth(Vec3 from,Vec3 to) {
        var delta=to.subtract(from);
        double length=delta.length();
        if(length<.001) return 0;
        var dir=delta.scale(1/length);
        var offset=center.subtract(from);
        double along=offset.dot(dir);
        if(offset.lengthSqr()-along*along>49) return 0;
        double sum=0;
        for(double t=Math.max(0,along-7)+.125;t<Math.min(length,along+7);t+=.25) {
            sum+=.25*density(from.x+dir.x*t,from.y+dir.y*t,from.z+dir.z*t);
            if(sum>=1.3) break;
        }
        return sum;
    }

    public int age() {return age;}

    CompoundTag save() {
        var tag=new CompoundTag();
        tag.putLong("origin",origin.asLong());
        tag.putInt("age",age);
        tag.putLongArray("cells",filled.toLongArray());
        var list=new ListTag();
        for(var c:cuts) {
            var a=c.a.subtract(center).scale(64);
            var b=c.delta.scale(64);
            list.add(new IntArrayTag(new int[]{(int)Math.round(a.x),(int)Math.round(a.y),(int)Math.round(a.z),
                    (int)Math.round(b.x),(int)Math.round(b.y),(int)Math.round(b.z),c.end,c.blast?1:0}));
        }
        tag.put("cuts",list);
        return tag;
    }

    public static SmokeCloud load(CompoundTag tag) {
        var cloud=new SmokeCloud(BlockPos.of(tag.getLong("origin")),BitSet.valueOf(tag.getLongArray("cells")));
        cloud.age=tag.getInt("age");
        var list=tag.getList("cuts",Tag.TAG_INT_ARRAY);
        for(int i=0;i<Math.min(20,list.size());i++) {
            var v=list.getIntArray(i);
            if(v.length!=8) continue;
            var a=cloud.center.add(v[0]/64.0,v[1]/64.0,v[2]/64.0);
            cloud.add(a,a.add(v[3]/64.0,v[4]/64.0,v[5]/64.0),v[6],v[7]!=0);
        }
        return cloud;
    }
}
