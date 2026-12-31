package io.github.scsowo.pixelstrike.demo;

import java.util.*;

/** Tick-driven, independent of Minecraft. All seated humans must be ready before the host can start. */
final class RoomFlow {
    enum Phase { WAITING, SELECTING, COPYING, COUNTDOWN, PLAYING }
    enum Mode {
        DEFUSAL("pixelstrike:defusal");
        final String id;
        Mode(String id) {this.id=id;}
        boolean supports(Map<Integer,UUID> seats) {
            return switch(this) {
                case DEFUSAL -> seats.keySet().stream().anyMatch(MatchSeats::attacker)
                        && seats.keySet().stream().anyMatch(i->!MatchSeats.attacker(i));
            };
        }
    }
    record Rules(Mode mode,boolean casual,int t,int ct) {}
    record Roster(Map<Integer,UUID> seats,Set<UUID> humans,Rules rules) {
        Roster {
            seats=Map.copyOf(seats);
            humans=Set.copyOf(humans);
        }
        boolean valid() {
            return !humans.isEmpty() && seats.values().containsAll(humans)
                    && rules.mode().supports(seats);
        }
    }

    private final Set<UUID> ready=new HashSet<>();
    private Roster roster;
    private int deadline;
    private Phase phase=Phase.WAITING;
    private int selected;
    private boolean casual;

    Phase phase(){return phase;}
    boolean ready(UUID id){return ready.contains(id);}
    int selected(){return selected;}
    boolean casual(){return casual;}
    Set<UUID> players(){return roster==null?Set.of():roster.humans();}
    boolean locked(){return phase==Phase.COPYING || phase==Phase.COUNTDOWN || phase==Phase.PLAYING;}

    void reset() {
        phase=Phase.WAITING;
        ready.clear();
        selected=0;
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
        }
        phase=roster.valid() && ready.containsAll(players())?Phase.SELECTING:Phase.WAITING;
        return true;
    }

    boolean begin(int slot,boolean casual) {
        if(phase!=Phase.SELECTING || slot<1 || slot>Arena.SLOTS) return false;
        long attackers=roster.seats().keySet().stream().filter(MatchSeats::attacker).count();
        int limit=casual?MatchSeats.CASUAL:MatchSeats.COMPETITIVE;
        if(attackers>limit || roster.seats().size()-attackers>limit) return false;
        this.casual=casual;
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
