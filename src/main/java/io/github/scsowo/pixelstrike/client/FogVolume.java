package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.SmokeCloud;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Sample in world space once per snapshot. Each voxel stores extinction and
 * a softly lit grey value. A ray crossing multiple layers accumulates opacity. */
class FogVolume {
    static final Comparator<FogVolume> BACK_TO_FRONT=Comparator.comparingDouble(v->-v.distance);
    static final int N=SmokeCloud.SIZE*3;
    static final float STEP=1/3f;
    SmokeCloud cloud;
    AABB bounds;
    double distance;
    private int[] samples;
    private boolean dirty,coarse;
    private double extinction;

    // Only actual density at the camera counts. Do not fill a blast opening,
    // a bullet tunnel, the empty side of a wall or the space below a sealed floor.
    static int opacity(List<? extends FogVolume> volumes,Vec3 eye) {
        double clear=1;
        for(int i=0;i<volumes.size();i++) {
            var v=volumes.get(i);
            if(!v.bounds.contains(eye)) continue;
            double density=v.cloud.density(eye.x,eye.y,eye.z);
            double a=Math.min(1,density/.75);
            if(a>=1) return 255;
            clear*=1-a*a*(3-2*a);
        }
        return (int)Math.round(255*(1-clear));
    }

    void update(SmokeCloud next) {update(next,0);}
    void update(SmokeCloud next,long phase) {
        if(cloud==null || !next.center.equals(cloud.center))
            bounds=AABB.ofSize(next.center,SmokeCloud.SIZE,SmokeCloud.SIZE,SmokeCloud.SIZE);
        // A network update must not force every settled cloud to rebuild on the same frame.
        dirty|=!next.sharesTerrain(cloud) || cloud.hasCuts() || Math.abs(next.age()-cloud.age())>8
                || refresh(next,phase);
        cloud=next;
    }

    private static boolean refresh(SmokeCloud cloud,long phase) {
        return cloud.hasCuts() || cloud.age()<=60 || cloud.age()>=SmokeCloud.LIFE-SmokeCloud.FADE_TICKS || (phase&1)==0;
    }

    void tick(long phase) {
        boolean cuts=cloud.hasCuts();
        cloud.tick();
        // Stagger the slow billow on settled clouds. Opening, falling,
        // dissipation and transient holes still update at full tick rate.
        dirty|=cuts || refresh(cloud,phase);
    }
    void tick() {tick(0);}
    int size() {return coarse?SmokeCloud.SIZE:N;}
    float step() {return coarse?1:STEP;}

    // Skip invisible volumes and reuse the buffer across snapshots.
    void prepare() {prepare(false);}
    boolean prepare(boolean distant) {
        if(!dirty && coarse==distant) return false;
        coarse=distant;
        dirty=false;
        int n=size(),perBlock=coarse?1:3;
        if(samples==null || samples.length<n*n*n) samples=new int[n*n*n];
        else Arrays.fill(samples,0,n*n*n,0);
        float step=step();
        // A full ray can cross over 30 layers. Reduce their extinction together
        // during dissipation so the centre fades before the last few ticks too.
        extinction=step/(1+6*(1-cloud.fade()));
        double time=cloud.age()*.037;
        int r=SmokeCloud.R;
        for(int by=-r;by<=r;by++) for(int bz=-r;bz<=r;bz++) for(int bx=-r;bx<=r;bx++) {
            if(!cloud.filled(bx,by,bz)) continue;
            int startX=(bx+r)*perBlock,startY=(by+r)*perBlock,startZ=(bz+r)*perBlock;
            for(int y=startY;y<startY+perBlock;y++) for(int z=startZ;z<startZ+perBlock;z++)
                for(int x=startX;x<startX+perBlock;x++)
                    sample(x,y,z,n,step,time);
        }
        return true;
    }
    private void sample(int x,int y,int z,int n,float step,double time) {
        double height=(y-n/2)*step;
        double u=cloud.center.x+(x-n/2)*step,v=cloud.center.y+height,w=cloud.center.z+(z-n/2)*step;
        double density=cloud.density(u,v,w);
        if(density<=0) return;
        // Advect the lower texture down the ledge without moving the grid or its collisions.
        double flow=v+Math.min(1,Math.max(0,-height-.5))*Math.min(cloud.age(),55)*.055;
        double curl=Math.sin(1.9*u+time+Math.sin(w*2.1-flow))*.45
                +Math.sin(2.4*flow-1.3*time+Math.sin(u+w*2.8))*.35
                +Math.cos(3.8*w+u*2+flow*3-time)*.20;
        // Stable grain in world cells, with a cool base and a warmer rim.
        // Alpha remains continuous so the shot and blast openings refill smoothly.
        int noise=(x*317+y*1171+z*863);
        noise=(noise^(noise>>>5))*739;
        double light=112+Math.max(-2,height)*11+curl*49+(1-density)*35+((noise>>>5)&15)-7;
        int shade=Math.max(52,Math.min(212,(int)Math.round(light/16)*16));
        int warmth=(shade-128)/7;
        double opacity=255*(1-Math.exp(-density*(3.4+curl*1.35)*extinction));
        // Stable spatial dithering keeps very thin layers from vanishing in a single step.
        int alpha=(int)(opacity+(noise&255)/256.0);
        samples[x+n*(y+n*z)]=alpha<<24 | (shade+warmth-3)<<16 | shade<<8 | (shade+5-warmth);
    }
    int color(int index) {return samples[index];}
}
