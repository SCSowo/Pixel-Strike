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
    public static final int R=6, SIZE=2*R+1, LIFE=360, FADE_TICKS=60;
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
    private Cut latestBlast;
    private int age;
    private double growth,radius,coreSqr,outerSqr,fade,outer,minY,maxY;
    private int[] cutMask;
    private int indexedCuts;

    private SmokeCloud(BlockPos origin,BitSet filled,byte[] detour) {
        this.origin=origin;
        this.center=Vec3.atCenterOf(origin);
        this.traceCenter=center.add(0,-1,0);
        this.filled=filled;
        this.detour=detour;
        setAge(0);
    }

    private static int index(int x,int y,int z) {
        return ((y+R)*SIZE+z+R)*SIZE+x+R;
    }

    /** Offset from the origin block. Unreachable cells stay empty at every age. */
    public boolean filled(int dx,int dy,int dz) {
        return dx>=-R && dx<=R && dy>=-R && dy<=R && dz>=-R && dz<=R && filled.get(index(dx,dy,dz));
    }

    public boolean hasCuts() {return !cuts.isEmpty();}
    /** load() shares this immutable mask only if both the origin and reachable cells match. */
    public boolean sharesTerrain(SmokeCloud other) {return other!=null && filled==other.filled;}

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
                int px=p.getX()-start.getX(),py=p.getY()-start.getY(),pz=p.getZ()-start.getZ();
                filled.set(index(px,py,pz));
                if(depth==14) continue;
                for(var dir:directions) {
                    int x=px+dir.getStepX(),y=py+dir.getStepY(),z=pz+dir.getStepZ();
                    if(Math.abs(y)>R || Math.abs(x)>R || Math.abs(z)>R) continue;
                    // Flow down and along steps, never back up through the underside of a floor.
                    if(y<=0 && dir==Direction.UP) continue;
                    if(y<0) {
                        if(x*x+z*z>34) continue;
                    } else if(depth>=10 || x*x+z*z+1.65*(y-1)*(y-1)>42) continue;
                    int cell=index(x,y,z);
                    if(seen.get(cell)) continue;
                    seen.set(cell);
                    var q=p.relative(dir);
                    if(!open.test(q)) continue;
                    if(y<0) detour[cell]=(byte)(depth+1+y-Math.abs(x)-Math.abs(z));
                    queue.add(q);
                }
            }
        }
        return new SmokeCloud(start,filled,detour);
    }

    private void setAge(int ticks) {
        age=ticks;
        growth=clamp(age/24.0);
        radius=1+(RADIUS-1)*growth;
        coreSqr=(radius-1.6)*(radius-1.6);
        // |billow| <= 1 + .65 + .28. Round the maximum displacement outwards.
        outer=radius+.78*growth+.001;
        outerSqr=outer*outer;
        double height=outer/Math.sqrt(1.65);
        maxY=center.y+.7+height;
        minY=Math.max(origin.getY()-R,center.y+.7-height-Math.max(0,age-7)*.105);
        double remaining=clamp((LIFE-age)/(double)FADE_TICKS);
        fade=remaining*remaining;
    }

    public boolean tick() {
        setAge(age+1);
        for(int i=cuts.size()-1;i>=0;i--) {
            var cut=cuts.get(i);
            if(age>=cut.end) removeCut(i);
            else cut.update(age);
        }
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

    private static final class Cut {
        final Vec3 a,delta;
        final double lengthSqr;
        final int end;
        final boolean blast;
        double radiusSqr,feather;
        Cut(Vec3 a,Vec3 delta,int end,boolean blast) {
            this.a=a;
            this.delta=delta;
            this.lengthSqr=delta.lengthSqr();
            this.end=end;
            this.blast=blast;
        }
        void update(int age) {
            double r=blast?RADIUS*clamp((end-age)/28.0):.55*clamp((end-age)/8.0);
            radiusSqr=r*r;
            feather=.1+.32*r;
        }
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
            removeCut(i==cuts.size()?0:i);
        }
        var cut=new Cut(a,b.subtract(a),end,blast);
        cut.update(age);
        cuts.add(cut);
        if(blast) latestBlast=cut;
    }

    // Delete the same bit from each mask instead of recalculating every surviving
    // trajectory when automatic fire replaces the oldest opening.
    private void removeCut(int i) {
        if(cuts.remove(i)==latestBlast) latestBlast=null;
        if(i>=indexedCuts) return;
        indexedCuts--;
        int lower=(1<<i)-1;
        for(int j=0;j<cutMask.length;j++) {
            int mask=cutMask[j];
            cutMask[j]=(mask&lower)|((mask>>>1)&~lower);
        }
    }

    // One bit per opening, in application order. Index a conservative maximum radius
    // including the feather and the cell half-diagonal, so shrinking never needs a rebuild.
    private void indexCuts() {
        if(cutMask==null) cutMask=new int[CELLS];
        for(int i=indexedCuts;i<cuts.size();i++) {
            var cut=cuts.get(i);
            double r=cut.blast?RADIUS:.55;
            double reach=Math.sqrt(r*r+.1+.32*r)+.867;
            var a=cut.a.subtract(center);
            var b=a.add(cut.delta);
            int x0=Math.max(-R,(int)Math.ceil(Math.min(a.x,b.x)-reach));
            int y0=Math.max(-R,(int)Math.ceil(Math.min(a.y,b.y)-reach));
            int z0=Math.max(-R,(int)Math.ceil(Math.min(a.z,b.z)-reach));
            int x1=Math.min(R,(int)Math.floor(Math.max(a.x,b.x)+reach));
            int y1=Math.min(R,(int)Math.floor(Math.max(a.y,b.y)+reach));
            int z1=Math.min(R,(int)Math.floor(Math.max(a.z,b.z)+reach));
            for(int y=y0;y<=y1;y++) for(int z=z0;z<=z1;z++) for(int x=x0;x<=x1;x++) {
                int cell=index(x,y,z);
                if(filled.get(cell) && cut.distanceSqr(center.x+x,center.y+y,center.z+z)<=reach*reach)
                    cutMask[cell]|=1<<i;
            }
        }
        indexedCuts=cuts.size();
    }

    private double applyCuts(int cell,double x,double y,double z,double value) {
        if(indexedCuts!=cuts.size()) indexCuts();
        for(int mask=cutMask[cell];mask!=0;mask&=mask-1) {
            var cut=cuts.get(Integer.numberOfTrailingZeros(mask));
            double gap=cut.distanceSqr(x,y,z)-cut.radiusSqr;
            if(gap<=0) return 0;
            if(gap<cut.feather) value*=gap/cut.feather;
        }
        return value;
    }

    public double density(double x,double y,double z) {
        int cell=cellAt(x,y,z);
        if(cell<0 || fade==0) return 0;
        if(latestBlast!=null && latestBlast.distanceSqr(x,y,z)<=latestBlast.radiusSqr) return 0;
        double dx=x-center.x,dy=y-center.y-.7,dz=z-center.z;
        double horizontal=dx*dx+dz*dz;
        double drop=origin.getY()-y;
        double skirt=1;
        if(drop>0) {
            // Trail the initial bloom. The leading edge reaches an exposed lip first,
            // then curls downwards. Keep the seam at the grenade's floor continuous.
            double travel=age-3*detour[cell];
            if(travel<=0 || drop>=R) return 0;
            // The lower skirt cannot rise faster than .105 per tick or more than .74 of its drop.
            double high=dy+Math.min(drop*.74,Math.max(0,travel-7)*.105);
            if(horizontal+1.65*high*high>outerSqr) return 0;
            double wave=Math.sin(dx*1.45+dz*.8+age*.055)*Math.cos(dz*1.7-dx*.6-age*.04);
            double fall=Math.max(0,travel-7-2*Math.sqrt(horizontal))*.105;
            dy+=Math.min(drop*(.68+.06*wave),fall);
            skirt=clamp((R-drop)*(1.15+.45*wave))*clamp(travel/6);
        }
        double d=horizontal+1.65*dy*dy;
        if(d>outerSqr) return 0;
        double radius=this.radius;
        // Distort the outer shell only. Keep the core opaque and let the same
        // moving boundary govern radar, guard vision and the rendered slices.
        if(d>coreSqr) {
            double t=age*.032;
            double billow=Math.sin(1.6*dx+1.3*dy+t)*Math.cos(1.2*dz-1.5*dy-t)
                    +.65*Math.cos(2.3*dz+1.1*dx+t)*Math.sin(2.5*dy-1.2*dx-t)
                    +.28*Math.sin(dx*4.5+dy*4+dz*3+t);
            radius+=.4*growth*billow;
        }
        double value=clamp((radius*radius-d)/(radius*1.65))*fade*skirt;
        return value>0 && !cuts.isEmpty()?applyCuts(cell,x,y,z,value):value;
    }

    private static boolean outside(double a,double b,double extent) {
        return a>extent && b>extent || a< -extent && b< -extent;
    }

    double opticalDepth(Vec3 from,Vec3 to) {
        if(fade==0 || outside(from.x-center.x,to.x-center.x,outer)
                || outside(from.z-center.z,to.z-center.z,outer)
                || from.y>maxY && to.y>maxY || from.y<minY && to.y<minY) return 0;
        double dx=to.x-from.x,dy=to.y-from.y,dz=to.z-from.z;
        double length=Math.sqrt(dx*dx+dy*dy+dz*dz);
        if(length<.001) return 0;
        double inv=1/length;
        dx*=inv;dy*=inv;dz*=inv;
        double x=traceCenter.x-from.x,y=traceCenter.y-from.y,z=traceCenter.z-from.z;
        double along=x*dx+y*dy+z*dz;
        if(x*x+y*y+z*z-along*along>REACH*REACH) return 0;
        double t=Math.max(0,along-REACH)+.125,end=Math.min(length,along+REACH);
        // Clip to the horizontal envelope, retaining the original quarter-block sample phase.
        double horizontal=dx*dx+dz*dz;
        if(horizontal>.000001) {
            double cross=x*dz-z*dx;
            double reach=outerSqr*horizontal-cross*cross;
            if(reach<0) return 0;
            double half=Math.sqrt(reach),middle=x*dx+z*dz;
            double enter=(middle-half)/horizontal;
            end=Math.min(end,(middle+half)/horizontal);
            if(enter>=end) return 0;
            while(t<enter) t+=.25;
        }
        double sum=0;
        for(;t<end;t+=.25) {
            sum+=.25*density(from.x+dx*t,from.y+dy*t,from.z+dz*t);
            if(sum>=1.3) break;
        }
        return sum;
    }

    public int age() {return age;}
    public double fade() {return fade;}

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
        cloud.setAge(tag.getInt("age"));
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
