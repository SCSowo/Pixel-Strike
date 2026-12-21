package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.Vec3;
import static io.github.scsowo.pixelstrike.demo.ThrowPower.*;

public class ThrowPowerTest {
    public static void main(String[] args) {
        var aim=new Vec3(0,0,1);
        var high=HIGH.velocity(aim,Vec3.ZERO);
        var low=LOW.velocity(aim,Vec3.ZERO);
        var medium=MEDIUM.velocity(aim,Vec3.ZERO);
        assert low.z<medium.z && medium.z<high.z && low.y<medium.y && medium.y<high.y;
        assert Math.abs(high.z-1.26)<1e-6 && Math.abs(low.z-.52)<1e-6;
        assert medium.distanceTo(low.lerp(high,.5))<1e-6;
        for(var power:values()) {
            var base=power.velocity(aim,Vec3.ZERO);
            var jump=new Vec3(.16,.42,.2);
            assert power.velocity(aim,jump).distanceTo(base.add(jump))<1e-6;
            assert power.velocity(aim,new Vec3(0,0,-.22)).z<base.z;
            assert power.velocity(aim,new Vec3(.8,.48,0)).distanceTo(base.add(.36,.42,0))<1e-6;
            assert power.velocity(aim,new Vec3(10,0,0)).equals(base);
        }
        System.out.println("Grenade throw power tests passed");
    }
}
