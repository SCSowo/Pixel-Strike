package io.github.scsowo.pixelstrike.demo;

import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Perception and short-range decisions. A sound carries no target identity. */
final class BotContact {
    private BotContact() {}

    static Vec3 aim(Vec3 from,Vec3 eyes,AABB box,boolean expert,Predicate<Vec3> visible) {
        if(expert && visible.test(eyes)) return eyes;
        var chest=box.getCenter().add(0,.15*box.getYsize(),0);
        if(visible.test(chest)) return chest;
        if(!expert && visible.test(eyes)) return eyes;
        // Both samples lie inside the hit box even at a diagonal to the observer.
        var toward=chest.subtract(from).multiply(1,0,1).normalize();
        var shoulder=chest.add(0,box.getYsize()*.08,0);
        var side=new Vec3(-toward.z,0,toward.x).scale(Math.min(box.getXsize(),box.getZsize())*.38);
        var a=shoulder.add(side);
        if(visible.test(a)) return a;
        var b=shoulder.subtract(side);
        return visible.test(b)?b:null;
    }

    static boolean crosses(Vec3 eye,Vec3 aim,AABB box) {
        var expanded=box.inflate(.08);
        return expanded.contains(eye) || expanded.clip(eye,aim).isPresent();
    }

    /** A jump peek needs a fresh contact and a real stride along its own route. */
    static final class JumpPeek {
        private int freshUntil,deadline,lastTick;
        private Vec3 previous;

        void cue(int now,boolean shotOrSight) {
            freshUntil=shotOrSight?now+24:0;
            previous=null;
        }

        boolean fresh(int now) {return now<freshUntil;}

        void start(int now,Vec3 origin) {
            previous=origin;
            lastTick=now;
            deadline=now+8;
        }

        Vec3 stride(int now,Vec3 pos,Vec3 goal) {
            if(previous==null || now!=lastTick+1 || now>deadline || !fresh(now)) return null;
            lastTick=now;
            var step=pos.subtract(previous).multiply(1,0,1);
            previous=pos;
            if(step.lengthSqr()<.0036) return null;
            // Spend the opportunity on the first actual step, even if the lane is unsuitable.
            previous=null;
            var forward=goal.subtract(pos).multiply(1,0,1).normalize();
            return step.lengthSqr()<=.25 && step.dot(forward)>.04?step:null;
        }

        static boolean gainsSight(Vec3 eye,Vec3 target,Vec3 step,AABB body,Predicate<AABB> clear,
                                  BiPredicate<Vec3,Vec3> visible) {
            // Require a wall even after walking forward. Smoke alone cannot justify a jump.
            if(visible.test(eye,target)) return false;
            var lead=step.scale(3);
            var ahead=eye.add(lead);
            return clear.test(body.expandTowards(lead.x,1.3,lead.z))
                    && !visible.test(ahead,target) && visible.test(ahead.add(0,1.1,0),target);
        }
    }

    static double hearing(double radius,int walls,boolean otherFloor) {
        if(walls==0) return radius;
        boolean shot=radius>=40;
        double through=walls==1?(shot?.72:.54):(shot?.42:.25);
        return radius*through*(otherFloor?.65:1);
    }

    static double pressure(float aggression,float health,int mates,int enemies,boolean reload) {
        double numbers=Math.max(-2,Math.min(2,mates-enemies));
        return Math.max(-1,Math.min(1,aggression*.45+numbers*.18+(reload?.55:0)-(health<.36?.9:0)));
    }

    static boolean yieldLane(int self,int other,boolean climbing,boolean opposed,
                             Vec3 course,Vec3 relative) {
        if(climbing && Math.abs(relative.y)>2.3) return false;
        if(!climbing && Math.abs(relative.y)>1) return false;
        var dir=course.multiply(1,0,1).normalize();
        double ahead=relative.dot(dir);
        if(ahead<.02 || ahead>(climbing?1.9:1.25)) return false;
        if(relative.horizontalDistanceSqr()-ahead*ahead>.62*.62) return false;
        // The rear bot queues. In opposing traffic the lower id has right of way.
        return !opposed || self>other;
    }

    static final class Route {
        private Vec3 previous;
        private int sample,blocked,failures;
        private double closest;

        void begin(int now,Vec3 pos,Vec3 goal) {
            sample=now;
            previous=pos;
            closest=pos.distanceTo(goal);
            blocked=failures=0;
        }

        int failures() {return failures;}

        boolean stalled(int now,Vec3 pos,Vec3 goal) {
            if(now-sample<20) return false;
            sample=now;
            double remaining=pos.distanceTo(goal);
            if(remaining<closest-.8) {
                closest=remaining;
                failures=0;
            }
            blocked=previous.distanceToSqr(pos)<.64?blocked+1:0;
            previous=pos;
            if(blocked<2) return false;
            blocked=0;
            failures++;
            return true;
        }
    }
}
