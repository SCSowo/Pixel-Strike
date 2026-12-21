package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import static io.github.scsowo.pixelstrike.demo.BlockNote.Voice.*;
import static io.github.scsowo.pixelstrike.demo.Soundtrack.*;

public class RadCatTest {
    private static void checkCue(String id) {
        String track=RADCAT.track(id);
        var notes=Soundtrack.score(track);
        assert track.length()<=24 && notes.equals(RadCatScore.notes(id)) : id;
        assert !notes.isEmpty() && notes.get(0).millis()==0 : id;
        var hits=new HashSet<String>();
        var voices=EnumSet.noneOf(BlockNote.Voice.class);
        int last=-1;
        for(var n:notes) {
            assert n.millis()>=last && n.millis()%100==0 : id+" "+n;
            assert n.pitch()>=.5 && n.pitch()<=2 && n.gain()>0 && n.gain()<=.17f : id;
            assert hits.add(n.millis()+"/"+n.voice()+"/"+n.key()) : id+" "+n;
            voices.add(n.voice());
            last=n.millis();
        }
        assert last<10000 : id;
        if(id.equals("intro") || id.equals("ready")) assert last<5000;
        if(id.equals("death")) assert last<=1000;
        if(id.endsWith("_ten")) {
            assert last>=9000;
            assert Collections.disjoint(voices,List.of(BELL,KICK,SNARE,HAT));
        }
        if(id.startsWith("mvp")) {
            assert last>=7000 && last<(RoundClock.END-14)*50;
            assert voices.containsAll(List.of(FLUTE,BELL,HARP,PLING,BASS,KICK));
        }
        try {
            notes.clear();
            throw new AssertionError("mutable "+id);
        } catch(UnsupportedOperationException expected) {}
    }

    private static void selection() {
        var tag=new CompoundTag();
        assert choices(tag).equals(List.of(NEVADA,WINDWARD));
        tag.putString("musicKit","youliqi");
        assert choices(tag).equals(List.of(NEVADA,WINDWARD,YOULIQI));
        RADCAT.write(tag);
        assert Soundtrack.read(tag)==RADCAT && choices(tag).equals(ALL);
        assert RADCAT.code==3 && decode(3)==RADCAT && named("radcat")==RADCAT;
        tag.putString("pixelstrike:music","radcat");
        assert MusicKit.readSaved(tag)==RADCAT;
        tag.putInt("musicCount",999);
        assert choices(tag).equals(ALL);
        tag.putInt("musicCount",-1);
        assert choices(tag).equals(List.of(NEVADA,WINDWARD));
        assert score("mvp").equals(NevadaScore.notes("mvp"));
        assert score("youliqi:mvp").equals(YouliqiScore.notes("mvp"));
        for(String track:List.of("","radcat:","bad:mvp","radcat:bad","windward:MVP"))
            assert score(track).isEmpty() : track;
    }

    public static void main(String[] args) {
        selection();
        for(var cue:KitScore.Cue.values()) checkCue(cue.name().toLowerCase(Locale.ROOT));
        checkCue("select");
        checkCue("mvp2");
        var hook=score("radcat:mvp").stream().filter(n->n.voice()==PLING).limit(5).map(BlockNote::key).toList();
        assert hook.equals(List.of(12,14,17,17,17)) : hook;
        var pickup=score("radcat:mvp2").stream().filter(n->n.voice()==PLING).limit(5).map(BlockNote::millis).toList();
        assert pickup.equals(List.of(0,400,800,1100,1400)) : pickup;
        System.out.println("RadCat score, timing, cue routing and kit compatibility passed");
    }
}
