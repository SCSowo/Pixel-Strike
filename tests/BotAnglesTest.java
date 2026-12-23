package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.Vec3;

public class BotAnglesTest {
    public static void main(String[] args) {
        var map=new BotAngles();
        var origin=Vec3.ZERO;
        var lane=new Vec3(16,0,0);
        var near=new Vec3(8.5,0,.5);
        var far=new Vec3(14.5,0,.5);
        map.seen(new Vec3(-8,0,0),0);
        map.seen(new Vec3(8,8,0),0);
        assert map.approach(origin,lane)==null;
        map.seen(near,0);
        for(int i=0;i<10;i++) map.seen(far,i);
        assert map.approach(origin,lane).equals(near);
        map.seen(far,61);
        assert map.approach(origin,lane).equals(far);
        map.round(false);
        assert map.approach(origin,lane).equals(far);
        map.round(true);
        assert map.approach(origin,lane)==null;
        map.seen(near,0);
        for(int i=0;i<4;i++) map.round(false);
        assert map.approach(origin,lane)==null;
        for(int i=0;i<=BotAngles.LIMIT;i++) map.seen(near.add(6*i,0,0),i);
        assert map.approach(origin,lane).x>near.x;
        double side=BotAngles.crossfire(lane,new Vec3(0,0,9),origin);
        assert side>BotAngles.crossfire(lane,near,origin);
        assert side>BotAngles.crossfire(lane,lane.scale(-1),origin);
        assert BotAngles.postBonus(true,true,1,side)>BotAngles.postBonus(true,false,1,side);
        assert BotAngles.postBonus(false,true,2,side)==0;
        assert BotAngles.aligned(179,0,-179,0);
        assert !BotAngles.aligned(0,0,90,0) && !BotAngles.aligned(0,0,0,30);
    }
}
