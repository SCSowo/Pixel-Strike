package io.github.scsowo.pixelstrike.demo;

import java.util.*;

final class MatchPause {
    static final int LIMIT=120*20, RESUME=3*20;
    // Stable team identity, independent of the current attacking side.
    private final Map<UUID,Boolean> missing=new LinkedHashMap<>();
    private final Set<Boolean> spent=new HashSet<>();
    private Boolean owner;
    private int remaining,soloBudget=LIMIT;
    void soloDisconnect(UUID id) {
        missing.put(id,true);
        owner=true;
        resuming=false;
        remaining=soloBudget;
    }
    void soloTick() {
        if(waiting()) soloBudget--;
        tick();
    }
    private boolean resuming;
    boolean active() {return owner!=null || resuming;}
    boolean waiting() {return owner!=null;}
    boolean absent(UUID id) {return missing.containsKey(id);}
    UUID first() {
        return missing.entrySet().stream().filter(e->e.getValue().equals(owner)).findFirst().orElseThrow().getKey();
    }
    int left() {return remaining;}
    void disconnect(UUID id,boolean attacker,boolean switched,RoundClock.Phase phase) {
        boolean team=attacker!=switched;
        missing.put(id,team);
        if(phase==RoundClock.Phase.READY) freeze();
    }
    void freeze() {
        if(owner!=null) return;
        for(boolean team:missing.values()) if(spent.add(team)) {
            resuming=false;
            owner=team;
            remaining=LIMIT;
            return;
        }
    }
    boolean reconnect(UUID id) {
        if(missing.remove(id)==null) return false;
        if(waiting() && !missing.containsValue(owner)) {
            owner=null;
            freeze();
            if(!active()) {resuming=true;remaining=RESUME;}
        }
        return true;
    }
    void tick() {
        if(!active() || --remaining>0) return;
        owner=null;
        resuming=false;
        freeze();
    }
}