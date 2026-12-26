package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;

/** Public clock values only. Never include eligibility, team funds, reports or ballots in radar. */
public record HudClock(int remaining,int total,int pause,int pauseTotal,int buy) {
    public void write(CompoundTag radar) {
        radar.putIntArray("clock",new int[]{remaining,total,pause,pauseTotal,buy});
    }

    public static HudClock read(CompoundTag radar) {
        var parts=radar.getIntArray("clock");
        if(parts.length!=5 || parts[0]<0 || parts[1]<=0 || parts[2]<0 || parts[3]<0 || parts[4]<0) return null;
        return new HudClock(parts[0],parts[1],parts[2],parts[3],parts[4]);
    }

    // Only the full snapshot can start a new phase, open buying or change pause state.
    public boolean apply(CompoundTag board,CompoundTag store) {
        if(board.getInt("timerTotal")!=total || board.getInt("pauseTotal")!=pauseTotal
                || (board.getInt("pauseTicks")>0)!=(pause>0)) return false;
        board.putInt("timerTicks",remaining);
        if(pause>0) board.putInt("pauseTicks",pause);
        if(store!=null && store.getInt("ticks")>0) store.putInt("ticks",buy);
        return true;
    }
}
