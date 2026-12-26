package io.github.scsowo.pixelstrike.demo;

/** All durations are server ticks. Planted time belongs to DemoC4. */
public final class RoundClock {
    public static final int HALF=12, TARGET=HALF+1, REGULATION=2*HALF;
    public static final int OT_HALF=3, OT_TARGET=TARGET+OT_HALF, MAX_ROUNDS=REGULATION+2*OT_HALF;
    private final boolean solo;
    private boolean switched;
    private Boolean surrenderedT;

    public RoundClock() {this(false);}
    RoundClock(boolean solo) {this.solo=solo;}

    // Round numbers are one-based. The teams keep their second-half sides at 12-12.
    public static boolean swappedForRound(int number) {
        return number>HALF && number<=REGULATION+OT_HALF;
    }
    public static boolean overtime(int t,int ct) {return t>=HALF && ct>=HALF;}
    public static boolean draw(int t,int ct) {return t==OT_TARGET-1 && ct==OT_TARGET-1;}
    public static boolean finished(int t,int ct) {
        return draw(t,ct) || Math.max(t,ct)>=(overtime(t,ct)?OT_TARGET:TARGET);
    }
    public boolean overtime() {return !solo && overtime(tScore,ctScore);}
    public boolean draw() {return !solo && surrenderedT==null && draw(tScore,ctScore);}
    int target() {return overtime()?OT_TARGET:TARGET;}
    boolean matchPoint() {return Math.max(tScore,ctScore)==target()-1;}
    boolean lastBeforeSwap() {
        return !solo && tScore+ctScore==(overtime()?REGULATION+OT_HALF:HALF)-1;
    }
    public boolean switched() {return switched;}

    public boolean halftime(boolean solo) {
        return !solo && !this.solo && !finished() && phase==Phase.RESULT
                && tScore+ctScore==(switched?REGULATION+OT_HALF:HALF);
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
    public boolean finished() {
        return surrenderedT!=null || (solo?Math.max(tScore,ctScore)>=TARGET:finished(tScore,ctScore));
    }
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

    /** Only called after the last round's result has been displayed. */
    public boolean switchSides() {
        if (remaining!=0 || !halftime(solo)) return false;
        int oldT=tScore;
        tScore=ctScore;
        ctScore=oldT;
        switched=!switched;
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
