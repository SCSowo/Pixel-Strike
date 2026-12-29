package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import static io.github.scsowo.pixelstrike.client.RoomPage.*;

public final class RoomPageTest {
    public static void main(String[] args) {
        var menu=new CompoundTag();
        // Old servers have no personal settings, but operators must retain their tools.
        assert settings(menu)==ROOM;
        menu.putBoolean("op",true);
        assert settings(menu)==ADMIN && !movement(menu);
        assert !canSetLimits(menu) && LIMITS.refresh(menu)==ROOM;
        menu.putBoolean("op",false);
        menu.putBoolean("csMovement",false);
        assert settings(menu)==PERSONAL && !PERSONAL.managing();
        menu.putBoolean("csMovement",true);
        assert PERSONAL.refresh(menu)==PERSONAL && ROOM.refresh(menu)==ROOM;
        assert PERSONAL.back()==ROOM;
        menu.putBoolean("op",true);
        assert settings(menu)==ADMIN && ADMIN.managing() && MAP.managing();
        menu.putInt("tLimit",7);
        assert ADMIN.refresh(menu)==ADMIN;
        assert canSetLimits(menu) && LIMITS.refresh(menu)==LIMITS && LIMITS.back()==ROOM;
        assert ADMIN.settingsHome() && PERSONAL.settingsHome() && !LIMITS.settingsHome() && !MAP.settingsHome();
        assert LIMITS.managing() && settings(menu)==ADMIN;
        menu.putInt("slot",3);
        assert MAP.refresh(menu)==MAP && MAP.back()==ADMIN && ADMIN.back()==ROOM;
        menu.putBoolean("active",true);
        assert !canSetLimits(menu) && LIMITS.refresh(menu)==ROOM;
        assert settings(menu)==PERSONAL && PERSONAL.refresh(menu)==PERSONAL;
        assert !ADMIN.refresh(menu).managing() && !MAP.refresh(menu).managing();
        menu.putBoolean("active",false);
        assert PERSONAL.refresh(menu)==ADMIN;
        menu.putBoolean("op",false);
        assert MAP.refresh(menu)==PERSONAL && ADMIN.refresh(menu)==PERSONAL;
        assert !canSetLimits(menu) && LIMITS.refresh(menu)==ROOM;
        menu.remove("csMovement");
        assert PERSONAL.refresh(menu)==ROOM;
        System.out.println("Room settings, role changes, live polls and map navigation passed");
    }
}
