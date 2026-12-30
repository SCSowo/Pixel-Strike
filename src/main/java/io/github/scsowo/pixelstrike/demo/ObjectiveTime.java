package io.github.scsowo.pixelstrike.demo;

import java.util.Arrays;

public final class ObjectiveTime {
    public static final int FINAL_TICKS=40;
    public static final int ALARM_TICKS=20;
    private static final int URGENT_TICKS=239;

    // Remaining server ticks at the start of each sound, ascending for ceiling lookup.
    // Each urgent clip contains its own second tap. The last two clips last a second each.
    private static final int[] CUES={
            ALARM_TICKS,FINAL_TICKS,
            42,45,48,51,54,57,60,63,66,69,73,76,80,83,87,91,94,99,103,107,111,115,
            120,124,128,133,138,143,148,153,158,163,169,175,180,186,192,198,205,211,218,225,232,URGENT_TICKS,
            246,253,261,269,276,285,293,302,310,319,328,338,347,357,367,377,387,398,409,420,431,443,455,
            467,479,492,505,519,533,547,561,576,591,606,621,638,654,671,688,706,724,742,761,780,800
    };

    private ObjectiveTime() {}
    public static int seconds(int ticks) { return (Math.max(0,ticks)+19)/20; }
    public static boolean pulse(int ticks) {
        if(ticks>CUES[CUES.length-1]) return ticks%20==0;
        return Arrays.binarySearch(CUES,ticks)>=0;
    }
    public static boolean urgent(int ticks) {
        return ticks>FINAL_TICKS && ticks<=URGENT_TICKS;
    }

    /** Extra light above the steady glow. The countdown can advance by fractions of a tick. */
    public static float flash(float left) {
        if(left<=0) return 0;
        // Two soft peaks per second instead of strobing on every alarm tap.
        if(left<=ALARM_TICKS)
            return (float)(.29+.05*Math.cos((ALARM_TICKS-left)*Math.PI/5));
        if(left<=FINAL_TICKS) {
            float age=FINAL_TICKS-left;
            return (float)(.08+.17*age/(FINAL_TICKS-ALARM_TICKS)+.16*Math.exp(-age*.48));
        }
        int tick=(int)Math.ceil(left);
        int i=Arrays.binarySearch(CUES,tick);
        if(i<0) i=~i; // The most recent cue has the next greater remaining time.
        int last=i==CUES.length?seconds(tick)*20:CUES[i];
        int interval=i==CUES.length?20:last-CUES[i-1];
        return (float)((.18+.01*interval)*Math.exp((left-last)*.48));
    }
    public static String display(int seconds) {
        return seconds/60+":"+(seconds%60<10 ? "0" : "")+seconds%60;
    }
}
