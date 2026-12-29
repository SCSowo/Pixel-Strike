package io.github.scsowo.pixelstrike.demo;

/**
 * A session receives key transitions, never a claimed velocity or grounded bit.
 * Position packets can arrive together. Limit each displacement and also bound
 * the sustained distance, allowing a short burst after network jitter.
 */
public final class MovementGuard {
    public static final int MOVING=1, JUMP=2, RESET=4;
    private static final int BURST=6;
    final MovementRules rules;

    private int sequence,keys=RESET;
    private long pressUntil=-1;
    private long lastTick,impulseUntil=-1,liftUntil=-1;
    private double impulse;
    private double credit=BURST;
    private double speed;
    private long previousUntil=-1;
    private double lastLimit,previousLimit;

    MovementGuard(MovementRules rules) {this.rules=rules;}

    boolean keys(int order,int buttons,long tick) {
        if(order<=sequence || (buttons!=RESET && (buttons & ~(MOVING|JUMP))!=0)) return false;
        sequence=order;
        if(buttons==RESET) pressUntil=-1;
        else if(keys!=RESET && (buttons&JUMP)!=0 && (keys&JUMP)==0)
            pressUntil=tick+MovementRules.BUFFER+2;
        keys=buttons;
        return true;
    }

    boolean ready() {return sequence!=0;}

    // Equipment attributes can arrive after several moves computed with the old speed.
    // Only allow that old cap for the bounded round trip, never stack the two limits.
    double allowance(double limit,long tick,int latency) {
        if(limit<lastLimit && tick>previousUntil) {
            previousLimit=lastLimit;
            previousUntil=tick+1+Math.min(5,Math.max(0,latency)/50);
        }
        lastLimit=limit;
        return tick<=previousUntil?Math.max(previousLimit,limit):limit;
    }

    void terrain() {
        pressUntil=-1;
        credit=BURST;
        speed=rules.airLimit;
    }

    // Only a server-issued velocity may start a knockback. Subsequent packets
    // must coast down from the last accepted speed, even after hurtTime ends.
    void impulse(double horizontal,double vertical,long until) {
        if(horizontal>.01) {
            impulse=horizontal;
            impulseUntil=until;
        }
        if(vertical>.01) liftUntil=until;
    }

    boolean accept(long tick,double horizontal,double limit,boolean grounded,boolean takeoff) {
        if(takeoff) {
            if(tick>pressUntil && tick>liftUntil) return false;
            pressUntil=-1;
            liftUntil=-1;
        }
        credit=Math.min(BURST,credit+Math.max(0,tick-lastTick));
        lastTick=tick;
        double maximum=Math.max(rules.airLimit,speed*(takeoff ? .97 : .91));
        if(grounded && !takeoff) {
            // Keep the legal coast when switching to a slower item or beginning to sneak.
            maximum=Math.max((keys&MOVING)==0 ? .04 : limit,rules.coast(speed));
        }
        if(tick<=impulseUntil && horizontal>maximum) {
            maximum=Math.max(maximum,impulse);
            impulseUntil=-1;
        }
        // Account for small position changes accumulated by vanilla and collision rounding.
        double cost=Math.min(1,horizontal/Math.max(.01,maximum));
        if(horizontal>maximum+.026 || credit+1e-6<cost) return false;
        credit-=cost;
        speed=horizontal;
        return true;
    }
}
