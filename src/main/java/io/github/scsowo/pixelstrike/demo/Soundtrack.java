package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;
import java.util.List;

/** Values 0 and 1 occupy the same byte as the original Windward/Nevada flag. */
public enum Soundtrack {
    NEVADA("nevada",1), WINDWARD("windward",0), YOULIQI("youliqi",2);

    public static final List<Soundtrack> ALL=List.of(values());
    private static final List<Soundtrack> LEGACY=List.of(NEVADA,WINDWARD);
    public final String id;
    public final int code;

    Soundtrack(String id,int code) {this.id=id;this.code=code;}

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

    public static List<Soundtrack> choices(CompoundTag tag) {
        return tag.contains("musicKit") ? ALL : LEGACY;
    }

    public void write(CompoundTag tag) {
        tag.putBoolean("nevada",this!=WINDWARD);
        tag.putString("musicKit",id);
    }

    public static Soundtrack read(CompoundTag tag) {
        var kit=named(tag.getString("musicKit"));
        if(kit!=null) return kit;
        return tag.contains("nevada") && !tag.getBoolean("nevada") ? WINDWARD : NEVADA;
    }
}
