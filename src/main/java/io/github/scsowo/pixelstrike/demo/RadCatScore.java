package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import io.github.scsowo.pixelstrike.demo.BlockNote.Voice;
import static io.github.scsowo.pixelstrike.demo.BlockNote.Voice.*;

/** Rad Cat - leave it all behind. 150 BPM, one sixteenth per 100 ms. */
public final class RadCatScore {
    private static final Map<String,List<BlockNote>> tracks=new HashMap<>();
    private static final int A=33,FS=30,CS=37,E=40;

    private static final class Clip {
        private final List<BlockNote> notes=new ArrayList<>();

        void hit(int step,Voice voice,int key,float gain) {
            notes.add(new BlockNote(step*100,voice,key,gain));
        }

        // Pairs are (sixteenth, MIDI pitch). Keep the same pitch across samples.
        void line(Voice voice,float gain,int... pairs) {
            int low=switch(voice) {
                case BASS -> 30;
                case GUITAR -> 42;
                case HARP,PLING -> 54;
                case FLUTE -> 66;
                case BELL -> 78;
                default -> throw new IllegalArgumentException("Expected a melodic voice");
            };
            for(int i=0;i<pairs.length;i+=2) hit(pairs[i],voice,pairs[i+1]-low,gain);
        }

        // Clear attack, softer sustained centre. Only selected phrase endings ring out.
        void lead(float level,int... pairs) {
            line(PLING,.059f*level,pairs);
            for(int i=0;i<pairs.length;i+=2) {
                int pitch=pairs[i+1];
                line(pitch>=66?FLUTE:HARP,.086f*level,pairs[i],pitch);
            }
        }
        void ring(int step,int pitch) {
            line(BELL,.093f,step,pitch+12);
            line(HARP,.040f,step+3,pitch);
            line(BELL,.032f,step+6,pitch+12);
        }

        // Open fifths and ninths under the Amaj7, F#m and C#m vamp.
        void chord(int t,int root,float level) {
            line(BASS,.076f*level,t,root,t+9,root+7);
            int[] strings=switch(root) {
                case A -> new int[]{45,52,59,61};
                case FS -> new int[]{42,49,57,56};
                case CS -> new int[]{49,56,64,59};
                case E -> new int[]{52,59,64,56};
                default -> throw new IllegalArgumentException("Unknown chord");
            };
            line(GUITAR,.079f*level,t,strings[0],t+3,strings[1],t+6,strings[2],t+12,strings[3]);
        }
        void beat(int t,float level) {
            for(int i=0;i<16;i+=4) {
                hit(t+i,KICK,i==0?6:8,.113f*level);
                hit(t+i+2,HAT,17,.044f*level);
                if(i==4 || i==12) hit(t+i,SNARE,15,.066f*level);
            }
        }
        void save(String cue) {
            tracks.put(cue,notes.stream().sorted(Comparator.comparingInt(BlockNote::millis)).toList());
        }
    }

    private static void opening() {
        // The high B/C# answer from the intro, followed by the verse's E-F#-G# rise.
        var intro=new Clip();
        intro.chord(0,A,.85f);
        intro.chord(16,FS,.83f);
        intro.chord(32,CS,.86f);
        intro.line(HARP,.108f,0,64,3,68,6,71,11,76,16,61,19,66,22,69,27,73,32,61,35,64,38,68,44,73);
        intro.line(FLUTE,.082f,4,80,10,83,18,78,24,80,32,71,35,71,38,73,40,71,42,73,44,71);
        intro.ring(6,71);
        intro.ring(22,69);
        intro.ring(38,73);
        intro.save("intro");

        var ready=new Clip();
        ready.chord(0,A,.73f);
        ready.chord(16,FS,.77f);
        ready.chord(32,CS,.8f);
        ready.lead(.94f,0,73,2,75,4,75,8,73,10,73,12,76,14,75,17,73,21,71,24,68,
                28,71,30,73,32,68,36,71,40,66,44,64);
        ready.ring(4,75);
        ready.ring(21,71);
        ready.ring(36,71);
        ready.save("ready");

        var select=new Clip();
        select.line(GUITAR,.064f,0,49,4,56,8,59,12,52,16,59,20,64);
        select.line(BASS,.066f,0,CS,16,E);
        select.lead(.99f,0,64,2,66,4,66,8,66,12,64,15,66,18,66,20,64,23,66,26,61,
                44,68,46,66,50,63,52,61,54,59,57,61,66,64,68,66);
        select.chord(24,A,.87f);
        select.chord(40,FS,.86f);
        select.chord(56,CS,.83f);
        select.beat(24,.67f);
        select.beat(40,.69f);
        select.beat(56,.65f);
        select.line(HARP,.078f,24,68,28,71,31,76,34,71,38,68,41,66,57,68,60,71,63,76);
        select.ring(18,66);
        select.ring(31,76);
        select.ring(60,71);
        select.save("select");
    }

    // Chopped C#m chord just before the drop at 1:07.2. The last three hits anticipate the beat.
    private static void pickup(Clip c) {
        for(int t:new int[]{0,4,8,11,14}) {
            c.line(PLING,.066f,t,73);
            c.line(HARP,.087f,t,64);
            c.line(FLUTE,.075f,t,80);
            c.line(GUITAR,.081f,t,49);
        }
        c.line(BELL,.069f,0,88,8,88,14,85);
        c.line(HARP,.063f,15,59);
    }
    private static void drop(Clip c,int t,int root,boolean answer) {
        c.beat(t,1);
        c.line(BASS,.091f,t+2,root,t+6,root,t+10,root,t+14,root+7);
        c.line(GUITAR,.078f,t+2,root+12,t+6,root+19,t+10,root+12,t+14,root+19);
        c.lead(1.03f,t+1,68,t+5,68);
        c.line(HARP,.064f,t+1,75,t+5,75);
        if(answer) {
            c.lead(.98f,t+9,64,t+12,66,t+14,66);
            c.line(FLUTE,.058f,t+9,76,t+12,78);
        } else {
            c.lead(1,t+9,68,t+11,68,t+14,68);
            c.line(HARP,.067f,t+9,76,t+11,75,t+14,76);
        }
    }
    private static void action() {
        var start=new Clip();
        pickup(start);
        drop(start,16,CS,true);
        start.line(HARP,.096f,32,68,34,71,36,73);
        start.ring(32,68);
        start.save("action");

        var death=new Clip();
        death.line(HARP,.081f,0,68,2,66,5,64,8,61);
        death.line(GUITAR,.063f,0,56,5,52,8,49);
        death.save("death");
    }

    private static void timers() {
        var planted=new Clip();
        planted.chord(0,FS,.63f);
        planted.chord(16,CS,.65f);
        planted.line(HARP,.09f,0,66,4,64,8,61,12,59,16,64,20,63,24,64,28,66,31,64,34,61);
        planted.line(PLING,.036f,6,73,14,71,22,68,30,66);
        planted.save("planted");

        // Keep both countdowns below the high bells, with the bass on offbeats under the C4.
        var round=new Clip();
        var bomb=new Clip();
        int[] roots={A,FS,CS,CS,A,FS};
        for(int i=0;i<roots.length;i++) {
            int t=i*16,root=roots[i];
            round.chord(t,root,.51f);
            bomb.line(GUITAR,.073f,t,root+12,t+6,root+19,t+12,root+12);
            bomb.line(BASS,.058f,t+2,root,t+10,root+7);
            if(i>=3) bomb.line(BASS,.039f,t+6,root,t+14,root);
        }
        round.line(HARP,.082f,0,64,4,66,9,68,13,66,16,64,20,66,25,68,29,66,
                32,64,36,66,41,68,44,66,48,63,50,61,60,56,64,64,68,66,73,68,
                77,66,80,66,84,68,88,66,92,64,95,61);
        round.line(PLING,.031f,9,68,25,68,41,68,50,61,73,68,84,68);
        round.save("round_ten");
        bomb.line(HARP,.068f,2,61,6,64,12,68,18,61,22,66,28,68,34,61,38,64,44,68,
                50,71,54,69,58,68,62,66,66,64,70,66,74,68,78,69,82,68,86,66,90,64,94,61);
        bomb.save("bomb_ten");
    }

    // 0:50.8 vocal pickup, repeated over the full beat at 1:16.4.
    private static void chorus(Clip c) {
        c.lead(1.07f,0,66,2,68,5,71,9,71,13,71,14,69,17,69,21,68,24,68,26,69,28,68,
                36,69,37,71,41,71,44,71,46,69,49,69,52,68,56,64,58,66,61,66,63,66,65,64,67,66,69,61);
        c.line(HARP,.075f,5,59,9,59,14,57,17,57,21,56,28,56,37,59,41,59,46,57,49,57,52,56,58,54,63,54);
        c.ring(5,71);
        c.ring(28,68);
        c.ring(37,71);
        c.ring(63,66);
    }

    private static void anthem() {
        var first=new Clip();
        chorus(first);
        int[] roots={A,FS,CS,CS};
        for(int i=0;i<4;i++) {
            first.chord(4+i*16,roots[i],.97f);
            first.beat(4+i*16,.88f);
        }
        first.line(FLUTE,.061f,0,78,5,83,14,81,21,80,34,80,37,83,46,81,52,80,58,78);
        first.line(HARP,.064f,32,71,34,73,70,68);
        first.line(BASS,.084f,68,CS);
        first.save("mvp");

        var second=new Clip();
        pickup(second);
        drop(second,16,CS,false);
        drop(second,32,CS,true);
        drop(second,48,A,false);
        second.line(BELL,.057f,21,87,27,88,37,87,44,90,53,87,59,88);
        second.ring(17,68);
        second.ring(41,76);
        second.line(PLING,.082f,64,66,66,68,68,71,70,73);
        second.line(HARP,.093f,64,54,66,56,68,59,70,61);
        second.line(BASS,.082f,64,FS,70,CS);
        second.line(BELL,.092f,70,85);
        second.save("mvp2");
    }

    private static void results() {
        var win=new Clip();
        win.chord(0,A,.93f);
        win.chord(16,FS,.88f);
        win.chord(32,CS,.91f);
        win.chord(48,CS,.83f);
        win.beat(0,.7f);
        win.beat(16,.78f);
        win.beat(32,.79f);
        win.lead(1,0,68,3,71,6,73,11,71,14,68,17,66,21,68,24,69,26,68,29,66,
                32,64,34,66,36,66,40,66,44,64,47,66,50,66,52,64,55,66,58,73);
        win.ring(6,73);
        win.ring(24,69);
        win.ring(58,73);
        win.save("win");

        var loss=new Clip();
        loss.chord(0,A,.78f);
        loss.chord(16,FS,.74f);
        loss.chord(32,CS,.67f);
        loss.chord(48,E,.51f);
        loss.line(HARP,.108f,0,69,4,68,7,66,12,66,16,66,20,64,24,61,28,59,32,64,37,63,40,64,44,64,
                46,66,50,66,54,64,58,61,61,59,64,61);
        loss.line(FLUTE,.049f,0,69,7,66,16,66,32,76,46,78,54,76,64,73);
        loss.line(BASS,.061f,64,CS);
        loss.save("loss");

        var end=new Clip();
        chorus(end);
        end.chord(4,A,.82f);
        end.chord(20,FS,.73f);
        end.chord(36,CS,.8f);
        end.chord(52,E,.74f);
        end.beat(4,.65f);
        end.beat(20,.66f);
        end.line(BASS,.082f,68,CS);
        end.line(HARP,.101f,68,56,71,64,74,68,77,71,80,73);
        end.ring(80,73);
        end.save("final");
    }

    static {
        opening();
        action();
        timers();
        anthem();
        results();
    }

    public static List<BlockNote> notes(String cue) {return tracks.getOrDefault(cue,List.of());}
    private RadCatScore() {}
}
