package io.github.scsowo.pixelstrike.demo;

import java.util.*;

public final class WatchRules {
    static boolean refresh(int previousTarget,int target,boolean previousPassive,boolean passive,long age) {
        return previousTarget!=target || previousPassive!=passive || age>=10 || age<0;
    }
    public static int remainingMs(int duration,int elapsed,float sinceUpdate,boolean paused) {
        // The server alone completes a plant or defuse, even if a packet stalls.
        float delta=paused?0:Math.max(0,Math.min(4,sinceUpdate));
        return Math.max(1,(int)Math.ceil((duration-elapsed-delta)*50));
    }
    public static double zoomFov(double base,float magnification,float progress) {
        if(!Float.isFinite(magnification) || !Float.isFinite(progress) || magnification<=1 || progress<=0) return base;
        double factor=1+(magnification-1)*Math.min(1,progress);
        return Math.toDegrees(2*Math.atan(Math.tan(Math.toRadians(base)*.5)/factor));
    }
    // Time spent watching the bomb or a surviving teammate must not consume replay frames.
    static int replayFrame(Map<UUID,Long> starts,UUID viewer,long now,int frames) {
        if(frames<=0) {
            starts.remove(viewer);
            return -1;
        }
        long elapsed=now-starts.computeIfAbsent(viewer,k->now);
        return (int)Math.max(0,Math.min(frames-1,elapsed));
    }
    static UUID choose(UUID viewer, UUID current, int direction, Map<UUID,Boolean> teams, Set<UUID> alive) {
        Boolean side=teams.get(viewer);
        if(side==null) return null;
        var choices=teams.keySet().stream().filter(id->!id.equals(viewer) && side.equals(teams.get(id))
                && alive.contains(id)).toList();
        if(choices.isEmpty()) return null;
        int i=current==null ? -1 : choices.indexOf(current);
        return choices.get(i<0 ? 0 : Math.floorMod(i+Integer.signum(direction),choices.size()));
    }
}