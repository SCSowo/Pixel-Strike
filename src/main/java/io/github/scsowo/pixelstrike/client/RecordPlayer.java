package io.github.scsowo.pixelstrike.client;

import net.minecraft.Util;
import io.github.scsowo.pixelstrike.demo.BlockNote;
import io.github.scsowo.pixelstrike.demo.KitScore;
import io.github.scsowo.pixelstrike.demo.Soundtrack;
import io.github.scsowo.pixelstrike.demo.YouliqiScore;
import io.github.scsowo.pixelstrike.demo.NevadaScore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import java.util.*;

public final class RecordPlayer {
    private static List<BlockNote> notes=List.of();
    private static final List<SimpleSoundInstance> active=new ArrayList<>();
    private static final RandomSource random=RandomSource.create();
    private static int index;
    private static long last,elapsed,quietUntil;
    private static boolean cleared;
    private static ClientLevel world;
    public static void play(String track) {
        var mc=Minecraft.getInstance();
        active.forEach(mc.getSoundManager()::stop);
        active.clear();
        String prefix=Soundtrack.YOULIQI.track("");
        notes=track.startsWith(prefix) ? YouliqiScore.notes(track.substring(prefix.length())) : NevadaScore.notes(track);
        quietUntil=0;
        cleared=false;
        if(!notes.isEmpty()) quietUntil=notes.get(notes.size()-1).millis()+1000L;
        else for(var cue:KitScore.Cue.values()) {
            if(!track.equals(Soundtrack.WINDWARD.track(cue.name()))) continue;
            var score=KitScore.notes(cue);
            quietUntil=score.get(score.size()-1).tick()*50L+1000L;
            break;
        }
        index=0;
        elapsed=0;
        last=Util.getMillis();
        world=mc.level;
        makeRoom(mc);
    }
    private static void makeRoom(Minecraft mc) {
        if(world==null || elapsed>=quietUntil || mc.options.getSoundSourceVolume(SoundSource.RECORDS)<=0
                || mc.options.getSoundSourceVolume(SoundSource.MASTER)<=0) return;
        var music=mc.getMusicManager();
        // stopPlaying adds five seconds to the music timer even when idle.
        if(!cleared || music.isPlayingMusic(mc.getSituationalMusic())) {
            music.stopPlaying();
            cleared=true;
        }
    }
    public static void frame() {
        var mc=Minecraft.getInstance();
        if(world!=mc.level) play("");
        if(world==null || elapsed>=quietUntil) return;
        long now=Util.getMillis();
        if(!mc.isPaused()) elapsed+=now-last;
        last=now;
        if(mc.isPaused()) return;
        makeRoom(mc);
        if(index>=notes.size()) return;
        var manager=mc.getSoundManager();
        while(index<notes.size() && notes.get(index).millis()<=elapsed) {
            var note=notes.get(index++);
            if(elapsed-note.millis()>110) continue; // skip stale hits after a stalled frame
            var sound=switch(note.voice()) {
                case HARP -> SoundEvents.NOTE_BLOCK_HARP;
                case PLING -> SoundEvents.NOTE_BLOCK_PLING;
                case FLUTE -> SoundEvents.NOTE_BLOCK_FLUTE;
                case BASS -> SoundEvents.NOTE_BLOCK_BASS;
                case KICK -> SoundEvents.NOTE_BLOCK_BASEDRUM;
                case SNARE -> SoundEvents.NOTE_BLOCK_SNARE;
                case HAT -> SoundEvents.NOTE_BLOCK_HAT;
                case BIT -> SoundEvents.NOTE_BLOCK_BIT;
                case GUITAR -> SoundEvents.NOTE_BLOCK_GUITAR;
            };
            var instance=new SimpleSoundInstance(sound.value().getLocation(),SoundSource.RECORDS,
                    note.gain(),note.pitch(),random,false,0,SoundInstance.Attenuation.NONE,0,0,0,true);

            active.add(instance);
            manager.play(instance);
        }

    }
}
