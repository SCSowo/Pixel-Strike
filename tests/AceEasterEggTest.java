package io.github.scsowo.pixelstrike.demo;

import java.util.UUID;
import java.util.function.IntUnaryOperator;
import static io.github.scsowo.pixelstrike.demo.RoundClock.Outcome.*;
import static io.github.scsowo.pixelstrike.demo.RoundClock.Phase.*;

public class AceEasterEggTest {
    public static void main(String[] args) {
        assert !AceEasterEgg.ace(4,4) && !AceEasterEgg.ace(4,5) && !AceEasterEgg.ace(5,6);
        assert AceEasterEgg.ace(5,5);
        var id=UUID.randomUUID();
        var clock=new RoundClock();
        var egg=new AceEasterEgg();
        IntUnaryOperator never=n->{throw new AssertionError("unexpected draw");};
        clock.phase=LIVE;
        assert !egg.roll(clock,false,id,never);
        clock.plant();
        assert !egg.roll(clock,false,id,never);
        clock.decide(DEFUSED);
        assert !egg.roll(clock,true,id,never);
        assert !egg.roll(clock,false,null,never);
        assert !egg.roll(clock,false,id,n->{assert n==10_000; return 1;});
        assert !egg.roll(clock,false,id,never);
        assert egg.take()==null;
        clock.phase=LIVE;
        clock.decide(CT_OUT);
        assert egg.roll(clock,false,id,n->{assert n==10_000;return 0;});
        assert id.equals(egg.take()) && egg.take()==null;
        assert clock.phase==RESULT && clock.remaining==RoundClock.END && clock.ctScore==1 && clock.tScore==1;
        clock.phase=LIVE;
        clock.decide(T_OUT);
        assert !egg.roll(clock,false,id,never);
        int wins=0;
        for(int i=0;i<10_000;i++) {
            int draw=i;
            if(new AceEasterEgg().roll(clock,false,id,n->draw)) wins++;
        }
        assert wins==1;
        System.out.println("ACE eligibility, draw and match lifetime tests passed");
    }
}
