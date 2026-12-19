package io.github.scsowo.pixelstrike.demo;

import java.util.*;

final class MatchPause {
    static final int LIMIT=120*20, RESUME=3*20;
    private final Set<UUID> missing=new LinkedHashSet<>();
    private int budget=LIMIT, countdown;
    boolean active() { return countdown>0; }
    boolean waiting() { return !missing.isEmpty(); }
    UUID first() { return missing.iterator().next(); }
    int left() { return waiting()?budget:countdown; }
    void disconnect(UUID id) {
        missing.add(id);
        countdown=RESUME;
    }
    void reconnect(UUID id) { missing.remove(id); }
    // Only time spent waiting counts against the shared reconnect budget.
    boolean expired() {
        if (!active()) return false;
        if (waiting()) return --budget==0;
        countdown--;
        return false;
    }
}
