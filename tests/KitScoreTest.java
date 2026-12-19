package io.github.scsowo.pixelstrike.demo;
import static io.github.scsowo.pixelstrike.demo.KitScore.Cue.*;
public class KitScoreTest {
    public static void main(String[] args) {
        for(var cue:KitScore.Cue.values()) {
            var notes=KitScore.notes(cue);
            assert !notes.isEmpty();
            int last=-1;
            for(var n:notes) {
                assert n.tick()>=last && n.pitch()>=.5 && n.pitch()<=2 && n.gain()>0 && n.gain()<1;
                last=n.tick();
                System.out.println(cue+" "+n.tick()+" "+n.voice()+" "+n.pitch()+" "+n.gain());
            }
            assert last<switch(cue) {
                case WIN,LOSS -> 14;
                case MVP -> 110;
                case FINAL -> RoundClock.END-124;
                case INTRO,READY -> RoundClock.PREP;
                case ROUND_TEN,BOMB_TEN -> 200;
                default -> 100;
            };
        }
    }
}
