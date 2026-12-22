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
    // Enclose the lower skirt as well as the original upper dome.
    private static final double REACH=8;
    private static final int CELLS=SIZE*SIZE*SIZE;
    private final BlockPos origin;
    public final Vec3 center;
    private final Vec3 traceCenter;
    private final BitSet filled;
    private final byte[] detour;
    private final List<Cut> cuts=new ArrayList<>();
    private int age;

    private SmokeCloud(BlockPos origin,BitSet filled,byte[] detour) {
        this.origin=origin;
        this.center=Vec3.atCenterOf(origin);
        this.traceCenter=center.add(0,-1,0);
        this.filled=filled;
        this.detour=detour;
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
        return flood(start,open);
    }

    // The same breadth-first walk runs on the server's collision mask and on a
    // fresh client snapshot. Only the extra steps around a ledge delay the fall.
    private static SmokeCloud flood(BlockPos start,Predicate<BlockPos> open) {
        var seen=new BitSet(CELLS);
        var filled=new BitSet(CELLS);
        var detour=new byte[index(-R,0,-R)];
        var queue=new ArrayDeque<BlockPos>();
        queue.add(start);
        seen.set(index(0,0,0));
        var directions=Direction.values();
        for(int depth=0;depth<=14 && !queue.isEmpty();depth++) {
            for(int n=queue.size();n>0;n--) {
                var p=queue.remove();
                filled.set(index(p.getX()-start.getX(),p.getY()-start.getY(),p.getZ()-start.getZ()));
                if(depth==14) continue;
                for(var dir:directions) {
                    var q=p.relative(dir);
                    int x=q.getX()-start.getX(),y=q.getY()-start.getY(),z=q.getZ()-start.getZ();
                    if(Math.abs(y)>R || Math.abs(x)>R || Math.abs(z)>R) continue;
                    // Flow down and along steps, never back up through the underside of a floor.
                    if(y<=0 && dir==Direction.UP) continue;
                    if(y<0) {
                        if(x*x+z*z>34) continue;
                    } else if(depth>=10 || x*x+z*z+1.65*(y-1)*(y-1)>42) continue;
                    int cell=index(x,y,z);
                    if(seen.get(cell)) continue;
                    seen.set(cell);
                    if(!open.test(q)) continue;
                    if(y<0) detour[cell]=(byte)(depth+1+y-Math.abs(x)-Math.abs(z));
                    queue.add(q);
                }
            }
        }
        return new SmokeCloud(start,filled,detour);
    }

    public boolean tick() {
        age++;
        cuts.removeIf(c->age>=c.end);
        return age>=LIFE;
    }

    private int cellAt(double x,double y,double z) {
        int i=(int)Math.floor(x)-origin.getX(),j=(int)Math.floor(y)-origin.getY(),k=(int)Math.floor(z)-origin.getZ();
        if(Math.abs(i)>R || Math.abs(j)>R || Math.abs(k)>R) return -1;
        int cell=index(i,j,k);
        return filled.get(cell)?cell:-1;
    }

    boolean extinguishes(Vec3 point) {
        if(point.y<origin.getY()) return density(point.x,point.y,point.z)>=.15;
        return center.distanceToSqr(point)<31 && cellAt(point.x,point.y,point.z)>=0;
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
        var offset=traceCenter.subtract(from);
        double along=offset.dot(unit);
        double reach=REACH*REACH-(offset.lengthSqr()-along*along);
        if(reach<=0) return false;
        double half=Math.sqrt(reach),a=Math.max(0,along-half),b=Math.min(length,along+half);
        if(b<=a) return false;
        add(from.add(unit.scale(a)),from.add(unit.scale(b)),age+11,false);
        return true;
    }

    boolean blast(Vec3 at) {
        if(at.distanceToSqr(traceCenter)>(REACH+RADIUS)*(REACH+RADIUS)) return false;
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
        int cell=cellAt(x,y,z);
        if(cell<0) return 0;
        double dx=x-center.x,dy=y-center.y-.7,dz=z-center.z;
        double horizontal=dx*dx+dz*dz;
        double drop=origin.getY()-y;
        double skirt=1;
        if(drop>0) {
            // Trail the initial bloom. The leading edge reaches an exposed lip first,
            // then curls downwards. Keep the seam at the grenade's floor continuous.
            double travel=age-3*detour[cell];
            if(travel<=0) return 0;
            double wave=Math.sin(dx*1.45+dz*.8+age*.055)*Math.cos(dz*1.7-dx*.6-age*.04);
            double fall=Math.max(0,travel-7-2*Math.sqrt(horizontal))*.105;
            dy+=Math.min(drop*(.68+.06*wave),fall);
            skirt=clamp((R-drop)*(1.15+.45*wave))*clamp(travel/6);
        }
        double d=horizontal+1.65*dy*dy;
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
        double value=clamp((radius*radius-d)/(radius*1.65))*clamp((LIFE-age)/48.0)*skirt;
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
        var offset=traceCenter.subtract(from);
        double along=offset.dot(dir);
        if(offset.lengthSqr()-along*along>REACH*REACH) return 0;
        double sum=0;
        for(double t=Math.max(0,along-REACH)+.125;t<Math.min(length,along+REACH);t+=.25) {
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
        return load(tag,null);
    }

    public static SmokeCloud load(CompoundTag tag,SmokeCloud previous) {
        var origin=BlockPos.of(tag.getLong("origin"));
        var cells=BitSet.valueOf(tag.getLongArray("cells"));
        // Snapshots normally change only age and cuts. Reuse immutable terrain data.
        SmokeCloud cloud;
        if(previous!=null && previous.origin.equals(origin) && cells.equals(previous.filled))
            cloud=new SmokeCloud(origin,previous.filled,previous.detour);
        else if(cells.get(index(0,0,0)))
            cloud=flood(origin,p->cells.get(index(p.getX()-origin.getX(),p.getY()-origin.getY(),p.getZ()-origin.getZ())));
        else cloud=new SmokeCloud(origin,new BitSet(),new byte[0]);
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
