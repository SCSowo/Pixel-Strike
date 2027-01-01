package io.github.scsowo.pixelstrike.client;

import java.util.Random;
import net.minecraft.world.phys.Vec3;

/** Low red dust thrown out around the base of the column, sampled once per game tick. */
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
        double r=radius*(1-Math.exp(-.24*(age+.35)));
        if(camera.distanceToSqr(pos)>(32+r)*(32+r)) return;
        int sparks=age==0?12:age<10?4:0;
        int embers=age<=8?6:3;
        for(int i=0;i<sparks+embers;i++) {
            boolean spark=i<sparks;
            double angle=2*Math.PI*random.nextDouble(), x=Math.cos(angle), z=Math.sin(angle);
            double d=r*(.78+.22*random.nextDouble());
            double speed=(spark?.32:.15)*(.4+random.nextDouble())/(1+age*.13);
            double height=random.nextDouble()*(spark?.76:.36);
            out.emit(spark,pos.x+x*d,pos.y+height,pos.z+z*d,
                    x*speed,.035+random.nextDouble()*speed,z*speed);
        }
    }
}
