package io.github.scsowo.pixelstrike.client;

/** Draw a confirmed hold between snapshots. Only a server event can finish it. */
final class HoldProgress {
    private final int interval;
    private int duration,elapsed;
    private double received,offset,shown;
    private boolean paused;

    HoldProgress(int interval) {this.interval=interval;}

    void reset() {duration=0;}

    void accept(int length,int ticks,double now,boolean frozen) {
        if(length<=0) {reset();return;}
        // An elapsed rollback means a new attempt, even with the same kit and target.
        if(length!=duration || ticks<elapsed) shown=ticks;
        else {
            sample(now,frozen);
            // Ease small timing errors over this interval. Catch up immediately after a stall.
            shown=Math.max(shown,ticks-2);
        }
        duration=length;
        elapsed=ticks;
        paused=frozen;
        if(paused) shown=Math.max(shown,ticks);
        received=now;
        offset=shown-ticks;
    }

    private void sample(double now,boolean frozen) {
        if(frozen!=paused) {
            paused=frozen;
            received=now;
            offset=shown-elapsed;
        }
        if(paused) return;
        double age=Math.min(interval,Math.max(0,now-received));
        shown=Math.max(shown,elapsed+age+offset*(1-age/interval));
    }

    int remaining(double now,boolean frozen) {
        if(duration==0) return 0;
        sample(now,frozen);
        return Math.max(1,(int)Math.ceil((duration-shown)*50));
    }
}
