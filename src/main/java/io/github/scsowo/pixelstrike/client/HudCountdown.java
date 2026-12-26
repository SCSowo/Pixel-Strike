package io.github.scsowo.pixelstrike.client;

/** Read-only estimate between server snapshots, in fractional game ticks. */
final class HudCountdown {
    private int ticks,total;
    private boolean frozen;
    private double received;
    private float error;

    void sync(int remaining,int duration,boolean freeze,double now) {
        // Correct small timing differences over four ticks. Never carry a previous
        // phase, pause or stale connection across a new countdown.
        boolean continuous=duration>0 && total==duration && !freeze && !frozen
                && remaining>0 && remaining<=ticks && now>=received && now-received<=14;
        float delta=continuous?left(now)-remaining:0;
        error=Math.abs(delta)<=4?delta:0;
        total=Math.max(0,duration);
        ticks=Math.max(0,Math.min(total,remaining));
        received=now;
        frozen=freeze;
    }

    float left(double now) {
        if(frozen || ticks==0) return ticks;
        // Store is normally refreshed every ten ticks. Do not run ahead indefinitely
        // if the connection stalls, or announce completion without the server.
        float age=(float)Math.max(0,Math.min(14,now-received));
        return Math.max(.001f,ticks-age+error*Math.max(0,1-age/4));
    }

    float fraction(double now,float fallback) {return total==0?fallback:left(now)/total;}
}
