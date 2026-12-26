package io.github.scsowo.pixelstrike.demo;

import java.util.Objects;
import net.minecraft.nbt.CompoundTag;

/** One last full HUD per recipient. Clocks are corrected by the existing radar stream. */
final class HudSnapshot {
    private long sent;
    private CompoundTag state,board;

    boolean due(CompoundTag data,CompoundTag info,long now,boolean compact,boolean tv) {
        if(state!=null) {
            if(!compact) {
                if(!tv && state.equals(data)) return false;
            } else if(now>=sent && now-sent<40 && same(state,data,false) && same(board,info,true)) return false;
        }
        sent=now;
        state=data;
        board=info;
        return true;
    }

    private static boolean same(CompoundTag a,CompoundTag b,boolean board) {
        if(!a.getAllKeys().equals(b.getAllKeys())) return false;
        for(String key:a.getAllKeys()) {
            if(board) {
                if(key.equals("timerTicks") || key.equals("fuseFraction")) continue;
                if(key.equals("pauseTicks") && (a.getInt(key)>0)==(b.getInt(key)>0)) continue;
            } else {
                if(key.equals("board")) continue; // Compared separately, also for TV.
                if(key.equals("ticks") && (a.getInt(key)>0)==(b.getInt(key)>0)) continue;
            }
            if(!Objects.equals(a.get(key),b.get(key))) return false;
        }
        return true;
    }
}
