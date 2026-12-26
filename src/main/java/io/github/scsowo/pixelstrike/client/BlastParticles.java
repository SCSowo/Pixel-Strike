package io.github.scsowo.pixelstrike.client;

import java.util.Random;
import net.minecraft.world.phys.Vec3;

/** Visual only. Sample each expanding shell once per game tick, never per rendered frame. */
final class BlastParticles {
    static final int TICKS=16;
    private final Random random;
    private final Vec3 pos;
    private final double radius;
    private int last=-1;

    BlastParticles(Vec3 pos,float radius) {
        this.pos=pos;
        this.radius=Math.min(8,radius);
        random=new Random(pos.hashCode());
    }

    interface Sink {
        void emit(boolean spark,double x,double y,double z,double vx,double vy,double vz);
    }

    void tick(long age,Vec3 camera,Sink out) {
        if(age<=last || age>TICKS || !(radius>0)) return;
        last=(int)age;
        double r=age==0?1.5:radius*age/TICKS;
        if(camera.distanceToSqr(pos)>(32+r)*(32+r)) return;
        int rods=Math.max(40,(int)(r*r*3));
        int sparks=Math.max(20,rods/4);
        for(int i=0;i<rods+sparks;i++) {
            double angle=2*Math.PI*random.nextDouble(),y=random.nextDouble()*2-1;
            double horizontal=Math.sqrt(1-y*y)*r;
            double speed=i<rods?.02:.1;
            out.emit(i>=rods,pos.x+horizontal*Math.cos(angle),pos.y+y*r,pos.z+horizontal*Math.sin(angle),
                    random.nextGaussian()*speed,random.nextGaussian()*speed,random.nextGaussian()*speed);
        }
    }
}
