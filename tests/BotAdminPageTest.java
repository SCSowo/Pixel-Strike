package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import static io.github.scsowo.pixelstrike.client.BotAdminPage.*;

public final class BotAdminPageTest {
    private static void check(CompoundTag menu,BotAdminPage first,BotAdminPage guns) {
        assert entry(menu)==first : menu;
        assert weapons(menu)==guns : menu;
        assert PROFILES.available(menu)==(first==PROFILES) : menu;
        assert BOARD.available(menu)==(guns==BOARD) : menu;
        assert LEGACY.available(menu)==(guns==LEGACY) : menu;
    }

    public static void main(String[] args) {
        var menu=new CompoundTag();
        check(menu,null,null);
        menu.putBoolean("op",true);
        check(menu,null,null);

        // Old servers advertise only the pool editor and omit room mode fields.
        menu.putBoolean("botPools",true);
        check(menu,LEGACY,LEGACY);
        menu.putBoolean("botBoard",true);
        check(menu,BOARD,BOARD);
        menu.remove("botPools");
        check(menu,BOARD,BOARD);
        menu.putBoolean("botBoard",false);
        menu.putBoolean("botPools",false);
        check(menu,null,null);

        // Revision zero already enables profiles. Only one gun editor may be open.
        menu.putInt("profileRevision",0);
        check(menu,PROFILES,null);
        menu.putBoolean("botPools",true);
        check(menu,PROFILES,LEGACY);
        menu.putBoolean("botBoard",true);
        check(menu,PROFILES,BOARD);

        // A submitted preset can precede the matching mode ID in a poll.
        menu.putString("modeId","pixelstrike:defusal");
        menu.putString("preset","ffa");
        check(menu,PROFILES,null);
        menu.putString("modeId","pixelstrike:ffa");
        menu.remove("preset");
        check(menu,PROFILES,null);
        menu.remove("profileRevision");
        check(menu,null,null);
        menu.putBoolean("botBoard",false);
        check(menu,null,null);
        menu.putString("preset","casual");
        check(menu,LEGACY,LEGACY);
        menu.putString("preset","competitive");
        menu.putInt("profileRevision",7);
        menu.putBoolean("botBoard",true);
        check(menu,PROFILES,BOARD);

        // Permission and match locks override capability flags retained by a stale menu.
        menu.putBoolean("csMovement",true);
        menu.putBoolean("op",false);
        check(menu,null,null);
        menu.putBoolean("op",true);
        menu.putString("roomPhase","SELECTING");
        check(menu,PROFILES,BOARD);
        for(String phase:new String[]{"COPYING","COUNTDOWN","PLAYING"}) {
            menu.putString("roomPhase",phase);
            check(menu,null,null);
        }
        menu.remove("roomPhase");
        menu.putBoolean("active",true);
        check(menu,null,null);
        menu.putBoolean("botBoard",false);
        check(menu,null,null);
        menu.putBoolean("active",false);
        check(menu,PROFILES,LEGACY);
        System.out.println("AI management entry, mode changes, permissions and legacy fallback passed");
    }
}
