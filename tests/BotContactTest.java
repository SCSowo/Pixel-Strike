package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BotContactTest {
    private static void jumpPeek() {
        var jump=new BotContact.JumpPeek();
        var at=Vec3.ZERO;
        var step=new Vec3(.15,0,0);
        var goal=step.scale(20);
        assert !jump.fresh(0);
        jump.cue(1,true);
        jump.start(1,at);
        jump.cue(2,false); // A footstep replaced the earlier shot.
        assert !jump.fresh(2) && jump.stride(2,step,goal)==null;
        jump.cue(3,true);
        assert jump.fresh(26) && !jump.fresh(27);
        jump.start(26,at);
        assert jump.stride(27,step,goal)==null;
        jump.cue(30,true);
        jump.start(30,at);
        assert jump.stride(31,at,goal)==null;
        assert jump.stride(32,step,goal).equals(step);
        assert jump.stride(33,step.scale(2),goal)==null; // Only one launch.
        jump.start(34,at);
        assert jump.stride(35,step.reverse(),goal)==null;
        jump.start(36,at);
        assert jump.stride(38,step,goal)==null; // Path was interrupted.
        jump.start(39,at);
        for(int i=40;i<=47;i++) assert jump.stride(i,at,goal)==null;
        assert jump.stride(48,step,goal)==null;

        var body=new AABB(-.3,0,-.3,.3,1.8,.3);
        var eye=new Vec3(0,1.62,0);
        var target=new Vec3(0,1.48,10);
        var wall=new AABB(-2,0,2,2,2,3);
        var ceiling=new AABB(.5,2.8,-1,2,3,1);
        assert BotContact.JumpPeek.gainsSight(eye,target,step,body,b->true,(a,b)->wall.clip(a,b).isEmpty());
        assert !BotContact.JumpPeek.gainsSight(eye,target,step,body,b->true,(a,b)->true);
        assert !BotContact.JumpPeek.gainsSight(eye,target,step,body,b->true,(a,b)->false);
        assert !BotContact.JumpPeek.gainsSight(eye,target,step,body,b->true,(a,b)->a.x>.2);
        assert !BotContact.JumpPeek.gainsSight(eye,target,step,body,b->!b.intersects(ceiling),
                (a,b)->wall.clip(a,b).isEmpty());
    }

    public static void main(String[] args) {
        jumpPeek();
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
