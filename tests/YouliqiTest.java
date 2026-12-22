package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import static io.github.scsowo.pixelstrike.demo.BlockNote.Voice.*;
import static io.github.scsowo.pixelstrike.demo.Soundtrack.*;

public class YouliqiTest {
    private static void score(String id) {
        var notes=YouliqiScore.notes(id);
        assert !notes.isEmpty() && notes.get(0).millis()==0 : id;
        assert YOULIQI.track(id).length()<=24 : id;
        var hits=new HashSet<String>();
        int last=-1;
        for(var n:notes) {
            assert last<=n.millis() && n.pitch()>=.5 && n.pitch()<=2 : id;
            assert n.gain()>0 && n.gain()<=.17f : id;
            assert hits.add(n.millis()+"/"+n.voice()+"/"+n.key()) : id+" "+n;
            int step=Math.round(n.millis()*128/15000f);
            assert n.millis()==Math.round(step*15000f/128) : id;
            last=n.millis();
        }
        assert last<10000;
        if(id.equals("intro") || id.equals("ready")) assert last<5000;
        if(id.endsWith("_ten")) assert last>=9000;
        if(id.startsWith("mvp")) {
            assert last>=7000 && last<(RoundClock.END-14)*50;
            var voices=EnumSet.noneOf(BlockNote.Voice.class);
            notes.forEach(n->voices.add(n.voice()));
            assert voices.containsAll(List.of(BASS,KICK,BIT,PLING,FLUTE));
        }
        try {
            notes.clear();
            throw new AssertionError("mutable "+id);
        } catch(UnsupportedOperationException expected) {}
    }

    private static void selection() {
        var tag=new CompoundTag();
        assert MusicKit.readSaved(tag)==NEVADA;
        tag.putBoolean("pixelstrike:windward",true);
        assert MusicKit.readSaved(tag)==WINDWARD;
        tag.putString("pixelstrike:music","unknown");
        assert MusicKit.readSaved(tag)==WINDWARD;
        tag.putBoolean("nevada",false);
        assert Soundtrack.read(tag)==WINDWARD && !choices(tag).contains(YOULIQI);
        assert decode(0)==WINDWARD && decode(1)==NEVADA && decode(2)==YOULIQI;
        assert decode(255)==NEVADA && named("youliqi:mvp")==null;
        assert NEVADA.track("mvp").equals("mvp") && WINDWARD.track("MVP").equals("windward:MVP");
        for(int i=0;i<3;i++) assert Soundtrack.botAnthem(i)==WINDWARD;
        assert Soundtrack.botAnthem(3)==YOULIQI;
        for(String cue:java.util.List.of("mvp","mvp2"))
            assert !Soundtrack.score(Soundtrack.botAnthem(3).track(cue)).isEmpty();
        assert YOULIQI.track("mvp2").equals("youliqi:mvp2");
        for(var kit:Soundtrack.ALL) {
            tag.putString("pixelstrike:music",kit.id);
            assert MusicKit.readSaved(tag)==kit;
            kit.write(tag);
            assert choices(tag).contains(kit) && Soundtrack.read(tag)==kit;
            assert tag.getBoolean("nevada")==(kit!=WINDWARD);
            assert named(kit.id)==kit && decode(kit.code)==kit;
        }
    }

    public static void main(String[] args) {
        selection();
        for(var cue:KitScore.Cue.values()) score(cue.name().toLowerCase(Locale.ROOT));
        score("select");
        score("mvp2");
        assert !YouliqiScore.notes("mvp").equals(YouliqiScore.notes("mvp2"));
        assert YouliqiScore.notes("").isEmpty() && YouliqiScore.notes("bad").isEmpty();
        var pickup=YouliqiScore.notes("action").stream().filter(n->n.voice()==PLING)
                .limit(4).map(BlockNote::millis).toList();
        assert pickup.equals(List.of(0,234,469,586)) : pickup;
        System.out.println("Youliqi score, timing, kit selection and legacy data passed");
    }
}
