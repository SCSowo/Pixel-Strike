package io.github.scsowo.pixelstrike.demo;

import java.util.UUID;
import java.util.function.IntUnaryOperator;

/** One server-side draw per eligible round, at most one appearance per match. */
final class AceEasterEgg {
    private int attempted=-1;
    private boolean shown;
    private UUID pending;

    static boolean ace(int kills,int opponents) {
        return kills>=5 && kills==opponents;
    }

    boolean roll(RoundClock clock,boolean solo,UUID human,IntUnaryOperator random) {
        int round=clock.ctScore+clock.tScore;
        if(shown || solo || human==null || clock.phase!=RoundClock.Phase.RESULT || attempted==round) return false;
        attempted=round;
        if(random.applyAsInt(10_000)!=0) return false;
        pending=human;
        shown=true;
        return true;
    }

    UUID take() {
        UUID id=pending;
        pending=null;
        return id;
    }
}
