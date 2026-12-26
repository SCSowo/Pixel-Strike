package io.github.scsowo.pixelstrike.demo;

import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BodyCollisionTest {
    public static void main(String[] args) {
        var front=new Ragdoll(Vec3.ZERO,0,Vec3.ZERO);
        var back=new Ragdoll(new Vec3(0,0,3),0,Vec3.ZERO);
        var pair=List.of(back,front);
        var start=new Vec3(0,1.12,-5);
        var ray=new Vec3(0,0,10);
        var hit=BodyCollision.first(pair,null,start,start.add(ray));
        assert hit.body()==front && hit.part()==BodyPose.Part.TORSO;
        assert Math.abs(hit.point().z+.125)<1e-6;
        // A closer wall or living target cuts off the segment before the body.
        assert BodyCollision.first(pair,null,start,new Vec3(0,1.12,-.2))==null;
        assert BodyCollision.first(pair,null,start.add(.52,0,0),start.add(.52,0,10))==null;
        assert BodyCollision.first(pair,null,start.add(.375,0,0),start.add(.375,0,10)).part()==BodyPose.Part.LEFT_ARM;
        assert BodyCollision.first(pair,null,start.add(.15,-.7,0),start.add(.15,-.7,10)).part()==BodyPose.Part.LEFT_LEG;
        assert BodyCollision.first(pair,null,start.add(0,.65,0),start.add(0,.65,10)).part()==BodyPose.Part.HEAD;
        assert BodyCollision.first(pair,null,hit.point().add(0,0,.1),start.add(ray)).body()==front;
        var floor=List.of(new AABB(-10,-1,-10,10,0,10));
        for(int i=0;i<120;i++) front.tick(floor);
        assert front.sleeping();
        assert BodyCollision.first(List.of(front),null,start,start.add(ray))==null;
        var mid=front.point(Ragdoll.NECK).lerp(front.point(Ragdoll.PELVIS),.5);
        hit=BodyCollision.first(List.of(front),null,mid.add(0,3,0),mid.add(0,-1,0));
        assert hit!=null && hit.part()==BodyPose.Part.TORSO;
        front.impulse(hit.point(),new Vec3(.2,0,0));
        assert !front.sleeping();
        for(var box:BodyPose.boxes(front.pose())) {
            assert Math.abs(box.x().cross(box.y()).dot(box.z())-1)<1e-6;
        }
    }
}
