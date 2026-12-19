package io.github.scsowo.pixelstrike.demo;

public final class ObjectiveTime {
    private ObjectiveTime() {}
    public static int seconds(int ticks) { return (Math.max(0,ticks)+19)/20; }
    public static int interval(int ticks) {
        return ticks>200 ? 20 : ticks>100 ? 10 : ticks>60 ? 5 : 3;
    }
    public static String display(int seconds) {
        return seconds/60+":"+(seconds%60<10 ? "0" : "")+seconds%60;
    }
}
