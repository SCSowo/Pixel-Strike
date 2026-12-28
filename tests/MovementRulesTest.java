package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.Vec3;
import static io.github.scsowo.pixelstrike.demo.MovementRules.*;

public final class MovementRulesTest {
    private static final Vec3 FORWARD=new Vec3(0,0,1),LEFT=new Vec3(1,0,0);
    private static Vec3 ground(Vec3 v,Vec3 input) {
        return step(v,input,0,RUN,true,false);
    }

    private static void speed() {
        assert Math.abs(limit(true,.1,false)*20-6.6)<1e-8;
        assert Math.abs(limit(false,.1,false)*20-6.05)<1e-8;
        assert Math.abs(limit(false,.08,false)*20-4.84)<1e-8;
        assert Math.abs(limit(false,.1,true)*20-2.64)<1e-8;
        assert limit(false,0,false)==0;
        assert Math.abs(coast(.05)-(.05-.1012*.24))<1e-8;
        Vec3 v=Vec3.ZERO;
        for(int i=0;i<12;i++) {
            var next=ground(v,FORWARD);
            assert next.z>=v.z && next.z<=RUN+1e-9 && next.x==0;
            if(i==0) assert next.z>0 && next.z<RUN;
            v=next;
        }
        assert Math.abs(v.z-RUN)<1e-8;
        var diagonal=Vec3.ZERO;
        for(int i=0;i<20;i++) diagonal=ground(diagonal,FORWARD.add(LEFT));
        assert Math.abs(diagonal.horizontalDistance()-v.z)<1e-8;
        var side=step(Vec3.ZERO,FORWARD,90,RUN,true,false);
        assert side.x<0 && Math.abs(side.z)<1e-8;
        var reverse=ground(v,FORWARD.reverse());
        var slide=ground(v,Vec3.ZERO);
        assert reverse.z>0 && reverse.z<slide.z && slide.z<v.z;
        for(int i=0;i<10;i++) {
            reverse=ground(reverse,FORWARD.reverse());
            slide=ground(slide,Vec3.ZERO);
        }
        assert slide.horizontalDistance()==0 && reverse.z<0;
        assert limit(true,.1,false)>limit(false,.1,false);
        assert limit(false,.13,false)==RUN && limit(false,.05,false)==RUN*.5;
        assert limit(true,.1,true)==WALK && !quiet(true,RUN) && quiet(true,WALK) && !quiet(false,WALK);
        for(int i=0;i<200;i++) {
            boolean knife=i%2==0;
            v=step(v,FORWARD,0,limit(knife,.1,false),true,false);
            assert v.z<=(knife?KNIFE:RUN)+1e-8;
        }
        var impulse=ground(new Vec3(1.2,.4,0),Vec3.ZERO);
        assert impulse.x>KNIFE && impulse.y==.4;
    }

    private static void air() {
        assert Math.abs(AIR_LIMIT*20-7.26)<1e-8;
        var v=new Vec3(0,.42,KNIFE);
        var launch=step(v,Vec3.ZERO,0,KNIFE,true,true);
        assert launch.z>coast(KNIFE) && launch.z<KNIFE && launch.y==.42;
        var turn=step(launch,LEFT,0,KNIFE,false,false);
        assert Math.abs(turn.x-.0286)<1e-8 && turn.z==launch.z && turn.y==.42;
        var still=step(turn,Vec3.ZERO,0,RUN,false,false);
        assert still.equals(turn);
        for(int i=0;i<2000;i++) {
            v=step(v,LEFT,i*8,KNIFE,i%12==0,i%12==0);
            assert v.horizontalDistance()<=AIR_LIMIT+1e-8;
        }
    }

    private static void jump() {
        var key=new Jump();
        assert !key.sample(true,true); // held through freeze
        assert !key.sample(false,true);
        assert key.sample(true,true);
        for(int t=1;t<=200;t++) assert !key.sample(true,t>=12);
        assert !key.sample(false,false);
        assert !key.sample(true,false);
        assert !key.sample(false,false);
        assert key.sample(false,true); // quick tap two ticks before landing
        assert !key.sample(false,true);
        assert !key.sample(true,false);
        for(int i=0;i<BUFFER;i++) assert !key.sample(true,false);
        assert !key.sample(true,true);
        assert !key.sample(false,true);
        assert !key.sample(true,false);
        key.reset(); // cancel buffered input on menu, death or pause
        assert !key.sample(true,true) && !key.sample(false,true) && key.sample(true,true);
        key.reset();
        assert !key.sample(false,true); // GUI close resets all bindings for one tick
        for(int i=0;i<20;i++) assert !key.sample(true,true);
        assert !key.sample(false,true) && key.sample(true,true);
    }

    private static void server() {
        var g=new MovementGuard();
        assert !g.ready() && g.keys(1,0,10) && g.ready();
        assert !g.accept(10,.28,RUN,true,false);
        assert !g.keys(1,3,10) && !g.keys(2,8,10);
        assert g.keys(2,3,10) && g.accept(10,.25,RUN,true,true);
        assert !g.accept(11,.1,RUN,true,true); // no second jump
        assert g.keys(3,1,11) && g.keys(4,3,11);
        assert !g.accept(20,.1,RUN,true,true); // stale permit
        assert !g.accept(20,.6,RUN,false,false);
        assert !g.accept(20,KNIFE,WALK,true,false);
        assert g.keys(5,1,21);
        for(int i=0;i<5;i++) assert g.accept(21,KNIFE,KNIFE,true,false);
        assert g.accept(21,KNIFE,KNIFE,true,false);
        assert !g.accept(21,KNIFE,KNIFE,true,false);
        assert g.accept(22,KNIFE,KNIFE,true,false);

        var hit=new MovementGuard();
        assert hit.keys(1,0,30);
        hit.impulse(.84,.23,33);
        assert hit.accept(31,.81,KNIFE,true,true);
        assert hit.accept(32,.738,KNIFE,false,false);
        assert hit.accept(33,.672,KNIFE,false,false);
        assert hit.accept(34,.612,KNIFE,false,false);
        assert !hit.accept(35,.7,KNIFE,false,false);
        assert !hit.accept(36,.1,KNIFE,true,true);
        hit.impulse(.84,.23,38);
        assert !hit.accept(42,.81,KNIFE,false,false);

        for(int ping:new int[]{0,50,150}) {
            var lag=new MovementGuard();
            assert lag.allowance(RUN,0,ping)==RUN;
            int ticks=ping/50;
            assert lag.allowance(.15,1,ping)==RUN;
            assert lag.allowance(.15,1+ticks,ping)==RUN;
            assert lag.allowance(.15,3+ticks,ping)==.15;
            assert lag.keys(1,MovementGuard.MOVING,0);
            for(int i=1;i<=90;i++) {
                // Deliver groups of up to four positions in one server tick.
                assert lag.accept((i-1)/(ticks+1)*(ticks+1),RUN,RUN,true,false);
            }
        }
    }

    public static void main(String[] args) {
        speed();
        air();
        jump();
        server();
        System.out.println("Movement rules passed");
    }
}
