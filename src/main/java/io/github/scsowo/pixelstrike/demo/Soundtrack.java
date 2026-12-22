package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;
import java.util.List;

/** Values 0 and 1 occupy the same byte as the original Windward/Nevada flag. */
public enum Soundtrack {
    NEVADA("nevada",1), WINDWARD("windward",0), YOULIQI("youliqi",2), RADCAT("radcat",3);

    public static final List<Soundtrack> ALL=List.of(values());
    private static final List<Soundtrack> LEGACY=List.of(NEVADA,WINDWARD);
    public final String id;
    public final int code;

    Soundtrack(String id,int code) {this.id=id;this.code=code;}

    static Soundtrack botAnthem(int skill) {return skill==3?YOULIQI:WINDWARD;}

    public static Soundtrack named(String id) {
        for(var kit:ALL) if(kit.id.equals(id)) return kit;
        return null;
    }

    public static Soundtrack decode(int code) {
        for(var kit:ALL) if(kit.code==code) return kit;
        return NEVADA;
    }

    public String titleKey() {return "pixelstrike.music."+id;}

    public String track(String cue) {
        return this==NEVADA ? cue : id+":"+cue;
    }

    public static List<BlockNote> score(String track) {
        int split=track.indexOf(':');
        if(split<0) return NevadaScore.notes(track);
        var kit=named(track.substring(0,split));
        if(kit==null) return List.of();
        String cue=track.substring(split+1);
        return switch(kit) {
            case YOULIQI -> YouliqiScore.notes(cue);
            case RADCAT -> RadCatScore.notes(cue);
            case WINDWARD,NEVADA -> List.of();
        };
    }

    public static List<Soundtrack> choices(CompoundTag tag) {
        if(!tag.contains("musicKit")) return LEGACY;
        // The first servers with a named kit supported only the first three scores.
        int count=tag.contains("musicCount")?tag.getInt("musicCount"):3;
        return ALL.subList(0,Math.max(LEGACY.size(),Math.min(count,ALL.size())));
    }

    public void write(CompoundTag tag) {
        tag.putBoolean("nevada",this!=WINDWARD);
        tag.putString("musicKit",id);
        tag.putByte("musicCount",(byte)ALL.size());
    }

    public static Soundtrack read(CompoundTag tag) {
        var kit=named(tag.getString("musicKit"));
        if(kit!=null) return kit;
        return tag.contains("nevada") && !tag.getBoolean("nevada") ? WINDWARD : NEVADA;
    }
}
