package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.Vec3;
import static io.github.scsowo.pixelstrike.demo.BotTactics.*;
import static io.github.scsowo.pixelstrike.demo.BotTactics.Side.*;

public class BotTacticsTest {
    private static BotTactics repeated() {
        var plan=new BotTactics();
        plan.plant(A);
        assert plan.defend(5,0,true,false,0,true)==NONE;
        plan.plant(A);
        return plan;
    }
    public static void main(String[] args) {
        for(int roll=0;roll<100;roll++) {
            var eco=new BotTactics();
            assert eco.defend(5,3,true,false,roll,true)==(roll<40?B:NONE);
            assert repeated().defend(5,3,true,false,roll,true)==(roll<70?A:NONE);
            assert repeated().defend(5,2,true,false,roll,true)==(roll<25?A:NONE);
            assert new BotTactics().defend(5,2,true,false,roll,false)==NONE;
        }
        assert wing(Route.DEFAULT,0)!=wing(Route.DEFAULT,2);
        assert wing(Route.SPLIT,0)!=wing(Route.SPLIT,1);
        assert select(Style.FAST,5,true,12)==Route.DIRECT;
        assert select(Style.CONTROL,5,true,92)==Route.DEFAULT;
        assert select(Style.CONTROL,2,true,92)==Route.DIRECT;
        var posts=new BotPosts();
        for(int i=0;i<10;i++) posts.record(Vec3.ZERO,3);
        assert posts.bonus(Vec3.ZERO)==6;
        posts.decay();
        assert posts.bonus(Vec3.ZERO)==5;
        posts.record(Vec3.ZERO,-3);
        assert posts.bonus(Vec3.ZERO)==2 && posts.bonus(new Vec3(0,3,0))==0;
        for(int i=1;i<=128;i++) posts.record(new Vec3(i,0,0),-3);
        assert posts.bonus(Vec3.ZERO)==0;
        var plan=repeated();
        assert plan.defend(5,4,true,false,0,true)==A;
        plan.plant(A);
        assert plan.defend(5,4,true,false,0,true)==NONE;
        plan.reset();
        assert plan.defend(5,0,true,false,0,true)==NONE;
        assert repeated().defend(3,3,true,false,0,false)==NONE;
        assert repeated().defend(5,5,false,false,0,false)==NONE;
        assert repeated().defend(5,5,true,true,0,false)==NONE;
        assert anchors(5)==1 && anchors(10)==2;
        assert attack(2,true,20)==Route.DIRECT && attack(5,false,20)==Route.DIRECT;
        assert attack(5,true,10)==Route.SPLIT && attack(5,true,30)==Route.FAKE;
        assert attack(5,true,50)==Route.LURK && attack(5,true,75)==Route.DEFAULT;
        for(var route:Route.values()) assert deadline(route)<RoundClock.PLAY/4;
        assert canAssist(144,0,false,false,false);
        assert !canAssist(145,0,false,false,false);
        assert !canAssist(9,0,true,false,false) && !canAssist(4,1,false,false,false);
        assert !canAssist(9,0,false,true,false) && !canAssist(4,0,false,false,true);
        var a=shoulder(Vec3.ZERO,new Vec3(10,0,0),1);
        var b=shoulder(Vec3.ZERO,new Vec3(10,0,0),-1);
        assert a.x==b.x && a.z==-b.z && a.distanceTo(b)==4;
        assert !canFinish(200,false,0,1) && canFinish(201,false,0,1);
        assert !canFinish(100,true,0,1) && canFinish(101,true,0,1);
        assert canFinish(30,true,80,1) && !canFinish(20,true,80,1);
        assert !canFinish(130,true,0,22) && canFinish(150,true,0,22);
        assert save(180,false,6,1,1,0) && !save(180,true,6,1,1,0);
        assert save(260,false,12,1,3,3000) && !save(260,false,12,1,3,1000);
        assert !save(600,false,12,1,5,3000);
    }
}
