package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BotContactTest {
    public static void main(String[] args) {
        var eye=new Vec3(0,1.62,0);
        var foe=eye.add(0,0,9);
        var box=new AABB(-.3,0,8.7,.3,1.8,9.3);
        var chest=BotContact.aim(eye,foe,box,false,v->true);
        assert chest.y<foe.y && box.contains(chest);
        assert BotContact.aim(eye,foe,box,true,v->true).equals(foe);
        var lowWall=new AABB(-2,0,7,2,1.45,8);
        assert BotContact.aim(eye,foe,box,false,v->lowWall.clip(eye,v).isEmpty()).equals(foe);
        var shoulder=BotContact.aim(eye,foe,box,false,v->v.x>.12);
        assert box.contains(shoulder) && shoulder.x>.12;
        assert BotContact.aim(eye,foe,box,false,v->false)==null;
        assert BotContact.crosses(eye,foe,box.move(0,0,-3));
        assert BotContact.crosses(eye,foe,box.move(0,0,-9));
        assert !BotContact.crosses(eye,foe,box.move(0,0,2));
        assert !BotContact.crosses(eye,foe,box.move(2,0,-3));

        assert BotContact.hearing(18,0,false)==18;
        for(int range:new int[]{10,16,18,52}) {
            assert BotContact.hearing(range,1,false)<range;
            assert BotContact.hearing(range,2,false)<BotContact.hearing(range,1,false);
            assert BotContact.hearing(range,1,true)<BotContact.hearing(range,1,false);
        }
        assert BotContact.hearing(52,2,true)>BotContact.hearing(18,1,false);
        assert BotContact.pressure(1,1,3,2,false)>BotContact.pressure(-1,1,3,2,false);
        assert BotContact.pressure(1,.25f,2,4,false)<0;
        assert BotContact.pressure(0,1,2,2,true)>0;

        var route=new BotContact.Route();
        var goal=new Vec3(9,0,0);
        route.begin(0,Vec3.ZERO,goal);
        assert !route.stalled(20,Vec3.ZERO,goal) && route.stalled(40,Vec3.ZERO,goal);
        assert route.failures()==1;
        assert !route.stalled(60,new Vec3(1,0,0),goal) && route.failures()==0;
        assert !route.stalled(80,new Vec3(1,0,0),goal) && route.stalled(100,new Vec3(1,0,0),goal);
        route.begin(101,Vec3.ZERO,foe);
        assert route.failures()==0 && !route.stalled(120,Vec3.ZERO,foe);
        var next=new Vec3(1,0,0);
        assert BotContact.yieldLane(1,2,false,false,next,next);
        assert !BotContact.yieldLane(1,2,false,true,next,next);
        assert BotContact.yieldLane(2,1,false,true,next,next);
        assert !BotContact.yieldLane(1,2,false,false,next,next.scale(-1));
        assert !BotContact.yieldLane(1,2,false,false,next,next.add(0,0,1));
        assert BotContact.yieldLane(1,2,true,false,next,next.add(0,1.75,0));
        assert !BotContact.yieldLane(1,2,false,false,next,next.add(0,1.75,0));
        System.out.println("Bot exposure, friendly fire, perception, route and queue rules passed");
    }
}
