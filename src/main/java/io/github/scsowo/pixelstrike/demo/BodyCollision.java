package io.github.scsowo.pixelstrike.demo;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** Clip only as far as the next hit already resolved by TaCZ. */
public final class BodyCollision {
    public record Contact(Ragdoll body,BodyPose.Part part,Vec3 point) {
        public UUID id() {return RoundBodies.owner(body);}
        public float retention() {
            return part==BodyPose.Part.TORSO || part==BodyPose.Part.HEAD?.55f:.78f;
        }
    }
    private BodyCollision() {}

    static Contact first(Collection<Ragdoll> bodies,Set<UUID> passed,Vec3 start,Vec3 end) {
        double nearest=start.distanceToSqr(end);
        Contact result=null;
        for(var body:bodies) {
            if(passed!=null && passed.contains(RoundBodies.owner(body))) continue;
            var bounds=body.bounds().inflate(.35);
            if(!bounds.contains(start) && bounds.clip(start,end).isEmpty()) continue;
            for(var box:BodyPose.boxes(body.pose())) {
                var hit=box.clip(start,end);
                if(hit==null || start.distanceToSqr(hit)>=nearest) continue;
                nearest=start.distanceToSqr(hit);
                result=new Contact(body,box.part(),hit);
            }
        }
        return result;
    }

    public static Contact strike(Projectile shot,Set<UUID> passed,Vec3 start,Vec3 end,float energy) {
        if(!(shot.level() instanceof ServerLevel level) || !RoundDemo.running() || RoundDemo.paused()) return null;
        var bodies=RoundBodies.active(level);
        if(bodies.isEmpty()) return null;
        var owner=shot.getOwner();
        if(owner instanceof ServerPlayer p?!RoundDemo.participant(p):Guards.id(owner)==null) return null;
        var hit=first(bodies,passed,start,end);
        if(hit==null) return null;
        var motion=shot.getDeltaMovement();
        double force=Math.min(.23,motion.length()*.018)*energy;
        hit.body.impulse(hit.point,motion.normalize().scale(force));
        RoundUtility.impact(shot,hit.point);
        return hit;
    }
}
