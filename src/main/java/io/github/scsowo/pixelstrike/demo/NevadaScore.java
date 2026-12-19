package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import static io.github.scsowo.pixelstrike.demo.NevadaScore.Voice.*;

/** Standard cues use MIDI pitches at 124 BPM. Anthems use the cover recording grid. */
public final class NevadaScore {
    public enum Voice { HARP, PLING, BASS, FLUTE, KICK, SNARE, HAT }
    public record Note(int millis,Voice voice,int key,float gain) {
        public float pitch() { return (float)Math.pow(2,(key-12)/12.0); }
    }
    private static final Map<String,List<Note>> tracks=new HashMap<>();
    private static void phrase(String id,Voice voice,float gain,int... pairs) {
        var notes=tracks.computeIfAbsent(id,k->new ArrayList<>());
        for(int i=0;i<pairs.length;i+=2) {
            int key=pairs[i+1]-(voice==Voice.BASS?30:54);
            if(key<0 || key>24) throw new IllegalArgumentException(id);
            notes.add(new Note(Math.round(pairs[i]*15000f/124),voice,key,gain));
        }
    }
    private static void harp(String id,float gain,int... pairs) {
        phrase(id,Voice.HARP,gain,pairs);
    }
    private static void bass(String id,int... pairs) {
        phrase(id,Voice.BASS,.065f,pairs);
    }
    // Quiet offbeats support the lead. The short MVP edits hold Eb under the ending.
    private static void backing(String id,boolean hold) {
        bass(id,0,36,8,36,16,44,24,44,32,39,40,39,48,hold?39:43);
        harp(id,.047f,2,60,6,67,10,60,14,67,18,56,22,63,26,56,30,56,
             34,63,38,70,42,63,46,70,50,hold?63:55,54,hold?70:62);
    }
    // Redstone cover, downbeats near 83.52 and 202.30 s. One grid unit is
    // 116 ms in the recording. Keys below are raw note-block settings (0..24).
    private static void part(String id,Voice voice,float gain,int... pairs) {
        var notes=tracks.computeIfAbsent(id,k->new ArrayList<>());
        for(int i=0;i<pairs.length;i+=2)
            notes.add(new Note(116*pairs[i],voice,pairs[i+1],gain*(id.equals("mvp2")?.40f:.46f)));
    }
    private static boolean notesAt(String id,int t,int key) {
        return tracks.get(id).stream().anyMatch(n->n.millis()==116*t && n.voice()==HARP && n.key()==key);
    }
    private static void anthem(String id,boolean second) {
        // Upper melody alternates the flute with shorter, sharper attacks.
        part(id,FLUTE,.065f,0,1,2,1,9,4,11,4,13,6,15,4,17,4,19,4,28,4,30,1,
                32,1,34,1,36,1,42,1,44,4,46,1,48,1,50,1,52,8,54,8,56,8,58,6,60,6);
        part(id,HARP,.086f,0,13,3,11,5,11,8,6,11,6,13,6,16,16,19,16,21,11,24,11,
                26,11,28,9,30,16,32,13,35,13,38,9,40,9,42,9,44,13,46,11,49,9,53,11,57,9,61,9);
        part(id,PLING,.093f,0,13,4,11,8,6,12,16,14,18,16,16,18,14,20,16,22,11,
                26,11,28,9,30,16,32,13,36,13,38,9,42,9,44,9,45,11,47,4,
                48,8,50,8,52,8,54,8,56,8,57,6,59,6,61,6);
        part(id,PLING,.041f,5,11,9,6,13,16,17,16,23,11,27,11,31,16,33,13,39,9,
                43,9,46,11,49,8,51,8,53,8,55,8,58,6,60,6);
        for(int bar=0;bar<4;bar++) {
            int start=16*bar, root=bar==0?6:bar==1?2:9;
            for(int j=0;j<16 && start+j<62;j+=2) {
                int t=start+j;
                if(!notesAt(id,t,root)) part(id,HARP,.044f,t,root);
                if(second || j%4==0)
                    part(id,BASS,second?.075f:.042f,t,second && t>=58?1:root);
            }
            part(id,KICK,.112f,start,0,start+8,0);
            part(id,SNARE,.047f,start+4,0,start+12,0);
            if(second) part(id,HAT,.026f,start+2,0,start+3,0,start+6,0,start+10,0,start+11,0,start+14,0);
        }
        if(second) {
            part(id,FLUTE,.033f,1,13,17,16,23,16,33,13,37,13,51,15,53,15,57,20,61,13);
            part(id,PLING,.046f,2,6,6,6,10,6,18,2,24,2,34,9,40,9,48,13,56,9,60,9);
        } else {
            part(id,KICK,.082f,58,0);
            part(id,HARP,.052f,2,13,6,11,22,11,34,13,50,8,58,6);
        }
    }
    static {
        harp("select",.11f,0,60,3,67,6,72,8,74,11,72,16,60,19,67,22,72,27,68,32,67,36,70,40,67,44,63);
        bass("select",0,36,16,36,32,39);
        for(String id:List.of("ready","intro","action")) {
            harp(id,id.equals("intro")?.115f:.085f,0,67,5,65,8,60,12,60,16,70,21,67,22,65,30,63,32,67);
            harp(id,.04f,2,60,6,67,10,60,14,67,18,56,22,63,26,56,30,56);
            if(!id.equals("action")) {
                bass(id,0,36,16,44,32,39);
                harp(id,.085f,36,67,40,63);
            }
        }
        harp("planted",.09f,0,63,2,70,4,67,8,65,10,62,12,60,15,62,20,67,25,65,28,60);
        harp("death",.08f,0,63,2,70,4,75,6,67,10,75,16,63,18,70,20,75,22,67);
        harp("round_ten",.085f,0,67,5,65,6,67,8,70,10,63,14,62,17,67,19,65,21,60,24,63,27,62,
             30,67,34,70,36,72,42,74,46,70,48,68,50,70,52,65,60,63,63,67,68,70,72,67,76,65);
        harp("bomb_ten",.09f,0,70,2,72,4,68,6,70,8,68,10,65,16,63,18,67,24,63,30,70,32,65,34,62,
             36,63,39,62,42,63,44,67,46,60,50,67,54,65,58,60,62,70,66,68,70,65,74,63,78,67);
        harp("loss",.11f,0,60,3,67,5,72,7,74,10,72,16,56,18,63,20,68,22,75,26,72,
             32,63,34,70,36,75,38,67,42,75,48,63,50,70,52,75,54,67,58,77);
        bass("loss",0,36,16,44,32,39,48,39);
        backing("win",true);
        harp("win",.15f,0,67,5,65,9,60,13,70,15,72,17,70,19,68,21,70);
        harp("win",.15f,23,65,26,65,29,63,31,70,33,67,36,67,40,63,44,67,47,70,49,67,52,67,
             54,68,55,65,57,63,59,62);
        anthem("mvp",false);
        anthem("mvp2",true);
        backing("final",false);
        harp("final",.12f,0,67,5,65,9,60,13,70,15,72,17,70,19,68,21,70,23,65,29,63,32,67,36,70,
             40,63,44,67,47,70,49,62,53,67,55,65,57,63,59,62,62,60,66,67,70,72);
        bass("final",62,36);
        tracks.replaceAll((id,list)->list.stream().sorted(Comparator.comparingInt(Note::millis)).toList());
    }
    public static List<Note> notes(String id) { return tracks.getOrDefault(id,List.of()); }
    private NevadaScore() {}
}
