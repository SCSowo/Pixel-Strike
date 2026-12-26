package io.github.scsowo.pixelstrike.demo;

/** Per-player prediction for the HUD only. Actual explosion damage never uses this cache. */
final class DamagePreview {
    // The client expires predictions after ten ticks. Leave two 2-tick samples as slack.
    private static final int REFRESH=6;
    private float sent;
    private long at;

    boolean update(float damage,long now) {
        // ClientFxEvents does not draw anything at or below half a health point.
        if(!(damage>.5f)) damage=0;
        if(damage==sent && (damage==0 || now>=at && now-at<REFRESH)) return false;
        sent=damage;
        at=now;
        return true;
    }

    float value() {return sent;}
}
