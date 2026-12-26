package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A short one-way platform shared only by two bots holding the same site. */
final class BotBoost {
    final Guards.Guard base,top;
    final Vec3 lane;
    private final long start;
    private boolean jumped,standing;

    BotBoost(Guards.Guard base,Guards.Guard top,Vec3 lane) {
        this.base=base;
        this.top=top;
        this.lane=lane;
        start=base.level().getGameTime();
    }

    static boolean gainsSight(double coverDistance,double laneDistance,boolean highVisible) {
        return highVisible && coverDistance>0 && coverDistance<=3.5 && laneDistance>=5;
    }

    static boolean useful(Guards.Guard bot,Vec3 lane) {
        if(lane==null) return false;
        var eye=bot.getEyePosition();
        var target=lane.add(0,1.48,0);
        var cover=bot.level().clip(new ClipContext(eye,target,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,bot));
        return cover.getType()==HitResult.Type.BLOCK && gainsSight(eye.distanceTo(cover.getLocation()),
                eye.distanceTo(target),GuardPosts.visible(bot,bot.position().add(0,1.5,0),target))
                && bot.level().noCollision(bot,bot.getBoundingBox().expandTowards(0,1.5,0));
    }

    static boolean expired(long age,boolean standing) {
        return age<0 || age>=(standing?110:38);
    }

    boolean valid() {
        return RoundDemo.botPlay() && base.isAlive() && top.isAlive() && base.level()==top.level()
                && !expired(base.level().getGameTime()-start,standing)
                && base.onGround() && base.getPose()==Pose.CROUCHING
                && !RoundUtility.burning(base.position()) && !RoundUtility.burning(top.position())
                && !ObjectiveAction.busy(base) && !ObjectiveAction.busy(top)
                && (!standing || raised());
    }

    boolean raised() {
        return TeamStack.touching(top.getBoundingBox(),base.getBoundingBox());
    }

    void approach() {
        if(raised()) {
            standing=true;
            return;
        }
        var toward=base.position().subtract(top.position()).multiply(1,0,1);
        if(!jumped) {
            if(toward.lengthSqr()>1.1) {
                top.getMoveControl().setWantedPosition(base.getX(),base.getY(),base.getZ(),.85);
                return;
            }
            if(!top.onGround() || !top.level().noCollision(top,top.getBoundingBox().expandTowards(0,1.5,0))) return;
            top.getJumpControl().jump();
            jumped=true;
        }
        // Only steer the short jump. Never overwrite a hit or the normal vertical impulse.
        var velocity=top.getDeltaMovement();
        if(velocity.horizontalDistanceSqr()>.12) return;
        var stride=toward.normalize().scale(Math.min(.16,toward.length()*.45));
        top.setDeltaMovement(stride.x,velocity.y,stride.z);
    }

    static double supportedY(AABB upper,AABB lower,double dy) {
        if(dy>=0) return dy;
        if(TeamStack.touching(upper,lower)) return 0;
        double rise=TeamStack.step(upper,lower);
        return rise>0?rise:dy;
    }
}
