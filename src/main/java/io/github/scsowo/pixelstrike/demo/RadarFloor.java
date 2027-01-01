package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.BlockGetter;
import java.util.Arrays;
import java.util.List;

/** One bit per standing height. Keep bridges separate from the street below. */
public final class RadarFloor {
    public record Area(int left,int top,int size,int base) {}

    public static Area area(CompoundTag n,BlockPos p) {
        int[] q=n.getIntArray("bounds");
        if (q.length!=6) {
            if(n.contains("t")) {
                q=n.getIntArray("t").clone();
                for (var k:List.of("ct","a","b")) {
                    var a=n.getIntArray(k);
                    for(int j=0;j<6;j+=2) {
                        q[j]=Math.min(q[j],a[j]);
                        q[j+1]=Math.max(q[j+1],a[j+1]);
                    }
                }
                q[0]-=36; q[1]+=36; q[4]-=36; q[5]+=36;
            } else q=Arena.zone(p.offset(-60,0,-60),p.offset(60,0,60));
        }
        int size=Math.max(24,Math.max(q[1]-q[0],q[5]-q[4])+1);
        int left=q[0]-(size-(q[1]-q[0]+1))/2;
        int top=q[4]-(size-(q[5]-q[4]+1))/2;
        int[] t=n.getIntArray("t"),ct=n.getIntArray("ct");
        int base=t.length==6 && ct.length==6 ? Math.min(t[2],ct[2])+1 : q[2];
        return new Area(left,top,size,base);
    }

    // Sample a walkable layer instead of the roof. Never request a missing chunk.
    public boolean sample(BlockGetter world,BlockPos.MutableBlockPos p,int x,int z,int i,int base) {
        int empty=0,lawn=0,excluded=0;
        for(int k=0;k<26;k++) {
            var state=world.getBlockState(p.set(x,base-7+k,z));
            if(state.is(net.minecraft.world.level.block.Blocks.BARRIER) || state.liquid()) excluded|=1<<k;
            if(state.isAir() || state.getCollisionShape(world,p).isEmpty()) empty|=1<<k;
            else if(state.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) lawn|=1<<k;
        }
        int levels=~empty & ~excluded & ~(excluded>>>1) & (empty>>>1) & (empty>>>2);
        lawn&=levels;
        boolean changed=floors[i]!=levels || grass[i]!=lawn;
        floors[i]=levels;
        grass[i]=lawn;
        return changed;
    }
    public void rebuild(CompoundTag map,Area area,BlockPos pos) {
        reset();
        boolean zones=false;
        for(String key:List.of("t","ct","a","b")) {
            int[] q=map.getIntArray(key);
            if(q.length!=6) continue;
            zones=true;
            seed(Math.floorDiv(q[0]+q[1],2)-area.left,
                    Math.floorDiv(q[4]+q[5],2)-area.top,(q[2]+q[3])/2-area.base+6);
        }
        if(pos!=null) seed(pos.getX()-area.left,pos.getZ()-area.top,pos.getY()-area.base+6);
        if(!zones && head==tail) {
            int[] bounds=map.getIntArray("bounds");
            if(bounds.length==6) {solveBounds(area,bounds);return;}
        }
        solve();
    }

    // Without objectives or a nearby viewer, choose a common walkable layer near the
    // selected feet height. The centre alone may be a wall or a hole in the map.
    private void solveBounds(Area area,int[] q) {
        int left=Math.max(0,q[0]-area.left),right=Math.min(n-1,q[1]-area.left);
        int top=Math.max(0,q[4]-area.top),bottom=Math.min(n-1,q[5]-area.top);
        int[] counts=new int[Integer.SIZE];
        for(int z=top;z<=bottom;z++) for(int x=left;x<=right;x++) {
            int i=z*n+x;
            for(int b=floors[i];b!=0;b&=b-1)
                counts[Integer.numberOfTrailingZeros(b)]+=(Integer.lowestOneBit(b)&grass[i]&mask)==0?2:1;
        }
        int layer=0;
        double best=0;
        for(int h=0;h<counts.length;h++) {
            int dy=h-6;
            double score=(double)counts[h]/(1+dy*dy);
            if(score>best) {best=score;layer=1<<h;}
        }
        if(layer==0) return;
        mask&=~layer;
        for(int z=top;z<=bottom;z++) for(int x=left;x<=right;x++) add(z*n+x,layer);
        solve();
        // The square texture may include unrelated land along the shorter axis.
        for(int z=0;z<n;z++) {
            if(z<top || z>bottom) Arrays.fill(paths,z*n,(z+1)*n,0);
            else {
                Arrays.fill(paths,z*n,z*n+left,0);
                Arrays.fill(paths,z*n+right+1,(z+1)*n,0);
            }
        }
    }

    final int n;
    final int[] floors,grass,paths;
    private final int[] queue;
    private final boolean[] queued;
    private int head,tail,mask;
    private int fallback=-1, fallbackBit;
    public RadarFloor(int n) {
        this.n=n;
        floors=new int[n*n];
        grass=new int[n*n];
        paths=new int[n*n];
        queue=new int[n*n+1];
        queued=new boolean[n*n];
    }
    void reset() {
        Arrays.fill(paths,0);
        head=tail=mask=0;
        fallback=-1;
        // Outside the play area a flat-world grass plane can continue under buildings.
        int[] counts=new int[30];
        int samples=0;
        for(int i=0;i<grass.length;i++) {
            if(floors[i]!=0) samples++;
            if(grass[i]!=0) counts[Integer.numberOfTrailingZeros(grass[i])]++;
        }
        for(int i=0;i<counts.length;i++) if(counts[i]>n && counts[i]*8>samples) mask|=1<<i;
    }
    private void add(int index,int bits) {
        int more=floors[index]&bits&~paths[index]&~(grass[index]&mask);
        if(more==0) return;
        paths[index]|=more;
        if(!queued[index]) {
            queued[index]=true;
            queue[tail]=index;
            tail=(tail+1)%queue.length;
        }
    }
    void seed(int x,int z,int h) {
        int best=-1,bit=0,score=Integer.MAX_VALUE;
        for(int dz=-4;dz<=4;dz++) for(int dx=-4;dx<=4;dx++) {
            if(x+dx<0 || x+dx>=n || z+dz<0 || z+dz>=n) continue;
            int j=(z+dz)*n+x+dx;
            for(int b=floors[j];b!=0;b&=b-1) {
                int dy=Integer.numberOfTrailingZeros(b)-h;
                int cost=dx*dx+dz*dz+dy*dy*3;
                if(cost<score) { score=cost; best=j; bit=Integer.lowestOneBit(b); }
            }
        }
        if(best<0 || score>75) return;
        if((grass[best]&bit&mask)!=0) { fallback=best; fallbackBit=bit; return; }
        add(best,bit);
    }
    void solve() {
        if(head==tail && fallback>=0) { mask=0; add(fallback,fallbackBit); }
        while(head!=tail) {
            int j=queue[head];
            head=(head+1)%queue.length;
            queued[j]=false;
            int bits=paths[j]|paths[j]<<1|paths[j]>>>1;
            if(j%n>0) add(j-1,bits);
            if(j%n<n-1) add(j+1,bits);
            if(j>=n) add(j-n,bits);
            if(j+n<paths.length) add(j+n,bits);
        }
    }
    byte shade(int i) {
        if(paths[i]==0) return 0;
        int h=Integer.numberOfTrailingZeros(paths[i]);
        if(i%n==0 || i%n==n-1 || i<n || i+n>=paths.length ||
                paths[i-1]==0 || paths[i+1]==0 || paths[i-n]==0 || paths[i+n]==0)
            return 1;
        return (byte)(h+2);
    }
    public int color(int i) { return rgba(shade(i)); }

    // NativeImage uses ABGR. A preview needs only one palette index per column.
    public static int rgba(byte shade) {
        if(shade==0) return 0xff211711;
        if(shade==1) return 0xffeacba8;
        int light=Math.max(65,Math.min(155,80+(shade-2-6)*8));
        return 0xff000000 | (light+45)<<16 | (light+24)<<8 | light;
    }
}
