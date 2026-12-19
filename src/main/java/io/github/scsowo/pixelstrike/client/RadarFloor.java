package io.github.scsowo.pixelstrike.client;

import java.util.Arrays;

/** One bit per standing height. Keep bridges separate from the street below. */
final class RadarFloor {
    final int n;
    final int[] floors,grass,paths;
    private final int[] queue;
    private final boolean[] queued;
    private int head,tail,mask;
    private int fallback=-1, fallbackBit;
    RadarFloor(int n) {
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
    // NativeImage uses ABGR.
    int color(int i) {
        if(paths[i]==0) return 0xff211711;
        int h=Integer.numberOfTrailingZeros(paths[i]);
        if(i%n==0 || i%n==n-1 || i<n || i+n>=paths.length ||
                paths[i-1]==0 || paths[i+1]==0 || paths[i-n]==0 || paths[i+n]==0)
            return 0xffeacba8;
        int light=Math.max(65,Math.min(155,80+(h-6)*8));
        return 0xff000000 | (light+45)<<16 | (light+24)<<8 | light;
    }
}
