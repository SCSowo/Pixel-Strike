package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** The gear opens one settings page. Only a pre-match operator gets its management controls. */
enum RoomPage {
    ROOM, PERSONAL, ADMIN, MAP;

    static boolean movement(CompoundTag data) {
        return data.contains("csMovement",Tag.TAG_BYTE);
    }

    static RoomPage settings(CompoundTag data) {
        if(data.getBoolean("op") && !data.getBoolean("active")) return ADMIN;
        return movement(data)?PERSONAL:ROOM;
    }

    boolean managing() {return this==ADMIN || this==MAP;}

    RoomPage back() {return this==MAP?ADMIN:ROOM;}

    // Preserve the map editor across slot changes and ordinary server acknowledgements.
    RoomPage refresh(CompoundTag data) {
        if(this==ROOM) return ROOM;
        var settings=settings(data);
        return this==MAP && settings==ADMIN?MAP:settings;
    }
}
