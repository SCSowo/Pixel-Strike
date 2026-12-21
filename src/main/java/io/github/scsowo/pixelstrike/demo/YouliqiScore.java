package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import static io.github.scsowo.pixelstrike.demo.BlockNote.Voice.*;
import io.github.scsowo.pixelstrike.demo.BlockNote.Voice;

/** 你看到的我 (DJ Version). All parts are played on vanilla note blocks. */
public final class YouliqiScore {
    private static final Map<String,List<BlockNote>> tracks=new HashMap<>();
    private static final int BPM=128;
    private static final int F=41,G=43,C=36,A=33,E=40,D=38;
    private static final int[] DROP={F,G,C,A};

    // A step is a sixteenth. Round absolute positions, never the interval:
    // 16 steps = 1875 ms, including on a client rendering between ticks.
    private static final class Clip {
        private final int length;
        private final List<BlockNote> notes=new ArrayList<>();
        Clip(int length) {this.length=length;}

        void hit(int step,Voice voice,int key,float gain) {
            if(step>=0 && step<length) notes.add(new BlockNote(Math.round(step*15000f/BPM),voice,key,gain));
        }

        // Pairs are (step, MIDI pitch). Instruments have different unshifted samples.
        void line(Voice voice,float gain,int... pairs) {
            int low=switch(voice) {
                case BASS -> 30;
                case GUITAR -> 42;
                case FLUTE -> 66;
                default -> 54;
            };
            for(int i=0;i<pairs.length;i+=2) hit(pairs[i],voice,pairs[i+1]-low,gain);
        }

        void lead(float gain,int... pairs) {
            line(PLING,.079f*gain,pairs);
            line(BIT,.124f*gain,pairs);
        }

        // Four-on-the-floor kick, offbeat bass, snare on beats two and four.
        void groove(int start,float level,int... roots) {
            for(int bar=0;bar<roots.length;bar++) {
                int t=start+bar*16;
                int root=roots[bar];
                for(int beat=0;beat<4;beat++) {
                    int at=t+4*beat;
                    hit(at,KICK,beat==0?5:7,.123f*level);
                    if(beat%2==1) hit(at,SNARE,13,.121f*level);
                    hit(at+2,HAT,15,.095f*level);
                    hit(at+2,BASS,root-30,.113f*level);
                    hit(at+2,GUITAR,root-30,.073f*level);
                    // Short fifths on the offbeats of the dance parts only.
                    if(level>=.8f && beat%2==0) hit(at+2,GUITAR,root-30+7,.067f*level);
                }
                hit(t+15,HAT,20,.056f*level);
            }
        }

        void save(String id) {
            tracks.put(id,notes.stream().sorted(Comparator.comparingInt(BlockNote::millis)).toList());
        }
    }

    // Opening whistle and the answering synth on the team selection screen.
    private static void opening() {
        var intro=new Clip(40);
        intro.lead(1,0,69,2,76,6,74,8,72,10,69,16,69,18,76,20,76,22,74,24,72,26,74,32,74,34,76,36,76,38,74);
        intro.line(FLUTE,.056f,0,81,2,88,6,86,8,84,10,81,18,88,26,86,34,88);
        intro.line(HARP,.078f,12,60,16,60,20,60,24,60,28,59,32,62,36,62);
        intro.groove(10,.91f,DROP);
        intro.save("intro");

        var ready=new Clip(39);
        ready.lead(.93f,0,69,2,76,4,76,6,74,8,72,10,69,16,69,18,76,20,76,22,74,24,72,26,74,32,76,34,74,36,72);
        ready.line(HARP,.079f,0,57,4,60,8,64,12,65,20,64,24,60,28,59,36,60);
        ready.groove(0,.79f,DROP);
        ready.save("ready");

        var select=new Clip(63);
        select.groove(0,.92f,DROP);
        select.line(HARP,.08f,2,60,6,60,10,60,14,60,18,62,22,67,26,62,30,62,34,60,38,64,42,60,46,64,50,60,54,64,58,60,62,64);
        select.lead(.98f,6,69,8,76,10,76,12,74,14,72,16,74,22,67,24,76,
                26,76,28,74,30,72,32,76,36,76,38,76,40,76,42,74,44,74,46,72,48,72,52,69,54,76,
                56,72,58,72,60,71,62,72);
        select.line(FLUTE,.065f,6,81,8,88,10,89,12,86,16,86,22,79,24,88,28,86,32,88,44,86,48,84,56,84,62,84);
        select.save("select");
    }

    // The four clipped pickups at 18.28, 18.52, 18.76 and 18.89 seconds.
    private static void action() {
        var action=new Clip(33);
        action.lead(1,0,64,2,64,4,64,5,64,6,64,8,64,10,64,12,64,14,62,15,64,
                22,64,24,64,26,62,28,64,30,64,32,62);
        action.line(GUITAR,.112f,0,52,2,52,4,52,5,52,6,52,8,52,12,52,14,50,15,52);
        action.line(BIT,.15f,0,76,2,76,4,76,5,76);
        action.line(FLUTE,.064f,6,76,15,76,30,76);
        action.hit(0,KICK,8,.089f);
        action.hit(2,KICK,8,.104f);
        action.hit(4,SNARE,11,.075f);
        action.hit(5,SNARE,17,.065f);
        action.groove(8,1.05f,A,E);
        action.save("action");

        var death=new Clip(9);
        death.line(GUITAR,.1f,0,57,2,52,5,50,8,45);
        death.line(HARP,.063f,0,69,2,64,5,62,8,57);
        death.save("death");
    }

    // Split the countdown verse at the change of phrase. Keep the top end
    // sparse here so that the C4 pulse and footsteps remain audible.
    private static void timer() {
        var planted=new Clip(30);
        planted.groove(0,.51f,A,E);
        planted.line(HARP,.094f,0,64,4,64,6,62,8,62,10,59,12,62,14,64,16,67,18,64,20,69,24,67,26,65,28,64);
        planted.save("planted");

        var round=new Clip(82);
        round.groove(0,.39f,A,E,F,C,F);
        round.line(HARP,.087f,0,64,4,64,6,62,8,62,10,59,12,62,14,64,16,67,18,64,20,69,22,69,24,67,26,67,28,65,
                32,69,34,69,36,67,38,65,40,62,44,67,46,64,48,67,50,67,52,60,56,65,58,67,60,65,
                64,69,66,69,68,67,72,64,74,62,76,64,80,64);
        round.save("round_ten");

        var bomb=new Clip(82);
        bomb.groove(0,.43f,C,F,E,D,E);
        bomb.line(PLING,.055f,0,64,2,67,4,67,6,64,8,65,10,67,12,65,16,65,18,69,20,69,22,67,24,64,26,62,28,64,
                32,64,34,60,36,60,40,64,42,62,44,62,48,62,50,60,52,60,54,62,56,62,58,59,60,62,62,64,64,64);
        bomb.line(HARP,.062f,66,59,70,64,72,59,74,64,76,67,78,71,80,76);
        bomb.save("bomb_ten");
    }

    // First and second phrases of the 50.8–66.1 s chorus. The next freeze
    // begins 146 ticks after the award, so both edits end within 7.3 s.
    private static void anthem() {
        var first=new Clip(61);
        first.groove(-6,1.02f,E,F,G,C,A);
        first.lead(1.12f,0,69,2,74,3,76,6,74,8,72,10,69,
                16,69,18,74,19,76,22,72,24,72,26,74,28,76,
                32,76,34,74,35,76,38,74,40,72,42,74,44,76,
                48,74,50,76,52,74,54,74,56,72,58,72);
        first.line(FLUTE,.075f,0,69,3,76,6,74,8,72,10,69,19,76,22,72,26,74,28,76,
                35,76,38,74,42,74,44,76,48,74,50,76,54,74,56,72,58,72);
        first.line(HARP,.09f,0,57,3,64,6,62,8,60,10,57,13,69,16,57,19,64,22,60,26,62,28,64,
                31,76,35,64,38,62,40,60,42,62,44,64,50,64,54,62,56,60,58,60,60,57);
        first.save("mvp");

        var second=new Clip(61);
        second.groove(-6,1.04f,A,F,G,C,A);
        second.lead(1.12f,0,69,2,72,4,72,6,71,8,72,10,67,12,69,
                16,69,18,69,20,67,22,69,24,72,25,74,26,76,28,74,30,72,
                32,74,36,74,38,74,40,72,42,76,44,76,
                48,76,50,74,52,72,54,74,56,74,58,76,60,69);
        second.line(FLUTE,.072f,0,69,2,72,6,71,8,72,10,67,12,69,18,69,20,67,24,72,26,76,
                30,72,32,74,38,74,42,76,46,79,50,79,52,72,54,74,58,76,60,81);
        second.line(HARP,.086f,0,57,4,60,6,59,8,60,10,55,12,57,15,69,20,55,24,60,26,64,28,62,30,60,
                32,62,36,62,40,60,42,64,46,67,50,67,52,60,54,62,56,62,58,64,60,57);
        second.save("mvp2");
    }

    private static void results() {
        var win=new Clip(62);
        win.groove(10,.97f,F,G,E,A);
        win.hit(0,KICK,5,.12f);
        win.hit(6,SNARE,10,.089f);
        win.hit(8,SNARE,14,.086f);
        win.lead(1,0,72,2,76,4,76,6,71,8,72,10,69,12,69,14,72,16,72,18,76,20,72,22,71,24,72,26,74,
                30,74,32,74,34,72,36,74,38,72,40,74,42,71,46,76,48,71,50,76,52,71,54,71,56,72,58,72,60,69);
        win.line(FLUTE,.058f,0,84,2,88,6,83,10,81,16,84,18,88,22,83,26,86,32,86,34,84,42,83,50,88,56,84,60,81);
        win.save("win");

        var loss=new Clip(62);
        loss.groove(9,.76f,F,G,C,A);
        loss.line(BIT,.07f,0,76,1,74,2,72,3,69,5,64,9,62,11,60,13,57);
        loss.line(HARP,.125f,0,69,3,69,5,64,9,62,11,60,13,57,19,69,21,64,23,64,25,62,27,60,29,62,
                35,67,37,64,39,62,41,62,43,62,45,64,49,64,51,64,54,62,57,62,59,60,61,57);
        loss.line(GUITAR,.092f,3,57,5,52,9,50,11,48,13,45,19,57,21,52,25,50,27,48,29,50,37,52,41,50,
                45,52,51,52,54,50,59,48,61,45);
        loss.save("loss");

        var end=new Clip(64);
        end.groove(0,.94f,F,G,E,A);
        end.lead(1,0,72,2,76,4,72,6,71,8,72,10,69,12,72,16,72,18,76,20,72,22,71,24,72,26,74,30,74,
                32,74,34,71,36,74,38,71,40,74,42,76,44,74,48,76,50,76,52,67,56,72,60,69);
        end.line(FLUTE,.058f,0,84,6,83,10,81,18,88,26,86,34,83,42,88,48,88,52,79,56,84,60,81);
        end.save("final");
    }

    static {
        opening();
        action();
        timer();
        anthem();
        results();
    }

    public static List<BlockNote> notes(String cue) {return tracks.getOrDefault(cue,List.of());}
    private YouliqiScore() {}
}
