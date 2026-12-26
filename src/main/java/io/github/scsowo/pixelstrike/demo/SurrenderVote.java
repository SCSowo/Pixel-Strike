package io.github.scsowo.pixelstrike.demo;

import java.util.*;

/** One ballot per original team. Dead participants still vote, disconnected players do not. */
final class SurrenderVote {
    static final int DURATION=30*20;
    private final Map<UUID,Boolean> votes=new HashMap<>();
    private UUID initiator;
    private long deadline;
    private int revision,total,yes;

    record View(int id,int yes,int need,int total,int ticks,boolean mine,boolean voted) {}

    static int required(int players) {return (players*4+4)/5;}
    int yes() {return yes;}
    boolean voted(UUID id) {return votes.containsKey(id);}
    int revision() {return revision;}
    boolean active() {return deadline!=0;}
    int remaining(long now) {return (int)Math.max(0,deadline-now);}

    View view(UUID id,long now) {
        int ticks=remaining(now);
        if(!active() || ticks==0) return null;
        return new View(revision,yes,required(total),total,ticks,id.equals(initiator),voted(id));
    }

    void clear() {
        deadline=0;
        initiator=null;
        total=yes=0;
        votes.clear();
        revision++;
    }

    boolean update(Set<UUID> online,long now) {
        if(!active()) return false;
        if(votes.keySet().retainAll(online)) yes=Collections.frequency(votes.values(),true);
        if(now>=deadline || votes.isEmpty()) {
            clear();
            return false;
        }
        total=online.size();
        return yes>=required(total);
    }

    boolean cast(UUID id,Set<UUID> online,long now,int version,String action) {
        if(!online.contains(id) || version!=revision || voted(id)) return false;
        if(!active()) {
            if(!action.equals("start")) return false;
            initiator=id;
            deadline=now+DURATION;
            revision++;
        } else if(now>=deadline || !action.equals("yes") && !action.equals("no")) return false;
        total=online.size();
        boolean agree=!action.equals("no");
        votes.put(id,agree);
        if(agree) yes++;
        return true;
    }
}
