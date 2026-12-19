package io.github.scsowo.pixelstrike.demo;

import java.util.*;

/** Windward Bell / 风曳晚钟. 120 BPM, 10 ticks per beat. Pitches are note-block indices. */
public final class KitScore {
    public enum Cue { INTRO, READY, ACTION, PLANTED, ROUND_TEN, BOMB_TEN, WIN, LOSS, MVP, FINAL, DEATH }
    public enum Voice { HARP, BASS, BELL, FLUTE, KICK, SNARE, HAT }
    public record Note(int tick,Voice voice,int key,float gain) {
        public float pitch() { return (float)Math.pow(2,(key-12)/12.0); }
    }
    private static final Map<Cue,List<Note>> tracks=new EnumMap<>(Cue.class);
    private static void line(Cue cue,Voice voice,float gain,int offset,int step,int... keys) {
        var notes=tracks.computeIfAbsent(cue,k->new ArrayList<>());
        for(int k:keys) {
            if(k>=0) notes.add(new Note(offset,voice,k,gain));
            offset+=step;
        }
    }
    public static List<Note> notes(Cue cue) { return tracks.get(cue); }
    static {
        // D, A, B, F# motif, with an answering phrase in the anthem.
        var intro=Cue.INTRO;
        line(intro,Voice.BASS,.32f,0,20,8,3,5,10);
        line(intro,Voice.HARP,.32f,0,5,8,15,17,12,10,15,19,15,12,17,20,17,10,15,17,22);
        line(intro,Voice.BELL,.16f,0,10,8,-1,3,5,12,10,5,8);
        line(intro,Voice.FLUTE,.18f,40,10,17,15,10,8);
        line(Cue.READY,Voice.HARP,.24f,0,5,8,15,17,12,-1,10,12,15,8);
        line(Cue.READY,Voice.BASS,.26f,0,20,8,3,8);
        line(Cue.READY,Voice.BELL,.12f,0,20,8,5,3);
        line(Cue.ACTION,Voice.KICK,.30f,0,5,10,10);
        line(Cue.ACTION,Voice.HARP,.36f,0,3,8,12,15,20);
        line(Cue.ACTION,Voice.BELL,.16f,9,1,8);
        line(Cue.PLANTED,Voice.BASS,.30f,0,10,5,5,1,3);
        line(Cue.PLANTED,Voice.HARP,.28f,0,5,5,12,17,-1,13,12,10,5);
        line(Cue.PLANTED,Voice.BELL,.13f,0,15,5,1,3);
        // Offbeat bass leaves the objective's own tick audible.
        for(int bar=0;bar<5;bar++) {
            int t=bar*40;
            int root=new int[]{5,1,8,3,5}[bar];
            line(Cue.ROUND_TEN,Voice.BASS,.21f,t,10,root,-1,root,root+7);
            line(Cue.ROUND_TEN,Voice.HARP,.18f,t,5,root+12,-1,root+7,root+12,-1,root+7,root+12,-1);
            line(Cue.BOMB_TEN,Voice.BASS,.24f,t+2,5,root,root+7,-1,root+12,root,root+7,-1,root+7);
            line(Cue.BOMB_TEN,Voice.KICK,.21f,t+2,10,10,-1,10,bar>=3?10:-1);
            line(Cue.BOMB_TEN,Voice.HARP,.20f,t+7,10,17,15,13,bar==4?17:12);
        }
        line(Cue.DEATH,Voice.HARP,.17f,0,4,12,10,5);
        line(Cue.WIN,Voice.HARP,.33f,0,3,8,12,15,20);
        line(Cue.WIN,Voice.BASS,.30f,0,1,8);
        line(Cue.LOSS,Voice.HARP,.28f,0,3,17,15,12,10);
        line(Cue.LOSS,Voice.BASS,.27f,0,1,3);
        var m=Cue.MVP;
        line(m,Voice.BASS,.38f,0,10,8,15,3,10,5,12,1,8,3,10,8);
        line(m,Voice.HARP,.39f,0,5,8,15,17,12,-1,10,12,15,17,20,17,15,13,12,8,10,12,-1,15,17,20);
        line(m,Voice.FLUTE,.24f,0,10,20,17,15,12,17,-1,20,17,15,10,8);
        line(m,Voice.BELL,.16f,0,20,8,3,5,1,3,8);
        line(m,Voice.KICK,.32f,0,5,10,-1,-1,10,10,-1,-1,-1,10,-1,-1,10,10,-1,-1,10,10,-1,10,-1,10);
        line(m,Voice.SNARE,.16f,10,20,12,12,12,12,12);
        line(m,Voice.HAT,.11f,5,10,14,12,14,12,14,12,14,12,14,12);
        line(Cue.FINAL,Voice.HARP,.29f,0,5,20,15,12,8);
        line(Cue.FINAL,Voice.BELL,.16f,15,1,8);
        line(Cue.FINAL,Voice.BASS,.30f,15,1,8);
        tracks.replaceAll((cue,list)->list.stream().sorted(Comparator.comparingInt(Note::tick)).toList());
    }
    private KitScore() {}
}
