package io.github.scsowo.pixelstrike.demo;

import java.util.*;

/** One match, in server ticks. Damage budgets are independent for each directed pair. */
final class FfaRules {
    static final int ROTATE=45*20, RESULTS=7*20, RESPAWN=15;
    final int duration,limit;
    private int now;
    private boolean finished;
    private static final class Life {
        int shieldUntil,lastHit,streak,dryDeaths,generation,shieldLength;
        UUID lastKiller;
        Recap recap;
    }
    record Recap(UUID killer,int given,int taken) {}
    private record Pair(UUID source,UUID target) {}
    private static final class Burst {
        int until;
        float spent;
    }
    private final Map<UUID,Life> lives=new HashMap<>();
    private final Map<Pair,Burst> bursts=new HashMap<>();
    private final Map<Pair,Float> damage=new HashMap<>();
    private Life life(UUID id) {return lives.computeIfAbsent(id,k->new Life());}

    FfaRules(int duration,int limit) {
        if(duration<1 || limit<1) throw new IllegalArgumentException();
        this.duration=duration;
        this.limit=limit;
    }
    boolean finished() {return finished;}
    int remaining() {return duration-now;}
    boolean advance() {
        if(finished) return false;
        finished=++now>=duration;
        return !finished && now%ROTATE==0;
    }
    int shield(UUID id) {return Math.max(0,life(id).shieldUntil-now);}
    int shieldLength(UUID id) {return life(id).shieldLength;}
    int generation(UUID id) {return life(id).generation;}
    int streak(UUID id) {return life(id).streak;}
    boolean revenge(UUID killer,UUID victim) {return victim.equals(life(killer).lastKiller);}
    int untilRotation() {return ROTATE-now%ROTATE;}
    void fire(UUID id) {life(id).shieldUntil=0;}
    void spawn(UUID id) {
        var l=life(id);
        l.generation++;
        l.recap=null;
        l.shieldLength=40+Math.min(4,l.dryDeaths)*10;
        l.shieldUntil=now+l.shieldLength;
        l.lastHit=now;
        bursts.keySet().removeIf(pair->pair.target.equals(id) || pair.source.equals(id));
        damage.keySet().removeIf(pair->pair.target.equals(id) || pair.source.equals(id));
    }
    // Compare just these two lives. Assists can outlive the helper, so they are
    // tracked independently in MatchStats. Round only after summing the pellets.
    void dealt(UUID source,UUID target,float hp) {
        if(hp>0 && Float.isFinite(hp)) damage.merge(new Pair(source,target),hp,Float::sum);
    }
    void healed(UUID id) {damage.keySet().removeIf(pair->pair.target.equals(id));}
    Recap recap(UUID id) {return life(id).recap;}
    void hit(UUID id) {life(id).lastHit=now;}
    boolean recover(UUID id) {return now-life(id).lastHit>=100 && now%20==0;}

    // Compress actual post-mitigation gun damage. Cap pellets, split armor hits and
    // very high fire rates together, without relying on a pack name or gun ID.
    float gun(UUID source,UUID target,float raw,float hp) {
        if(!(raw>0 && hp>0) || !Float.isFinite(raw) || !Float.isFinite(hp)) return 0;
        var burst=bursts.computeIfAbsent(new Pair(source,target),k->new Burst());
        if(now>=burst.until) {burst.until=now+4; burst.spent=0;}
        float hit=hp*(.20f+.20f*(raw/(raw+.25f*hp)));
        float allowed=Math.max(0,Math.min(hit,hp*.42f-burst.spent));
        burst.spent+=allowed;
        return allowed;
    }
    /** Returns true on every third uninterrupted kill. */
    boolean death(MatchStats stats,UUID victim,UUID killer) {
        if(finished) return false;
        if(victim.equals(killer)) killer=null;
        var dead=life(victim);
        dead.recap=killer==null?null:new Recap(killer,
                Math.round(damage.getOrDefault(new Pair(victim,killer),0f)),
                Math.round(damage.getOrDefault(new Pair(killer,victim),0f)));
        dead.lastKiller=killer;
        dead.streak=0;
        dead.dryDeaths++;
        stats.death(victim,killer);
        if(killer==null) return false;
        var winner=life(killer);
        if(victim.equals(winner.lastKiller)) winner.lastKiller=null;
        winner.dryDeaths=0;
        finished=stats.row(killer).kills>=limit;
        return ++winner.streak%3==0;
    }
}
