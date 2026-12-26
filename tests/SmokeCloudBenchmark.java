package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import java.util.function.DoubleSupplier;

/** Optional JVM microbenchmark. Run this same file against each revision, separately from regressionTest. */
public class SmokeCloudBenchmark {
    private static final BlockPos START=new BlockPos(-337,-39,-303);
    private static final Vec3 C=Vec3.atCenterOf(START);
    private static final int RAYS=8192;
    private static volatile double sink;

    private static void measure(String label,int operations,DoubleSupplier work) {
        for(int i=0;i<6;i++) sink=work.getAsDouble();
        long[] elapsed=new long[9];
        for(int i=0;i<elapsed.length;i++) {
            long start=System.nanoTime();
            sink=work.getAsDouble();
            elapsed[i]=System.nanoTime()-start;
        }
        Arrays.sort(elapsed);
        System.out.printf(Locale.ROOT,"%-17s %9.1f ns/op   sum=%.10f%n",label,elapsed[4]/(double)operations,sink);
    }

    private static void rays(String label,SmokeCloud cloud,double bottom,double span,double offset,double width) {
        Random random=new Random(394005);
        Vec3[] from=new Vec3[RAYS],to=new Vec3[RAYS];
        for(int i=0;i<RAYS;i++) {
            from[i]=C.add(-8-30*random.nextDouble(),bottom+span*random.nextDouble(),offset+width*random.nextDouble());
            to[i]=C.add(8+30*random.nextDouble(),bottom+span*random.nextDouble(),offset+width*random.nextDouble());
        }
        measure(label,RAYS,()->{
            double sum=0;
            for(int i=0;i<RAYS;i++) sum+=cloud.opticalDepth(from[i],to[i]);
            return sum;
        });
    }

    private static void grid(String label,SmokeCloud cloud) {
        measure(label,39*39*39,()->{
            double sum=0;
            for(int y=-19;y<=19;y++) for(int z=-19;z<=19;z++) for(int x=-19;x<=19;x++)
                sum+=cloud.density(C.x+x/3.,C.y+y/3.,C.z+z/3.);
            return sum;
        });
    }

    public static void main(String[] args) {
        var cloud=SmokeCloud.spread(START,p->true);
        rays("bloom",cloud,.3,2,-7,14);
        for(int i=0;i<100;i++) cloud.tick();
        rays("distant",cloud,.3,2,12,40);
        rays("crossing",cloud,.3,2,-7,14);
        rays("mixed",cloud,-6,12,-30,60);
        rays("skirt",cloud,-6,5,-7,14);
        grid("grid",cloud);
        for(int i=0;i<20;i++) cloud.pierce(C.add(-9,.25,i*.32-3),C.add(9,1.3,3-i*.32));
        rays("20 cuts",cloud,.3,2,-7,14);
        grid("grid / 20 cuts",cloud);
        cloud.blast(C);
        rays("blast + 19 cuts",cloud,.3,2,-7,14);
        measure("rolling cuts",200,()->{
            var active=SmokeCloud.spread(START,p->true);
            for(int i=0;i<50;i++) active.tick();
            double sum=0;
            for(int i=0;i<200;i++) {
                active.tick();
                for(int j=0;j<2;j++) {
                    double z=(i+j*7)%20*.3-3;
                    active.pierce(C.add(-9,.25,z),C.add(9,1.3,-z));
                }
                for(int j=0;j<32;j++) sum+=active.opticalDepth(C.add(-14,1,j*.3-4),C.add(14,1,j*.3-4));
            }
            return sum;
        });
        measure("flood",100,()->{
            double sum=0;
            for(int i=0;i<100;i++) sum+=SmokeCloud.spread(START,p->true).density(C.x,C.y+.7,C.z);
            return sum;
        });
    }
}
