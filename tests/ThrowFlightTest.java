package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.*;
import static io.github.scsowo.pixelstrike.demo.UtilityItem.Kind.*;
import static io.github.scsowo.pixelstrike.demo.ThrowFlight.State.*;

public class ThrowFlightTest {
    static BlockHitResult clear(Vec3 a,Vec3 b) {
        return BlockHitResult.miss(b,Direction.UP,BlockPos.containing(b));
    }
    static BlockHitResult floor(Vec3 a,Vec3 b) {
        return new BlockHitResult(Vec3.ZERO,Direction.UP,BlockPos.ZERO,false);
    }
    public static void main(String[] args) {
        var aim=new Vec3(0,0,1);
        for(var kind:UtilityItem.Kind.values()) for(var power:ThrowPower.values()) {
            var v=power.velocity(aim,Vec3.ZERO);
            var f=new ThrowFlight(kind,Vec3.ZERO,v,ThrowFlightTest::clear,p->true,p->false);
            var prediction=f.predictedEnd();
            assert f.age==0 && f.position().equals(Vec3.ZERO) && f.velocity.equals(v);
            assert f.advance()==FLYING && f.position().equals(v);
            assert f.velocity.equals(v.scale(.985).add(0,-.05,0));
            assert !f.impact() && f.normal().equals(Vec3.ZERO);
            for(int i=1;i<kind.fuse-1;i++) assert f.advance()==FLYING;
            assert f.advance()==DETONATE && f.age==kind.fuse;
            assert f.position().equals(prediction);
        }
        var down=new Vec3(0,-1,0);
        var he=new ThrowFlight(HE,aim,down,ThrowFlightTest::floor,p->true,p->false);
        assert he.advance()==FLYING && he.impact() && he.velocity.y>0;
        assert he.position().equals(new Vec3(0,.04,0));
        assert he.normal().equals(new Vec3(0,1,0));
        var fire=new ThrowFlight(FIRE,aim,down,ThrowFlightTest::floor,p->true,p->false);
        assert fire.advance()==DETONATE;
        var skips=new ThrowFlight(SMOKE,new Vec3(0,1,0),new Vec3(.8,-.6,0),(a,b)->
                b.y>0?clear(a,b):new BlockHitResult(a.lerp(b,a.y/(a.y-b.y)),Direction.UP,BlockPos.ZERO,false),
                p->true,p->false);
        var landing=skips.predictedEnd();
        int hits=0;
        while(skips.advance()==FLYING) if(skips.impact()) hits++;
        assert hits>=3 && skips.age<SMOKE.fuse && skips.position().equals(landing) && skips.position().y<.05;
        var slow=new ThrowFlight(SMOKE,aim,down.scale(.1),ThrowFlightTest::floor,p->true,p->false);
        assert slow.advance()==DETONATE && !slow.impact();
        var smoke=new ThrowFlight(SMOKE,Vec3.ZERO,aim,ThrowFlightTest::clear,p->true,p->p.z>1.5);
        assert smoke.advance()==FLYING && smoke.advance()==DETONATE;
        var edge=new ThrowFlight(SMOKE,Vec3.ZERO,aim,ThrowFlightTest::clear,p->p.getZ()<1,p->false);
        assert edge.advance()==DETONATE && edge.position().z<1 && edge.position().z>.99;
        var wall=new ThrowFlight(SMOKE,Vec3.ZERO,aim,(a,b)->
                new BlockHitResult(aim.scale(.75),Direction.NORTH,BlockPos.ZERO,false),p->p.getZ()<1,p->false);
        assert wall.advance()==FLYING && wall.impact() && wall.velocity.z<0;
        var bank=new ThrowFlight(FLASH,Vec3.ZERO,aim,(a,b)->b.z>2
                ?new BlockHitResult(a.lerp(b,(2-a.z)/(b.z-a.z)),Direction.NORTH,BlockPos.ZERO,false)
                :clear(a,b),p->true,p->false);
        var plan=bank.preview();
        assert plan.banked() && plan.ticks()==FLASH.fuse;
        assert bank.age==0 && bank.position().equals(Vec3.ZERO);
        for(int i=0;i<FLASH.fuse-5;i++) assert bank.advance()==FLYING;
        assert bank.position().equals(plan.approach());
        var incoming=bank.preview();
        assert incoming.ticks()==5 && incoming.end().equals(plan.end());
        assert bank.age==FLASH.fuse-5;
        while(bank.advance()==FLYING) {}
        assert bank.position().equals(incoming.end());
        assert wall.normal().equals(new Vec3(0,0,-1));
        var lost=new ThrowFlight(FLASH,Vec3.ZERO,aim,ThrowFlightTest::clear,p->p.getZ()<1,p->false);
        assert lost.predictedEnd()==null && lost.age==0;
        assert lost.advance()==LOST && lost.position().equals(Vec3.ZERO);
        System.out.println("Grenade flight tests passed");
    }
}
