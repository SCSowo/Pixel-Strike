package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.Vec3;

/** Horizontal motion in blocks per game tick. No weapon or accuracy decisions live here. */
public enum MovementRules {
    LEGACY(1.10), CURRENT(1.10 * 1.10);

    public final double knife,run,walk,airLimit;
    private final double stopSpeed,airAccel,airWish;
    private static final double FRICTION=.24, ACCELERATION=.36;
    public static final int BUFFER=2;

    // Scale horizontal speeds together to preserve acceleration and stopping times.
    MovementRules(double scale) {
        knife=.300*scale;
        run=.275*scale;
        walk=.120*scale;
        airLimit=.330*scale;
        stopSpeed=.092*scale;
        airAccel=.026*scale;
        airWish=.045*scale;
    }

    // TaCZ already includes weight, attachments and sight/reload changes in movement speed.
    public double limit(boolean light,double attribute,boolean sneaking) {
        double speed=(light?knife:run)*Math.max(0,Math.min(1,attribute/.1));
        return sneaking?Math.min(walk,speed):speed;
    }

    public boolean quiet(boolean sneaking,double speed) {
        return sneaking && speed<=walk+.001;
    }

    public double coast(double speed) {
        return Math.max(0,speed-Math.max(speed,stopSpeed)*FRICTION);
    }

    // Left input is positive, left yaw is negative. Reward smooth, coordinated
    // turns only. The same projection and total speed limits still apply.
    private double strafeGain(double lateral,float yawDelta) {
        double turn=Math.IEEEremainder(yawDelta,360);
        if(this!=CURRENT || lateral*turn>=0) return 1;
        double degrees=Math.abs(turn);
        double weight=Math.min(1,Math.min(degrees/8,(32-degrees)/20));
        return 1+Math.max(0,weight)*Math.abs(lateral);
    }

    public Vec3 step(Vec3 velocity,Vec3 input,float yaw,float yawDelta,double limit,boolean grounded,boolean jumping) {
        double x=velocity.x,z=velocity.z;
        double speed=Math.hypot(x,z);
        // Rounding after capping a diagonal must not trigger knockback drag.
        boolean excess=speed>airLimit+1e-9;
        boolean ground=grounded && !jumping;
        if(ground && speed>0) {
            double retained=coast(speed)/speed;
            x*=retained;
            z*=retained;
        } else if(jumping) {
            x*=.97;
            z*=.97;
        } else if(excess) {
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
            double gain=!launch && limit>walk && speed>0 && !excess?strafeGain(input.x/length,yawDelta):1;
            double wish=launch?limit:Math.min(airWish*gain,limit);
            double push=Math.min(launch?limit*ACCELERATION:airAccel*gain,Math.max(0,wish-projection));
            double before=Math.hypot(x,z);
            x+=push*dx;
            z+=push*dz;
            // A shove can already exceed the input cap. Only limit new acceleration.
            double ceiling=Math.max(before,ground?limit:airLimit);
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
