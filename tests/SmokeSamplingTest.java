package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import java.util.BitSet;
import java.util.Random;

/** Compare clipped rays and the per-cell opening index to their unpruned equivalents. */
public class SmokeSamplingTest {
    private static double fullRay(SmokeCloud cloud,Vec3 from,Vec3 to) {
        var delta=to.subtract(from);
        double length=delta.length();
        if(length<.001) return 0;
        var dir=delta.scale(1/length);
        var offset=cloud.center.add(0,-1,0).subtract(from);
        double along=offset.dot(dir);
        if(offset.lengthSqr()-along*along>64) return 0;
        double sum=0;
        for(double t=Math.max(0,along-8)+.125;t<Math.min(length,along+8);t+=.25) {
            sum+=.25*cloud.density(from.x+dir.x*t,from.y+dir.y*t,from.z+dir.z*t);
            if(sum>=1.3) break;
        }
        return sum;
    }

    private static double clamp(double v) {return Math.max(0,Math.min(1,v));}

    private static double allCuts(SmokeCloud bare,Vec3 p,int[][] cuts) {
        double value=bare.density(p.x,p.y,p.z);
        if(value==0) return 0;
        for(var cut:cuts) {
            int left=cut[6]-bare.age();
            if(left<=0) continue;
            var a=bare.center.add(cut[0]/64.,cut[1]/64.,cut[2]/64.);
            var d=new Vec3(cut[3]/64.,cut[4]/64.,cut[5]/64.);
            var v=p.subtract(a);
            double t=d.lengthSqr()==0?0:clamp(v.dot(d)/d.lengthSqr());
            double r=cut[7]==1?5.55*clamp(left/28.):.55*clamp(left/8.);
            value*=clamp((v.subtract(d.scale(t)).lengthSqr()-r*r)/(.1+.32*r));
        }
        return value;
    }

    private static Vec3 point(Random rng,Vec3 c,double range) {
        return c.add((rng.nextDouble()*2-1)*range,rng.nextDouble()*13-6.5,(rng.nextDouble()*2-1)*range);
    }

    public static void main(String[] args) {
        var rng=new Random(57291);
        var origin=new BlockPos(-337,-39,-303);
        var cloud=SmokeCloud.spread(origin,p->p.getY()>=origin.getY() || p.getX()!=origin.getX());
        var c=cloud.center;
        var filled=BitSet.valueOf(cloud.save().getLongArray("cells"));
        int index=0;
        for(int y=-6;y<=6;y++) for(int z=-6;z<=6;z++) for(int x=-6;x<=6;x++)
            assert cloud.filled(x,y,z)==filled.get(index++);
        assert !cloud.filled(-7,0,0) && !cloud.filled(0,7,0) && !cloud.filled(0,0,Integer.MIN_VALUE);
        assert !cloud.hasCuts() && cloud.opticalDepth(c,c)==0;
        for(int age=0;age<=SmokeCloud.LIFE;age++) {
            if(age>=45 && age<=82) {
                if(age%12==0) cloud.blast(point(rng,c,3));
                for(int i=0;i<4;i++) cloud.pierce(point(rng,c,7),point(rng,c,7));
            }
            for(int i=0;i<18;i++) {
                var a=point(rng,c,16);
                var b=i%3==0?a.add(0,13,0):i%3==1?point(rng,c,6):point(rng,c,40);
                assert cloud.opticalDepth(a,b)==fullRay(cloud,a,b);
                assert cloud.opticalDepth(b,a)==fullRay(cloud,b,a);
            }
            if(age==48) {
                var wire=cloud.save();
                var replica=SmokeCloud.load(wire);
                var cuts=wire.getList("cuts",Tag.TAG_INT_ARRAY);
                cuts.add(new IntArrayTag(new int[]{-128,0,71,0,0,0,age+42,1}));
                cuts.add(new IntArrayTag(new int[]{128,56,-50,0,0,0,age+15,0}));
                replica=SmokeCloud.load(wire,replica);
                int[][] paths=new int[cuts.size()][];
                for(int i=0;i<paths.length;i++) paths[i]=cuts.getIntArray(i);
                wire.remove("cuts");
                var bare=SmokeCloud.load(wire,replica);
                for(int i=0;i<=42;i++) {
                    assert replica.hasCuts()==(i<42);
                    for(int j=0;j<600;j++) {
                        var p=point(rng,c,6);
                        assert replica.density(p.x,p.y,p.z)==allCuts(bare,p,paths);
                    }
                    bare.tick();
                    replica.tick();
                }
            }
            cloud.tick();
        }
        assert !cloud.hasCuts();
        System.out.println("Smoke sampling, opening masks and ray phase passed");
    }
}
