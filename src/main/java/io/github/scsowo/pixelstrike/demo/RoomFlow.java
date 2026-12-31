package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import java.util.random.RandomGenerator;

/** Tick-driven, independent of Minecraft. Only seated humans are voters. */
final class RoomFlow {
    enum Phase { WAITING, VOTING, COPYING, COUNTDOWN, PLAYING }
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
    private final Map<UUID,Integer> votes=new HashMap<>();
    private List<Integer> choices=List.of();
    private Roster roster;
    private int deadline;
    private Phase phase=Phase.WAITING;
    private int selected;
    Phase phase(){return phase;}
    boolean ready(UUID id){return ready.contains(id);}
    int count(int slot){return Collections.frequency(votes.values(),slot);}
    int mine(UUID id){return votes.getOrDefault(id,0);}
    int selected(){return selected;}
    int seconds(int now){return Math.max(0,(deadline-now+19)/20);}
    Set<UUID> voters(){return roster==null?Set.of():roster.humans();}
    List<Integer> choices(){return choices;}

    void reset() {
        phase=Phase.WAITING;
        ready.clear();
        votes.clear();
        selected=0;
        choices=List.of();
        roster=null;
    }

    void sync(Roster current) {
        if(phase!=Phase.PLAYING && !current.equals(roster)) {
            reset();
            roster=current;
        }
    }

    boolean setReady(UUID id,boolean value) {
        if(phase==Phase.PLAYING || !voters().contains(id)) return false;
        if(!value) {
            ready.remove(id);
            votes.clear();
            choices=List.of();
            selected=0;
            phase=Phase.WAITING;
        } else if(phase==Phase.WAITING) ready.add(id);
        return true;
    }

    boolean vote(UUID id,int slot) {
        if(phase!=Phase.VOTING || !voters().contains(id) || !choices.contains(slot)) return false;
        votes.put(id,slot);
        return true;
    }

    void tick(int now,List<Integer> candidates,RandomGenerator rng) {
        if(phase==Phase.WAITING && roster!=null && roster.valid()
                && ready.containsAll(voters()) && !candidates.isEmpty()) {
            choices=List.copyOf(candidates);
            deadline=now+400;
            phase=Phase.VOTING;
        }
        if(phase==Phase.VOTING && (choices.size()==1 || now-deadline>=0 || votes.size()==voters().size())) {
            int max=choices.stream().mapToInt(this::count).max().orElseThrow();
            var tied=choices.stream().filter(i->count(i)==max).toList();
            selected=tied.get(rng.nextInt(tied.size()));
            phase=Phase.COPYING;
        }
        if(phase==Phase.COUNTDOWN && now-deadline>=0) phase=Phase.PLAYING;
    }

    void copied(int now) {
        if(phase!=Phase.COPYING) throw new IllegalStateException();
        deadline=now+100;
        phase=Phase.COUNTDOWN;
    }
}
