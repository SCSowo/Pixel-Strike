package io.github.scsowo.pixelstrike.demo;

import java.util.*;

public final class WatchRules {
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