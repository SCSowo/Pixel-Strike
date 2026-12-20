package io.github.scsowo.pixelstrike.demo;

import java.util.*;

public final class WatchRules {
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