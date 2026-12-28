package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.Vec3;

/** Horizontal motion in blocks per game tick. No weapon or accuracy decisions live here. */
public final class MovementRules {
    private MovementRules() {}

    // Scale horizontal speeds together to preserve acceleration and stopping times.
    private static final double SPEED=1.10;
    public static final double KNIFE=.300*SPEED, RUN=.275*SPEED, WALK=.120*SPEED, AIR_LIMIT=.330*SPEED;
    private static final double FRICTION=.24, STOP_SPEED=.092*SPEED, ACCELERATION=.36;
    private static final double AIR_ACCEL=.026*SPEED, AIR_WISH=.045*SPEED;
    public static final int BUFFER=2;

    // TaCZ already includes weight, attachments and sight/reload changes in movement speed.
    public static double limit(boolean knife,double attribute,boolean sneaking) {
        double speed=(knife?KNIFE:RUN)*Math.max(0,Math.min(1,attribute/.1));
        return sneaking?Math.min(WALK,speed):speed;
    }

    public static boolean quiet(boolean sneaking,double speed) {
        return sneaking && speed<=WALK+.001;
    }

    public static double coast(double speed) {
        return Math.max(0,speed-Math.max(speed,STOP_SPEED)*FRICTION);
    }

    public static Vec3 step(Vec3 velocity,Vec3 input,float yaw,double limit,boolean grounded,boolean jumping) {
        double x=velocity.x,z=velocity.z;
        double speed=Math.hypot(x,z);
        boolean ground=grounded && !jumping;
        if(ground && speed>0) {
            double retained=coast(speed)/speed;
            x*=retained;
            z*=retained;
        } else if(jumping) {
            x*=.97;
            z*=.97;
        } else if(speed>AIR_LIMIT) {
            // Keep vanilla air resistance on excess velocity from knockback.
            x*=.91;
            z*=.91;
        }

        double length=Math.hypot(input.x,input.z);
        if(length>1e-6 && limit>0) {
            double angle=Math.toRadians(yaw);
            double cos=Math.cos(angle),sin=Math.sin(angle);
            double dx=(input.x*cos-input.z*sin)/length;
            double dz=(input.z*cos+input.x*sin)/length;
            // Project onto the wish direction. Turning in the air can redirect momentum,
            // but holding forward must not keep adding speed to an existing jump.
            double projection=dx*x+dz*z;
            boolean launch=ground || jumping;
            double wish=launch?limit:Math.min(AIR_WISH,limit);
            double push=Math.min(launch?limit*ACCELERATION:AIR_ACCEL,Math.max(0,wish-projection));
            double before=Math.hypot(x,z);
            x+=push*dx;
            z+=push*dz;
            // A shove can already exceed the input cap. Only limit new acceleration.
            double ceiling=Math.max(before,ground?limit:AIR_LIMIT);
            double after=Math.hypot(x,z);
            if(after>ceiling) {
                x*=ceiling/after;
                z*=ceiling/after;
            }
        }
        return new Vec3(x,velocity.y,z);
    }

    /** One physical press buys one takeoff, including a short pre-landing window. */
    public static final class Jump {
        private boolean held=true,restoring;
        private int pending;

        public boolean buffered() {return pending>0;}

        public void reset() {
            held=true; // A release must be observed after entering play, a menu or a pause.
            restoring=true;
            pending=0;
        }

        public boolean sample(boolean down,boolean supported) {
            // Minecraft clears mappings once when the GUI closes, then polls held keys.
            // That synthetic "up" is not a physical release.
            if(restoring) {
                restoring=false;
                return false;
            }
            if(down && !held) pending=BUFFER+1;
            held=down;
            if(pending==0) return false;
            pending--;
            if(!supported) return false;
            pending=0;
            return true;
        }
    }
}
