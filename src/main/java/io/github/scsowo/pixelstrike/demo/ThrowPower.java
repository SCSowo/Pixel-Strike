package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.Vec3;

/** The client chooses a grip. Only the server supplies aim and movement. */
public enum ThrowPower {
    LOW(0), MEDIUM(.5), HIGH(1);

    public final double strength;

    ThrowPower(double strength) { this.strength=strength; }

    Vec3 velocity(Vec3 look,Vec3 movement) {
        // Ignore teleports and limit the extra speed from batched movement packets.
        if(movement.lengthSqr()>1) movement=Vec3.ZERO;
        double scale=.36/Math.max(.36,movement.horizontalDistance());
        return look.scale(.52+.74*strength).add(0,.04+.08*strength,0)
                .add(movement.x*scale,Math.max(-.42,Math.min(.42,movement.y)),movement.z*scale);
    }
}
