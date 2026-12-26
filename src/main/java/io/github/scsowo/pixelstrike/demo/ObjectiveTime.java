package io.github.scsowo.pixelstrike.demo;

public final class ObjectiveTime {
    private ObjectiveTime() {}
    public static int seconds(int ticks) { return (Math.max(0,ticks)+19)/20; }
    public static int interval(int ticks) {
        // Every transition is divisible by both periods so light and sound stay in phase.
        return ticks>480?20:ticks>300?15:ticks>200?10:ticks>120?8:ticks>60?5:3;
    }
    public static final int FINAL_TICKS=18;
    public static boolean pulse(int ticks) {
        return ticks>=FINAL_TICKS && ticks%interval(ticks)==0;
    }
    public static boolean urgent(int ticks) {
        return ticks>0 && ticks<=200;
    }
    public static String display(int seconds) {
        return seconds/60+":"+(seconds%60<10 ? "0" : "")+seconds%60;
    }
}
