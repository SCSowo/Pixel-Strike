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
        int total=clock.ctScore+clock.tScore;
        boolean half=total==12 || total==27;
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
        assert c.overtime() && c.switched() && !c.matchPoint();
        for(int i=0;i<3;i++) {
            assert c.lastBeforeSwap()==(i==2);
            score(c,true);
            assert !c.finished();
        }
        assert c.matchPoint() && c.switchSides();
        assert !c.switchSides() && !c.switched() && c.ctScore==15 && c.tScore==12;
        score(c,false);
        assert c.finished() && !c.draw() && c.tScore==12 && c.ctScore==16;
        c.begin();
        c.decide(T_OUT);
        assert c.phase==RESULT && c.ctScore==16;
        var sweep=new RoundClock();
        for(int i=0;i<12;i++) score(sweep,true);
        assert sweep.switchSides();
        score(sweep,false);
        assert sweep.finished() && sweep.ctScore==13 && sweep.tScore==0;
    }
    static void overtime() {
        assert RoundClock.finished(13,11) && !RoundClock.finished(13,12);
        assert RoundClock.finished(11,13) && !RoundClock.finished(12,13);
        // Enumerate each six-round sequence by team, not by its current side.
        for(int sequence=0;sequence<64;sequence++) {
            var c=new RoundClock();
            for(int n=1;n<=24;n++) {
                assert c.switched()==RoundClock.swappedForRound(n);
                score(c,n%2==0);
                assert c.switchSides()==(n==12);
            }
            int a=12,b=12;
            for(int i=0;i<6 && !c.finished();i++) {
                assert c.overtime() && c.target()==16;
                assert c.switched()==(i<3) && c.switched()==RoundClock.swappedForRound(25+i);
                boolean winA=(sequence&(1<<i))!=0;
                score(c,winA!=c.switched());
                if(winA) a++; else b++;
                assert c.switchSides()==(i==2);
                assert (c.switched()?c.ctScore:c.tScore)==a;
                assert (c.switched()?c.tScore:c.ctScore)==b;
                assert c.draw()==(a==15 && b==15);
                assert c.finished()==(a==16 || b==16 || a+b==30);
            }
            assert c.finished() && !c.surrender(true);
            assert c.tScore+c.ctScore<=RoundClock.MAX_ROUNDS;
            c.begin();
            assert c.phase==RESULT;
        }
        var solo=new RoundClock(true);
        solo.tScore=solo.ctScore=12;
        solo.begin();
        solo.phase=LIVE;
        solo.decide(DEFUSED);
        assert !solo.overtime() && !solo.draw() && solo.finished() && !solo.switchSides();
    }
    static void fuse() {
        assert !ObjectiveTime.pulse(0) && !ObjectiveTime.pulse(-1);
        assert ObjectiveTime.FINAL_TICKS==40 && ObjectiveTime.ALARM_TICKS==20;
        assert ObjectiveTime.pulse(800) && ObjectiveTime.pulse(780) && ObjectiveTime.pulse(761);
        assert ObjectiveTime.pulse(246) && !ObjectiveTime.urgent(246);
        assert ObjectiveTime.pulse(239) && ObjectiveTime.urgent(239);
        assert ObjectiveTime.pulse(42) && ObjectiveTime.urgent(42);
        assert !ObjectiveTime.urgent(40) && !ObjectiveTime.urgent(0);
        int regularBeeps=0,shortBeeps=0,previous=0;
        for(int left=6000;left>40;left--) {
            boolean cue=ObjectiveTime.pulse(left);
            if(left>800) assert cue==(left%20==0);
            // A peak starts at the exact cue, then decays between frames without an early flash.
            float now=ObjectiveTime.flash(left);
            assert (now>ObjectiveTime.flash(left+.25f))==cue : left;
            assert now>ObjectiveTime.flash(left-.25f) : left;
            if(!cue) continue;
            if(previous>0) assert previous-left>=3 && previous-left<=20;
            previous=left;
            if(left<=800) {
                if(ObjectiveTime.urgent(left)) shortBeeps++;
                else regularBeeps++;
            }
        }
        assert regularBeeps==45 && shortBeeps==44 && previous==42;
        for(int left=40;left>0;left--)
            assert ObjectiveTime.pulse(left)==(left==40 || left==20);
        assert ObjectiveTime.flash(40)>ObjectiveTime.flash(39.5f);
        assert ObjectiveTime.flash(21)>ObjectiveTime.flash(30);
        assert ObjectiveTime.flash(20)>ObjectiveTime.flash(15);
        assert ObjectiveTime.flash(10)>ObjectiveTime.flash(5);
        assert ObjectiveTime.flash(0)==0;
    }
    public static void main(String[] args) {
        match();
        overtime();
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
        fuse();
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
