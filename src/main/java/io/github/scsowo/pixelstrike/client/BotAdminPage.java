package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;

/** Profiles are shared. The CT/T purchase list only applies to defusal, including legacy rooms. */
enum BotAdminPage {
    PROFILES("aiProfiles"), BOARD("botBoard"), LEGACY("botPool");

    final String action;
    BotAdminPage(String action) {this.action=action;}

    static BotAdminPage entry(CompoundTag menu) {
        return PROFILES.available(menu)?PROFILES:weapons(menu);
    }

    static BotAdminPage weapons(CompoundTag menu) {
        if(RoomPage.settings(menu)!=RoomPage.ADMIN || !RoomPage.defusal(menu)) return null;
        if(menu.getBoolean("botBoard")) return BOARD;
        return menu.getBoolean("botPools")?LEGACY:null;
    }

    boolean available(CompoundTag menu) {
        if(this==PROFILES) return RoomPage.settings(menu)==RoomPage.ADMIN && menu.contains("profileRevision");
        return this==weapons(menu);
    }
}
