package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.ArrayList;

/** Server-side, fixed-step articulated player. All distances are in blocks. */
public final class Ragdoll {
    public static final int HEAD=0, NECK=1, PELVIS=2, LEFT_SHOULDER=3, RIGHT_SHOULDER=4,
            LEFT_HAND=5, RIGHT_HAND=6, LEFT_HIP=7, RIGHT_HIP=8, LEFT_FOOT=9, RIGHT_FOOT=10, COUNT=11;
    private static final int STEPS=6, ITERATIONS=4;
    private static final double GRAVITY=.08/(STEPS*STEPS), MAX_STEP=1.2/STEPS;
    private static final int[] FRAME={NECK,PELVIS,LEFT_SHOULDER,RIGHT_SHOULDER,LEFT_HIP,RIGHT_HIP};
    private static final int[][] SPANS={{NECK,PELVIS},{LEFT_SHOULDER,LEFT_HAND},{RIGHT_SHOULDER,RIGHT_HAND},
            {LEFT_HIP,LEFT_FOOT},{RIGHT_HIP,RIGHT_FOOT}};
    private final Vector3d[] points=new Vector3d[COUNT],previous=new Vector3d[COUNT],speed=new Vector3d[COUNT];
    private final Vector3d up=new Vector3d(0,1,0),left=new Vector3d(),center=new Vector3d();
    private final Vector3d delta=new Vector3d(),direction=new Vector3d(),mid=new Vector3d();
    private final ArrayList<AABB> boxes=new ArrayList<>();
    private int quiet;

    public Ragdoll(Vec3 feet,float yaw,Vec3 velocity) {
        double angle=Math.toRadians(yaw);
        left.set(Math.cos(angle),0,Math.sin(angle));
        for(int i=0;i<COUNT;i++) {
            points[i]=new Vector3d();
            previous[i]=new Vector3d();
            speed[i]=new Vector3d(velocity.x,velocity.y,velocity.z).div(STEPS);
        }
        center.set(feet.x,feet.y+.75,feet.z);
        frame();
        points[HEAD].set(points[NECK]).y+=.25;
        for(int i=0;i<2;i++) {
            points[LEFT_HAND+i].set(points[LEFT_SHOULDER+i]).y-=.5;
            points[LEFT_FOOT+i].set(points[LEFT_HIP+i]).y-=.625;
        }
        // A small imbalance initiates the fall even if the player died standing still.
        double lean=velocity.x*(-left.z)+velocity.z*left.x<0?-.09:.09;
        direction.set(-left.z,0,left.x);
        for(int i=0;i<COUNT;i++)
            speed[i].fma((points[i].y-feet.y-.5)*lean/STEPS,direction);
        speed[LEFT_HAND].fma(.065/STEPS,left);
        speed[RIGHT_HAND].fma(-.045/STEPS,left);
        speed[LEFT_FOOT].fma(-lean/STEPS,direction);
        speed[RIGHT_FOOT].fma(-.4*lean/STEPS,direction);
    }

    public Vec3 point(int index) {
        var v=points[index];
        return new Vec3(v.x,v.y,v.z);
    }
    public Vec3[] pose() {
        var result=new Vec3[COUNT];
        for(int i=0;i<COUNT;i++) result[i]=point(i);
        return result;
    }
    public AABB bounds() {
        delta.set(points[HEAD]);
        mid.set(delta);
        for(var p:points) {delta.min(p);mid.max(p);}
        // The rotating head cube has a half diagonal of sqrt(3)/4.
        return new AABB(delta.x,delta.y,delta.z,mid.x,mid.y,mid.z).inflate(.44);
    }

    public boolean sleeping() {return quiet>=8;}
    public void wake() {quiet=0;}

    /** Velocity kick in blocks/tick. A hit near a hand or foot also turns the torso. */
    public void impulse(Vec3 hit,Vec3 velocity) {
        if(velocity.lengthSqr()<1e-10) return;
        wake();
        direction.set(velocity.x,velocity.y,velocity.z);
        for(int i=0;i<COUNT;i++) {
            double d2=points[i].distanceSquared(hit.x,hit.y,hit.z);
            speed[i].fma(1/(STEPS*(1+3*d2)),direction);
        }
    }

    /** One 20 Hz tick. Supply block collision boxes in world space around bounds().inflate(1.5). */
    public void tick(Iterable<AABB> solids) {
        if(sleeping()) return;
        for(var box:solids) boxes.add(box);
        double motion=0;
        boolean supported=false;
        for(int step=0;step<STEPS;step++) {
            for(int i=0;i<COUNT;i++) {
                previous[i].set(points[i]);
                speed[i].mul(.995).y-=GRAVITY;
                if(speed[i].lengthSquared()>MAX_STEP*MAX_STEP) speed[i].normalize(MAX_STEP);
                points[i].add(speed[i]);
            }
            for(int iteration=0;iteration<ITERATIONS;iteration++) {
                fitFrame();
                joint(NECK,HEAD,.25,.72);
                for(int i=0;i<2;i++) {
                    joint(LEFT_SHOULDER+i,LEFT_HAND+i,.5,-.8);
                    joint(LEFT_HIP+i,LEFT_FOOT+i,.625,.25);
                }
                separate(LEFT_FOOT,RIGHT_FOOT);
                separate(LEFT_HAND,RIGHT_HAND);
                if(boxes.isEmpty()) continue;
                // Midpoints keep thin railings and stair edges from cutting through a limb.
                for(var span:SPANS) {
                    int a=span[0],b=span[1];
                    mid.set(points[a]).lerp(points[b],.5);
                    delta.set(mid);
                    direction.set(previous[a]).lerp(previous[b],.5);
                    resolve(mid,direction,.125);
                    mid.sub(delta);
                    points[a].add(mid);
                    points[b].add(mid);
                }
                for(int i=0;i<COUNT;i++) resolve(points[i],previous[i],i==HEAD?.25:.125);
            }
            for(int i=0;i<COUNT;i++) {
                var v=speed[i].set(points[i]).sub(previous[i]);
                if(onGround(points[i],i==HEAD?.25:.125)) {
                    supported=true;
                    v.x*=.66;
                    v.z*=.66;
                    if(v.y<0) v.y=0;
                }
                motion=Math.max(motion,v.lengthSquared());
            }
        }
        boxes.clear();
        quiet=supported && motion<1e-6?quiet+1:0;
        if(sleeping()) for(var v:speed) v.zero();
    }

    // Project six mass points onto a rigid box, preserving their collective center of mass.
    private void fitFrame() {
        center.zero();
        for(int i:FRAME) center.add(points[i]);
        center.div(FRAME.length);
        delta.set(points[NECK]).add(points[LEFT_SHOULDER]).add(points[RIGHT_SHOULDER])
                .sub(points[PELVIS]).sub(points[LEFT_HIP]).sub(points[RIGHT_HIP]);
        if(delta.lengthSquared()>1e-8) up.set(delta).normalize();
        delta.set(points[LEFT_SHOULDER]).sub(points[RIGHT_SHOULDER]).mul(3)
                .add(points[LEFT_HIP]).sub(points[RIGHT_HIP]);
        delta.fma(-up.dot(delta),up);
        if(delta.lengthSquared()>1e-8) left.set(delta).normalize();
        center.fma(-1.0/3,up);
        frame();
    }

    private void frame() {
        points[NECK].set(center).fma(.75,up);
        points[PELVIS].set(center);
        for(int i=0;i<2;i++) {
            int sign=i==0?1:-1;
            points[LEFT_SHOULDER+i].set(center).fma(.625,up).fma(sign*.375,left);
            points[LEFT_HIP+i].set(center).fma(sign*.125,left);
        }
    }

    // Cone-limited ball joints, with a heavier torso than the free end of a limb.
    private void joint(int base,int tip,double length,double limit) {
        double sign=tip==HEAD?1:-1;
        delta.set(points[tip]).sub(points[base]);
        if(delta.lengthSquared()<1e-10) direction.set(up).mul(sign);
        else direction.set(delta).normalize();
        // Minecraft limbs are straight boxes, with no elbows or knees to bend
        // around the torso. Keep each one on its own side after a wall impact.
        int side=tip==RIGHT_HAND || tip==RIGHT_FOOT?-1:1;
        double across=direction.dot(left);
        if(tip!=HEAD && side*across<0) {
            direction.fma(-across,left);
            if(direction.lengthSquared()<1e-8) direction.set(up).negate();
            else direction.normalize();
        }
        double dot=direction.dot(up);
        if(dot*sign<limit) {
            direction.fma(-dot,up);
            if(direction.lengthSquared()<1e-10) direction.set(left).mul(side);
            direction.normalize(Math.sqrt(1-limit*limit)).fma(sign*limit,up);
        }
        direction.mul(length).sub(delta);
        points[base].fma(-.25,direction);
        points[tip].fma(.75,direction);
    }

    private void separate(int a,int b) {
        delta.set(points[a]).sub(points[b]);
        double d=delta.length();
        if(d>=.25) return;
        if(d<1e-6) delta.set(left);
        delta.normalize((.25-d)*.5);
        points[a].add(delta);
        points[b].sub(delta);
    }

    private boolean onGround(Vector3d p,double r) {
        for(var b:boxes)
            if(Math.abs(p.y-r-b.maxY)<1e-5 && p.x>b.minX-r && p.x<b.maxX+r && p.z>b.minZ-r && p.z<b.maxZ+r)
                return true;
        return false;
    }

    // A substep is shorter than the diameter of the smallest collider. Prefer the
    // entry face, using the shallowest exit only for initial overlap with terrain.
    private void resolve(Vector3d p,Vector3d old,double r) {
        for(var b:boxes) {
            double x0=b.minX-r,x1=b.maxX+r,y0=b.minY-r,y1=b.maxY+r,z0=b.minZ-r,z1=b.maxZ+r;
            if(p.y>=y1 || p.y<=y0 || p.x>=x1 || p.x<=x0 || p.z>=z1 || p.z<=z0) continue;
            if(old.y>=y1) p.y=y1;
            else if(old.y<=y0) p.y=y0;
            else if(old.x>=x1) p.x=x1;
            else if(old.x<=x0) p.x=x0;
            else if(old.z>=z1) p.z=z1;
            else if(old.z<=z0) p.z=z0;
            else {
                double x=p.x-x0<x1-p.x?x0:x1,y=p.y-y0<y1-p.y?y0:y1,z=p.z-z0<z1-p.z?z0:z1;
                double d=Math.min(Math.abs(x-p.x),Math.min(Math.abs(y-p.y),Math.abs(z-p.z)));
                if(d==Math.abs(y-p.y)) p.y=y;
                else if(d==Math.abs(x-p.x)) p.x=x;
                else p.z=z;
            }
        }
    }
}
