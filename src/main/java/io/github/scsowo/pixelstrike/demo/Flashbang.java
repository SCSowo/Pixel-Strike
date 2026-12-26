package io.github.scsowo.pixelstrike.demo;

/** The server sends remaining ticks, including the final second of recovery. */
public final class Flashbang {
    static final double RANGE=18;
    private Flashbang() {}

    static int duration(double distance,double facing) {
        if(distance>=RANGE) return 0;
        double d=distance/RANGE;
        double dot=Math.max(-1,Math.min(1,facing));
        // A close flash lasts 4 s head-on, 0.9 s side-on, 0.6 s when turned away.
        return (int)Math.round((1-d*d)*(18+6*dot+56*Math.max(0,dot)));
    }

    public static int alpha(float remaining) {
        float t=Math.max(0,Math.min(1,remaining/20));
        return Math.round(255*t*t*(3-2*t));
    }
}
