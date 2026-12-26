package io.github.scsowo.pixelstrike.demo;
import static io.github.scsowo.pixelstrike.demo.RoundClock.Phase.*;
import static io.github.scsowo.pixelstrike.demo.RoundClock.Outcome.*;

public class RoundDemoTest {
    static RoundClock live() {
        var r=new RoundClock();
        r.begin();
        for(int i=0;i<RoundClock.PREP-1;i++) r.tick(false,1,1);
        assert r.phase==READY;
        r.tick(false,1,1);
        assert r.phase==LIVE && r.remaining==2300;
        return r;
    }
    static void score(RoundClock clock,boolean t) {
        clock.begin();
        for(int i=0;i<RoundClock.PREP;i++)clock.tick(false,1,1);
        clock.decide(t ? CT_OUT : T_OUT);
        assert !clock.switchSides();
        boolean half=clock.ctScore+clock.tScore==12;
        assert clock.halftime(false)==half && !clock.halftime(true);
        assert clock.combat(false)==(!half && !clock.finished());
        assert clock.pickupWindow(false,true)==(!half && !clock.finished());
        assert !clock.pickupWindow(false,false);
        assert clock.plantWindow(false)==(t && !half && !clock.finished());
        int wins=clock.tScore+clock.ctScore;
        clock.decide(EXPLODED);
        assert clock.tScore+clock.ctScore==wins;
        assert clock.result==(t?CT_OUT:T_OUT);
        clock.plant();
        assert clock.phase==RESULT && wins==clock.tScore+clock.ctScore;
        for(int i=0;i<RoundClock.END;i++)clock.tick(false,1,1);
        assert !clock.combat(false);
        assert !clock.pickupWindow(false,true);
        assert !clock.plantWindow(false);
    }
    static void match() {
        var c=new RoundClock();
        for(int i=0;i<12;i++) {
            score(c,i<9);
            if(i<11) assert !c.switchSides();
        }
        assert c.switchSides() && c.tScore==3 && c.ctScore==9;
        assert !c.switchSides();
        for(int i=0;i<12;i++) {
            score(c,i<9);
            assert !c.switchSides() && !c.finished();
        }
        assert c.decider();
        score(c,true);
        assert c.finished() && c.tScore==13 && c.ctScore==12;
        c.begin();
        c.decide(T_OUT);
        assert c.phase==RESULT && c.ctScore==12;
        var sweep=new RoundClock();
        for(int i=0;i<12;i++) score(sweep,true);
        assert sweep.switchSides();
        score(sweep,false);
        assert sweep.finished() && sweep.ctScore==13 && sweep.tScore==0;
    }
    public static void main(String[] args) {
        match();
        for(var reason:RoundClock.Outcome.values()) {
            var round=live();
            round.decide(reason);
            assert round.won(true,false)==(reason==DEFUSED || reason==EXPLODED);
            assert round.won(false,true)==(reason==EXPLODED || reason==CT_OUT);
            assert round.won(false,false)==(reason==DEFUSED || reason==TIME || reason==T_OUT);
        }
        assert ObjectiveTime.display(115).equals("1:55");
        assert ObjectiveTime.display(60).equals("1:00");
        assert ObjectiveTime.display(9).equals("0:09");
        int shown=40;
        for(int ticks=800;ticks>0;ticks--) {
            if(ticks%10==0) shown=ObjectiveTime.seconds(ticks);
            assert shown==ObjectiveTime.seconds(ticks) && shown==1+(ticks-1)/20;
        }
        assert ObjectiveTime.seconds(0)==0;
        assert !ObjectiveTime.pulse(0) && !ObjectiveTime.pulse(-1);
        assert !ObjectiveTime.urgent(201) && ObjectiveTime.urgent(200) && ObjectiveTime.pulse(200);
        assert !ObjectiveTime.urgent(0);
        int previous=800;
        for(int left=799;left>0;left--) if(ObjectiveTime.pulse(left)) {
            assert previous-left==ObjectiveTime.interval(previous);
            previous=left;
        }
        assert previous==ObjectiveTime.FINAL_TICKS && previous==30;
        assert ObjectiveTime.pulse(33) && ObjectiveTime.pulse(30);
        for(int left=29;left>=0;left--) assert !ObjectiveTime.pulse(left);
        assert ObjectiveTime.interval(481)==20 && ObjectiveTime.interval(480)==15;
        assert ObjectiveTime.interval(300)==10 && ObjectiveTime.interval(200)==8;
        assert ObjectiveTime.interval(100)==5 && ObjectiveTime.interval(60)==3;
        assert HoldClock.time(8375).equals("00:08.375");
        assert HoldClock.time(1).equals("00:00.001");
        assert HoldClock.time(10000).equals("00:10.000");
        var h=new HoldClock();
        h.start(true);
        assert h.duration()==100;
        for(int i=0;i<99;i++){h.heartbeat(); assert !h.tick(true);}
        assert h.tick(true) && !h.active();
        h.start(true);
        h.tick(true);
        h.release();
        h.start(false);
        assert h.progress()==0 && h.duration()==200;
        h.start();
        for(int i=0;i<199;i++) {
            if(i%3==0)h.heartbeat();
            assert !h.tick(true);
        }
        assert h.tick(true) && !h.active();
        h.start();
        for(int i=0;i<100;i++){ h.heartbeat(); assert !h.tick(true); }
        h.release();
        h.heartbeat();
        assert !h.active() && h.progress()==0;
        h.start();
        assert !h.tick(false) && !h.active();
        h.start();
        for(int i=0;i<13;i++) assert !h.tick(true);
        assert !h.active();
        var r=live();
        r.plant();
        r.tick(false,0,1);
        assert r.phase==PLANTED;
        r.decide(DEFUSED);
        r.decide(EXPLODED);
        assert r.ctScore==1 && r.tScore==0 && r.result==DEFUSED;
        for(int i=0;i<160;i++)r.tick(false,1,1);
        assert r.remaining==0;
        r.begin();
        assert r.ctScore==1 && r.phase==READY;
        r=live();
        r.tick(false,0,1);
        assert r.result==T_OUT && r.ctScore==1;
        r=live();
        r.plant();
        r.tick(false,1,0);
        assert r.result==CT_OUT && r.tScore==1;
        r=live();
        for(int i=0;i<2300;i++) r.tick(true,0,0);
        assert r.result==TIME && r.ctScore==1;
        r=live(); r.plant(); r.decide(EXPLODED);
        assert r.tScore==1 && r.phase==RESULT;
        System.out.println("Round and hold tests passed");
    }
}
