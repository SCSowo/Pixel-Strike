package io.github.scsowo.pixelstrike.client;

/** Reversible screen motion independent of the server's hold timer. */
final class PanelMotion {
    private boolean opening;
    private long changed;
    private float from;

    float sample(long now,boolean visible) {
        float t=Math.min(1f,Math.max(0,now-changed)/(opening ? 180f : 120f));
        float position=opening ? 1-(1-from)*(1-t)*(1-t)*(1-t) : from*(1-t*t);
        if (opening!=visible) {
            changed=now;
            from=position;
            opening=visible;
        }
        return position;
    }

    void reset() {
        opening=false;
        from=0;
        changed=0;
    }
}
