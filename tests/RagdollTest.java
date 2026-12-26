package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;

import static io.github.scsowo.pixelstrike.demo.Ragdoll.*;

public class RagdollTest {
    private static final AABB FLOOR=new AABB(-50,-1,-50,50,0,50);

    private static void check(Ragdoll body) {
        var points=body.pose();
        assert points.length==COUNT;
        var bounds=body.bounds();
        for(int i=0;i<COUNT;i++) {
            assert bounds.contains(points[i]);
            assert points[i].y>=(i==HEAD?.25:.125)-1e-6;
        }
        assert Math.abs(points[NECK].distanceTo(points[PELVIS])-.75)<.04;
        assert Math.abs(points[HEAD].distanceTo(points[NECK])-.25)<.04;
        for(int i=0;i<2;i++) {
            assert Math.abs(points[LEFT_SHOULDER+i].distanceTo(points[LEFT_HAND+i])-.5)<.04;
            assert Math.abs(points[LEFT_HIP+i].distanceTo(points[LEFT_FOOT+i])-.625)<.04;
        }
    }

    public static void main(String[] args) {
        var floor=List.of(FLOOR);
        var body=new Ragdoll(Vec3.ZERO,0,Vec3.ZERO);
        var start=body.pose();
        assert start[LEFT_SHOULDER].x>start[RIGHT_SHOULDER].x;
        for(int i=0;i<100;i++) {
            body.tick(floor);
            check(body);
        }
        assert start[HEAD].y==1.75 && body.point(HEAD).y<.4 : body.point(HEAD);
        assert body.sleeping();
        var resting=body.point(PELVIS);
        body.tick(floor);
        assert resting.equals(body.point(PELVIS));
        var hand=body.point(LEFT_HAND);
        body.impulse(hand,new Vec3(0,.33,0));
        assert !body.sleeping();
        body.tick(floor);
        assert body.point(LEFT_HAND).y-hand.y>body.point(PELVIS).y-resting.y;
        for(int i=0;i<100;i++) body.tick(floor);
        assert body.sleeping();
        body.wake();
        body.tick(List.of());
        assert body.point(HEAD).y<.25;

        // A fast knockback must not tunnel through even a thin pane.
        var wall=List.of(FLOOR,new AABB(-50,0,1,50,6,1.02));
        var moving=new Ragdoll(new Vec3(0,2,0),67,new Vec3(.12,.06,3));
        for(int i=0;i<100;i++) {
            moving.tick(wall);
            check(moving);
            for(var v:moving.pose()) assert v.z<=.8750001:v;
        }
        assert moving.sleeping();

        var stairs=List.of(FLOOR,new AABB(-50,0,0,50,.5,50));
        for(int yaw=0;yaw<360;yaw+=30) {
            var ledge=new Ragdoll(new Vec3(0,.5,.1),yaw,new Vec3(0,.06,-.14));
            var impact=new Ragdoll(new Vec3(0,0,.1),yaw,new Vec3(0,.06,.14));
            for(int i=0;i<120;i++) {
                ledge.tick(stairs);
                impact.tick(wall);
            }
            assert ledge.sleeping() && impact.sleeping();
            check(ledge);
            check(impact);
            var side=impact.point(LEFT_SHOULDER).subtract(impact.point(RIGHT_SHOULDER));
            assert side.dot(impact.point(LEFT_HAND).subtract(impact.point(RIGHT_HAND)))>0;
            assert side.dot(impact.point(LEFT_FOOT).subtract(impact.point(RIGHT_FOOT)))>0;
        }
        System.out.println("Ragdoll constraints, impulses, collision and sleep passed");
    }
}
