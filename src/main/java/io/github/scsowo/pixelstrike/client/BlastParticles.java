package io.github.scsowo.pixelstrike.client;

import java.util.Random;
import net.minecraft.world.phys.Vec3;

/** Local electric burst and low, outward-moving embers. Sample at most once per game tick. */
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
        int sparks=age==0?56:age<=4?14:Math.max(0,10-(int)age);
        int embers=age==0?24:age<=8?8:3;
        for(int i=0;i<sparks+embers;i++) {
            boolean spark=i<sparks;
            double angle=2*Math.PI*random.nextDouble(), x=Math.cos(angle), z=Math.sin(angle);
            double d=r*(.25+.75*random.nextDouble());
            double speed=(spark?.55:.15)*(.4+random.nextDouble())/(1+age*.13);
            double height=random.nextDouble()*(spark?1.25:.45);
            out.emit(spark,pos.x+x*d,pos.y+height,pos.z+z*d,
                    x*speed,.035+random.nextDouble()*speed,z*speed);
        }
    }
}
