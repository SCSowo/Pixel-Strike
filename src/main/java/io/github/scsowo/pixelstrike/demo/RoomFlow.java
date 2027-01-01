package io.github.scsowo.pixelstrike.demo;

import java.util.*;

/** Tick-driven, independent of Minecraft. All seated humans must be ready before the host can start. */
final class RoomFlow {
    enum Phase { WAITING, SELECTING, COPYING, COUNTDOWN, PLAYING }
    record Rules(String mode,String preset,int t,int ct,Set<String> options) {
        Rules {options=Set.copyOf(options);}
    }
    record Roster(Map<Integer,UUID> seats,Set<UUID> humans,Rules rules) {
        Roster {
            seats=Map.copyOf(seats);
            humans=Set.copyOf(humans);
        }
        boolean valid() {
            return !humans.isEmpty() && seats.values().containsAll(humans)
                    && !rules.options().isEmpty();
        }
    }

    private final Set<UUID> ready=new HashSet<>();
    private Roster roster;
    private int deadline;
    private Phase phase=Phase.WAITING;
    private int selected;
    private String preset;

    Phase phase(){return phase;}
    boolean ready(UUID id){return ready.contains(id);}
    int selected(){return selected;}
    String preset(){return preset;}
    Set<UUID> players(){return roster==null?Set.of():roster.humans();}
    boolean locked(){return phase==Phase.COPYING || phase==Phase.COUNTDOWN || phase==Phase.PLAYING;}

    void reset() {
        phase=Phase.WAITING;
        ready.clear();
        selected=0;
        preset=null;
        roster=null;
    }

    void sync(Roster current) {
        if(phase!=Phase.PLAYING && !current.equals(roster)) {
            reset();
            roster=current;
        }
    }

    boolean setReady(UUID id,boolean value) {
        if(phase==Phase.PLAYING || !players().contains(id) || value && locked()) return false;
        if(value) ready.add(id);
        else {
            ready.remove(id);
            selected=0;
            preset=null;
        }
        phase=roster.valid() && ready.containsAll(players())?Phase.SELECTING:Phase.WAITING;
        return true;
    }

    boolean allowed(String id) {
        return phase==Phase.SELECTING && id!=null && roster.rules().options().contains(id);
    }
    boolean begin(int slot,String preset) {
        if(slot<1 || !allowed(preset)) return false;
        this.preset=preset;
        selected=slot;
        phase=Phase.COPYING;
        return true;
    }

    void tick(int now) {
        if(phase==Phase.COUNTDOWN && now-deadline>=0) phase=Phase.PLAYING;
    }

    void copied(int now) {
        if(phase!=Phase.COPYING) throw new IllegalStateException();
        deadline=now+100;
        phase=Phase.COUNTDOWN;
    }
}
