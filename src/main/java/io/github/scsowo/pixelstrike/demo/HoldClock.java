package io.github.scsowo.pixelstrike.demo;

/** Server clock. Only a fresh press starts an attempt; keep-alives never restart one. */
public final class HoldClock {
    public static final int DURATION = 200;
    public static final int KIT_DURATION = 100;
    private int duration = DURATION;
    private int held, silent;
    private boolean active;
    public void start() { start(false); }
    public void start(boolean kit) {
        active = true;
        held = silent = 0;
        duration = kit ? KIT_DURATION : DURATION;
    }
    public int duration() { return duration; }
    public static String time(int ms) {
        return String.format(java.util.Locale.ROOT,"%02d:%02d.%03d",ms/60000,ms/1000%60,ms%1000);
    }
    public void release() { active = false; held = silent = 0; }
    public void heartbeat() { if (active) silent = 0; }
    public int progress() { return held; }
    public boolean active() { return active; }
    public boolean tick(boolean valid) {
        if (!active) return false;
        if (!valid || ++silent > 12) { release(); return false; }
        if (++held < duration) return false;
        release();
        return true;
    }
}
