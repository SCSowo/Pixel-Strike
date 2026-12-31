package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.client.RadarView;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One-way player platforms. Never attach riders or move the support player. */
public final class TeamStack {
    private TeamStack() {}

    // Covers the missing 0.25 of a vanilla jump onto a crouching player, or
    // the 0.30 change in head height when the lower player stands up.
    private static final double STEP=0.301;
    private static final double CONTACT=0.001;

    static boolean active() {
        return !RoundDemo.soloMode() && RoundDemo.botPlay();
    }

    private static boolean eligible(Player p) {
        if(p.level().isClientSide) {
            // RemotePlayer has noPhysics even in survival. Use the synced roster instead.
            if(!RadarView.stackPlayer(p)) return false;
        } else if(!(p instanceof ServerPlayer sp) || !active() || !RoundDemo.participant(sp)
                || RoundDemo.eliminated(sp) || sp.noPhysics) return false;
        return p.isAlive() && !p.isRemoved() && !p.isSpectator() && !p.isCreative()
                && !p.getAbilities().flying && !p.isPassenger() && !p.isVehicle()
                && (p.getPose()==Pose.STANDING || p.getPose()==Pose.CROUCHING);
    }

    private static boolean supports(Player upper,Player base) {
        try(var binding=Rooms.bind(upper)) {
            if(upper==base || upper.level()!=base.level() || !eligible(upper) || !eligible(base)) return false;
            if(upper instanceof ServerPlayer sp && !RoundDemo.livingAlly(sp,base.getUUID())) return false;
            // Require a real block under the base, not a client onGround bit or another player.
            var b=base.getBoundingBox();
            var feet=new AABB(b.minX,b.minY-CONTACT,b.minZ,b.maxX,b.minY,b.maxZ);
            return base.level().getBlockCollisions(base,feet).iterator().hasNext();
        }
    }

    public static boolean collide(Player upper,Player base) {
        return upper.getBoundingBox().minY>=base.getBoundingBox().maxY && supports(upper,base);
    }

    public static boolean suppressPush(Player a,Player b) {
        Player upper=a.getY()>b.getY()?a:b, base=upper==a?b:a;
        return climbing(upper.getBoundingBox(),base.getBoundingBox(),base.getPose()==Pose.CROUCHING)
                && supports(upper,base);
    }

    static boolean climbing(AABB upper,AABB base,boolean crouched) {
        return upper.minY>base.minY+CONTACT && (crouched || upper.minY>=base.maxY-STEP);
    }

    static double step(AABB upper,AABB base) {
        double rise=base.maxY-upper.minY;
        return rise>0 && rise<=STEP && upper.intersects(base) ? rise : 0;
    }

    // Run before vanilla resolves the move, so walls, ceilings and step collisions still apply.
    public static Vec3 assist(Player upper,Vec3 motion) {
        try(var binding=Rooms.bind(upper)) {
            if(motion.y>=0 || !eligible(upper)) return motion;
            var box=upper.getBoundingBox();
            double rise=0;
            for(var base:upper.level().players()) {
                double dy=step(box,base.getBoundingBox());
                if(dy>rise && supports(upper,base)
                        && upper.level().noCollision(upper,box.expandTowards(0,dy,0))) rise=dy;
            }
            return rise==0 ? motion : new Vec3(motion.x,rise,motion.z);
        }
    }

    static boolean touching(AABB upper,AABB base) {
        return Math.abs(upper.minY-base.maxY)<=CONTACT && upper.minX<base.maxX && upper.maxX>base.minX
                && upper.minZ<base.maxZ && upper.maxZ>base.minZ;
    }

    public static boolean onHead(Player upper) {
        return onHead(upper,upper.getBoundingBox());
    }

    static boolean onHead(Player upper,AABB box) {
        try(var binding=Rooms.bind(upper)) {
            if(!eligible(upper)) return false;
            for(var base:upper.level().players())
                if(touching(box,base.getBoundingBox()) && supports(upper,base)) return true;
            return false;
        }
    }
}
