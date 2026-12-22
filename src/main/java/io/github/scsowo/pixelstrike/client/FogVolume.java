package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.SmokeCloud;

/** Sample in world space once per snapshot. Each voxel stores extinction and
 * a softly lit grey value. A ray crossing multiple layers accumulates opacity. */
final class FogVolume {
    static final int N=SmokeCloud.SIZE*3;
    static final float STEP=1/3f;
    SmokeCloud cloud;
    private int[] samples;
    private boolean dirty;

    void update(SmokeCloud next) {
        cloud=next;
        dirty=true;
    }

    void tick() {
        cloud.tick();
        dirty=true;
    }

    // Skip invisible volumes and reuse the buffer across snapshots.
    void prepare() {
        if(!dirty) return;
        dirty=false;
        if(samples==null) samples=new int[N*N*N];
        else java.util.Arrays.fill(samples,0);
        double time=cloud.age()*.037;
        for(int y=0;y<N;y++) for(int z=0;z<N;z++) for(int x=0;x<N;x++) {
            double u=cloud.center.x+coord(x),v=cloud.center.y+coord(y),w=cloud.center.z+coord(z);
            double density=cloud.density(u,v,w);
            if(density<=0) continue;
            // Advect the lower texture down the ledge without moving the grid or its collisions.
            double flow=v+Math.min(1,Math.max(0,-coord(y)-.5))*Math.min(cloud.age(),55)*.055;
            double curl=Math.sin(1.9*u+time+Math.sin(w*2.1-flow))*.45
                    +Math.sin(2.4*flow-1.3*time+Math.sin(u+w*2.8))*.35
                    +Math.cos(3.8*w+u*2+flow*3-time)*.20;
            // Stable grain in world cells, with a cool base and a warmer rim.
            // Alpha remains continuous so the shot and blast openings refill smoothly.
            int noise=(x*317+y*1171+z*863);
            noise=(noise^(noise>>>5))*739;
            double light=112+Math.max(-2,coord(y))*11+curl*49+(1-density)*35+((noise>>>5)&15)-7;
            int shade=Math.max(52,Math.min(212,(int)Math.round(light/16)*16));
            int warmth=(shade-128)/7;
            int alpha=(int)(255*(1-Math.exp(-density*(3.4+curl*1.35)*STEP)));
            samples[x+N*(y+N*z)]=alpha<<24 | (shade+warmth-3)<<16 | shade<<8 | (shade+5-warmth);
        }
    }
    static float coord(int i) {return (i-N/2)*STEP;}
    int color(int index) {return samples[index];}
}
