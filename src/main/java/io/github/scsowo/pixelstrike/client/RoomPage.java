package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import java.util.List;

/** The gear opens one settings page. Only a pre-match operator gets its management controls. */
enum RoomPage {
    HOME, ROOM, PERSONAL, ADMIN, MAP;

    enum Tab { HOME, BATTLE, LOCKER, HISTORY, SETTINGS }
    private static final List<Tab> DIRECTORY=List.of(Tab.HOME,Tab.HISTORY);
    private static final List<Tab> DEFUSAL=List.of(Tab.HOME,Tab.BATTLE,Tab.LOCKER);
    private static final List<Tab> OTHER=List.of(Tab.HOME,Tab.BATTLE);
    private static final List<Tab> LIVE=List.of(Tab.BATTLE);
    private static final List<Tab> LEGACY=List.of(Tab.BATTLE,Tab.LOCKER,Tab.HISTORY);

    static boolean directory(CompoundTag data) {
        return data.getInt("roomId")>0 && data.contains("rooms",Tag.TAG_LIST);
    }

    static boolean defusal(CompoundTag data) {
        // A submitted preset takes effect before the mode is committed at the end of copying.
        return switch(data.getString("preset")) {
            case "competitive","casual" -> true;
            case "" -> data.getString("modeId").isEmpty() || "pixelstrike:defusal".equals(data.getString("modeId"));
            default -> false;
        };
    }

    static boolean inMatch(CompoundTag data) {
        if(data.getBoolean("watching")) return true;
        return data.getBoolean("active") && (data.contains("participant")
                ?data.getBoolean("participant"):data.contains("seat"));
    }

    static RoomPage entry(CompoundTag data) {
        return directory(data) && !inMatch(data)?HOME:ROOM;
    }

    static boolean locked(CompoundTag data) {
        return data.getBoolean("active") || switch(data.getString("roomPhase")) {
            case "COPYING","COUNTDOWN","PLAYING" -> true;
            default -> false;
        };
    }

    static List<Tab> tabs(CompoundTag data,boolean home) {
        if(!directory(data)) return data.getBoolean("active")?LIVE:LEGACY;
        if(inMatch(data)) return LIVE;
        if(home) return DIRECTORY;
        return defusal(data) && !locked(data)?DEFUSAL:OTHER;
    }

    static boolean movement(CompoundTag data) {
        return data.contains("csMovement",Tag.TAG_BYTE);
    }

    static RoomPage settings(CompoundTag data) {
        if(data.getBoolean("op") && !locked(data)) return ADMIN;
        return movement(data)?PERSONAL:ROOM;
    }

    static boolean canSetLimits(CompoundTag data) {
        return settings(data)==ADMIN && data.contains("tLimit");
    }

    boolean managing() {return this==ADMIN || this==MAP;}
    boolean settingsHome() {return this==PERSONAL || this==ADMIN;}

    RoomPage back() {return this==MAP?ADMIN:ROOM;}

    // Preserve the map editor across slot changes and ordinary server acknowledgements.
    RoomPage refresh(CompoundTag data) {
        if(this==HOME) return entry(data);
        if(this==ROOM) return ROOM;
        var settings=settings(data);
        return this==MAP && settings==ADMIN?MAP:settings;
    }
}
