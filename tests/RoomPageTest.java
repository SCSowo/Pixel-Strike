package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import java.util.List;
import static io.github.scsowo.pixelstrike.client.RoomPage.*;

public final class RoomPageTest {
    public static void main(String[] args) {
        var menu=new CompoundTag();
        assert entry(menu)==ROOM;
        assert tabs(menu,false).equals(List.of(Tab.BATTLE,Tab.LOCKER,Tab.HISTORY));
        // Old servers have no personal settings, but operators must retain their tools.
        assert settings(menu)==ROOM;
        menu.putBoolean("op",true);
        assert settings(menu)==ADMIN && !movement(menu);
        assert !canSetLimits(menu);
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
        assert canSetLimits(menu);
        assert ADMIN.settingsHome() && PERSONAL.settingsHome() && !MAP.settingsHome();
        assert settings(menu)==ADMIN;
        menu.putInt("slot",3);
        assert MAP.refresh(menu)==MAP && MAP.back()==ADMIN && ADMIN.back()==ROOM;
        menu.putBoolean("active",true);
        assert !canSetLimits(menu);
        assert settings(menu)==PERSONAL && PERSONAL.refresh(menu)==PERSONAL;
        assert !ADMIN.refresh(menu).managing() && !MAP.refresh(menu).managing();
        menu.putBoolean("active",false);
        assert PERSONAL.refresh(menu)==ADMIN;
        menu.putBoolean("op",false);
        assert MAP.refresh(menu)==PERSONAL && ADMIN.refresh(menu)==PERSONAL;
        assert !canSetLimits(menu);
        menu.remove("csMovement");
        assert PERSONAL.refresh(menu)==ROOM;
        menu.putInt("roomId",1);
        menu.put("rooms",new ListTag());
        menu.putString("modeId","pixelstrike:defusal");
        menu.putString("preset","competitive");
        assert entry(menu)==HOME && HOME.refresh(menu)==HOME;
        assert tabs(menu,true).equals(List.of(Tab.HOME,Tab.HISTORY));
        assert tabs(menu,false).equals(List.of(Tab.HOME,Tab.BATTLE,Tab.LOCKER));
        menu.putString("preset","casual");
        assert defusal(menu);
        menu.putString("preset","ffa");
        assert !defusal(menu) && tabs(menu,false).equals(List.of(Tab.HOME,Tab.BATTLE));
        menu.putString("modeId","pixelstrike:ffa");
        menu.putString("preset","competitive");
        menu.putString("roomPhase","COPYING");
        assert defusal(menu) && !tabs(menu,false).contains(Tab.LOCKER);
        menu.putBoolean("active",true);
        menu.putString("roomPhase","PLAYING");
        menu.putBoolean("participant",false);
        assert entry(menu)==HOME && tabs(menu,true).contains(Tab.HISTORY);
        menu.putBoolean("participant",true);
        assert entry(menu)==ROOM && HOME.refresh(menu)==ROOM;
        assert tabs(menu,true).equals(List.of(Tab.BATTLE));
        menu.putBoolean("participant",false);
        menu.putBoolean("watching",true);
        assert entry(menu)==ROOM && tabs(menu,false).equals(List.of(Tab.BATTLE));
        menu.putBoolean("watching",false);
        menu.remove("participant");
        menu.putInt("seat",0);
        assert entry(menu)==ROOM;
        System.out.println("Room settings, role changes, live polls and map navigation passed");
    }
}
