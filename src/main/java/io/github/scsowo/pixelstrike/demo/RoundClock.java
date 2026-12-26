package io.github.scsowo.pixelstrike.demo;

/** All durations are server ticks. Planted time belongs to DemoC4. */
public final class RoundClock {
    public static final int HALF=12, TARGET=13, MAX_ROUNDS=TARGET*2-1;
    private boolean switched;
    private Boolean surrenderedT;

    public boolean switched() {return switched;}

    public boolean halftime(boolean solo) {
        return !solo && !finished() && !switched && phase==Phase.RESULT && tScore+ctScore==HALF;
    }
    public boolean combat(boolean solo) {
        return phase==Phase.LIVE || phase==Phase.PLANTED ||
                (phase==Phase.RESULT && remaining>0 && !finished() && !halftime(solo));
    }
    public boolean pickupWindow(boolean solo,boolean equipment) {
        return phase==Phase.READY || (combat(solo) && (phase!=Phase.RESULT || equipment));
    }
    public boolean plantWindow(boolean solo) {
        return phase==Phase.LIVE || (phase==Phase.RESULT && result==Outcome.CT_OUT && combat(solo));
    }
    public boolean finished() { return surrenderedT!=null || tScore>=TARGET || ctScore>=TARGET; }
    // Team A starts as T. Preserve the played score and the actual number of rounds.
    public int surrenderedBy() { return surrenderedT==null?0:surrenderedT!=switched?1:2; }
    boolean surrender(boolean attack) {
        if(phase==Phase.OFF || finished()) return false;
        surrenderedT=attack;
        phase=Phase.RESULT;
        remaining=END;
        result=Outcome.NONE;
        return true;
    }
    public boolean won(boolean solo,boolean attacker) {
        if (phase!=Phase.RESULT) return false;
        if (surrenderedT!=null) return attacker!=surrenderedT;
        if (solo) return result==Outcome.DEFUSED || result==Outcome.EXPLODED;
        return attacker==(result==Outcome.CT_OUT || result==Outcome.EXPLODED);
    }

    public boolean decider() { return tScore==TARGET-1 && ctScore==TARGET-1; }

    /** Only called after the last round's result has been displayed. */
    public boolean switchSides() {
        if (switched || finished() || phase!=Phase.RESULT || remaining!=0 || tScore+ctScore!=HALF) return false;
        int oldT=tScore;
        tScore=ctScore;
        ctScore=oldT;
        switched=true;
        return true;
    }

    public static final int PREP=15*20, PLAY=2300, END=160;
    public enum Phase { OFF, READY, LIVE, PLANTED, RESULT }
    public enum Outcome { NONE, TIME, T_OUT, CT_OUT, DEFUSED, EXPLODED }
    public Phase phase = Phase.OFF;
    public Outcome result = Outcome.NONE;
    public int remaining, tScore, ctScore;

    public void begin() {
        if (finished()) return;
        phase = Phase.READY;
        result = Outcome.NONE;
        remaining = PREP;
    }
    public void plant() {
        if (phase == Phase.LIVE) { phase=Phase.PLANTED; remaining=0; }
    }
    public void decide(Outcome reason) {
        if (phase != Phase.LIVE && phase != Phase.PLANTED) return;
        if (reason==Outcome.NONE) return;
        result = reason;
        if (reason==Outcome.CT_OUT || reason==Outcome.EXPLODED) tScore++; else ctScore++;
        phase = Phase.RESULT;
        remaining = END;
    }
    public void tick(boolean solo, int t, int ct) {
        if (phase == Phase.READY) {
            if (--remaining==0) { phase = Phase.LIVE; remaining = PLAY; }
        } else if (phase == Phase.LIVE || phase == Phase.PLANTED) {
            if (!solo && ct==0) decide(Outcome.CT_OUT);
            else if (!solo && t==0 && phase==Phase.LIVE) decide(Outcome.T_OUT);
            else if (phase==Phase.LIVE && --remaining<=0) decide(Outcome.TIME);
        } else if (phase == Phase.RESULT && remaining>0) remaining--;
    }
}
