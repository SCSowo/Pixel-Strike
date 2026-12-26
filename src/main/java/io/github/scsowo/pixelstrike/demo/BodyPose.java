package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static io.github.scsowo.pixelstrike.demo.Ragdoll.*;

/** The renderer and projectile tests use the same six oriented Minecraft skin boxes.
 * Local X points to the player's left, Y to the feet and Z to the back. */
public final class BodyPose {
    public enum Part { HEAD, TORSO, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG }

    public record Box(Part part,Vec3 center,Vec3 x,Vec3 y,Vec3 z,Vec3 half) {
        private Vec3 local(Vec3 point) {
            var p=point.subtract(center);
            return new Vec3(p.dot(x),p.dot(y),p.dot(z));
        }

        Vec3 clip(Vec3 start,Vec3 end) {
            var bounds=new AABB(-half.x,-half.y,-half.z,half.x,half.y,half.z);
            Vec3 a=local(start);
            if(bounds.contains(a)) return start;
            Vec3 p=bounds.clip(a,local(end)).orElse(null);
            return p==null?null:center.add(x.scale(p.x)).add(y.scale(p.y)).add(z.scale(p.z));
        }
    }

    private static final Vec3 DOWN=new Vec3(0,-1,0), EAST=new Vec3(1,0,0), SOUTH=new Vec3(0,0,1);
    private BodyPose() {}

    private static Box box(Part part,Vec3 center,Vec3 side,Vec3 axis,double width,double height) {
        var y=axis.lengthSqr()<1e-7?DOWN:axis.normalize();
        var z=side.cross(y);
        if(z.lengthSqr()<1e-5) z=(Math.abs(y.x)<.9?EAST:SOUTH).cross(y);
        z=z.normalize();
        return new Box(part,center,y.cross(z),y,z,new Vec3(width/2,height/2,part==Part.HEAD?.25:.125));
    }

    public static Box[] boxes(Vec3[] p) {
        var side=p[LEFT_SHOULDER].subtract(p[RIGHT_SHOULDER]);
        var hips=p[LEFT_HIP].subtract(p[RIGHT_HIP]);
        return new Box[]{
                box(Part.HEAD,p[HEAD],side,p[NECK].subtract(p[HEAD]),.5,.5),
                box(Part.TORSO,p[NECK].lerp(p[PELVIS],.5),side,p[PELVIS].subtract(p[NECK]),.5,.75),
                limb(Part.LEFT_ARM,p[LEFT_SHOULDER],p[LEFT_HAND],side,false),
                limb(Part.RIGHT_ARM,p[RIGHT_SHOULDER],p[RIGHT_HAND],side,false),
                limb(Part.LEFT_LEG,p[LEFT_HIP],p[LEFT_FOOT],hips,true),
                limb(Part.RIGHT_LEG,p[RIGHT_HIP],p[RIGHT_FOOT],hips,true)
        };
    }

    private static Box limb(Part part,Vec3 start,Vec3 end,Vec3 side,boolean leg) {
        return box(part,start.lerp(end,leg?.6:.5),side,end.subtract(start),.25,.75);
    }
}
