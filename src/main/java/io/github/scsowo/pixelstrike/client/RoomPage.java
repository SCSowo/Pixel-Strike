package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** The gear opens one settings page. Only a pre-match operator gets its management controls. */
enum RoomPage {
    ROOM, PERSONAL, ADMIN, MAP, LIMITS;

    static boolean movement(CompoundTag data) {
        return data.contains("csMovement",Tag.TAG_BYTE);
    }

    static RoomPage settings(CompoundTag data) {
        if(data.getBoolean("op") && !data.getBoolean("active")) return ADMIN;
        return movement(data)?PERSONAL:ROOM;
    }

    static boolean canSetLimits(CompoundTag data) {
        return settings(data)==ADMIN && data.contains("tLimit");
    }

    boolean managing() {return this==ADMIN || this==MAP || this==LIMITS;}
    boolean settingsHome() {return this==PERSONAL || this==ADMIN;}

    RoomPage back() {return this==MAP?ADMIN:ROOM;}

    // Preserve the map editor across slot changes and ordinary server acknowledgements.
    RoomPage refresh(CompoundTag data) {
        if(this==ROOM) return ROOM;
        if(this==LIMITS) return canSetLimits(data)?LIMITS:ROOM;
        var settings=settings(data);
        return this==MAP && settings==ADMIN?MAP:settings;
    }
}
