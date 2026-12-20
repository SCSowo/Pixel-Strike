package io.github.scsowo.pixelstrike.demo;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.world.entity.player.Player;
import java.util.*;
import static io.github.scsowo.pixelstrike.demo.KitScore.Cue.*;

/** One part per listener. Replacing a part also discards all its unsent notes. */
public final class MusicKit {
    private static final Map<ServerPlayer,Part> playing=new IdentityHashMap<>();
    private static final class Part {
        final KitScore.Cue cue;
        final boolean preview;
        int age,index;
        Part(KitScore.Cue cue,boolean preview) { this.cue=cue; this.preview=preview; }
    }
    public static int preview(ServerPlayer p,KitScore.Cue cue) {
        if(RoundDemo.participant(p)) return 0;
        if(cue==null) stop(p);
        else if(nevada(p)) track(p,cue.name().toLowerCase(Locale.ROOT));
        else windward(p,cue,true);
        return 1;
    }
    private static final String KEY="pixelstrike:windward";
    public static boolean nevada(ServerPlayer p) {
        return !p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(KEY);
    }
    public static int select(ServerPlayer p,boolean nevada) {
        if(RoundDemo.participant(p)) return 0;
        var data=p.getPersistentData();
        var saved=data.getCompound(Player.PERSISTED_NBT_TAG);
        saved.putBoolean(KEY,!nevada);
        data.put(Player.PERSISTED_NBT_TAG,saved);
        return preview(p,MVP);
    }
    public static int second(ServerPlayer p) {
        if(RoundDemo.participant(p)) return 0;
        track(p,"mvp2");
        return 1;
    }
    public static void team(ServerPlayer p) { if(nevada(p)) track(p,"select"); }
    private static void track(ServerPlayer p,String name) {
        playing.remove(p);
        ArenaPackets.send(p,new ArenaPackets.Music(name));
    }
    private static void windward(ServerPlayer p,KitScore.Cue cue,boolean preview) {
        // Tell the client how long to keep vanilla music clear of server-sent notes.
        track(p,"windward:"+cue.name());
        playing.put(p,new Part(cue,preview));
    }
    static void stop(ServerPlayer p) { track(p,""); }
    static void play(ServerPlayer p,KitScore.Cue cue) {
        if(nevada(p)) track(p,cue.name().toLowerCase(Locale.ROOT));
        else windward(p,cue,false);
    }
    static void anthem(ServerPlayer p,boolean useNevada,boolean alternate) {
        if(useNevada) track(p,alternate?"mvp2":"mvp");
        else windward(p,MVP,false);
    }
    static void clearMatch() { playing.values().removeIf(part->!part.preview); }
    public static void clear() { playing.clear(); }
    public static void tick() {
        var it=playing.entrySet().iterator();
        while(it.hasNext()) {
            var entry=it.next();
            var p=entry.getKey();
            var part=entry.getValue();
            if(p.isRemoved() || part.preview==RoundDemo.participant(p)) { it.remove(); continue; }
            if(!part.preview && RoundDemo.paused()) continue;
            var notes=KitScore.notes(part.cue);
            while(part.index<notes.size() && notes.get(part.index).tick()<=part.age) {
                var n=notes.get(part.index++);
                var sound=switch(n.voice()) {
                    case HARP -> SoundEvents.NOTE_BLOCK_HARP;
                    case BELL -> SoundEvents.NOTE_BLOCK_BELL;
                    case BASS -> SoundEvents.NOTE_BLOCK_BASS;
                    case FLUTE -> SoundEvents.NOTE_BLOCK_FLUTE;
                    case KICK -> SoundEvents.NOTE_BLOCK_BASEDRUM;
                    case SNARE -> SoundEvents.NOTE_BLOCK_SNARE;
                    case HAT -> SoundEvents.NOTE_BLOCK_HAT;
                };
                p.playNotifySound(sound.value(),SoundSource.RECORDS,n.gain(),n.pitch());
            }
            part.age++;
            if(part.index==notes.size()) it.remove();
        }
    }
    private MusicKit() {}
}
