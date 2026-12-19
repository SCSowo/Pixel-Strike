package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import static io.github.scsowo.pixelstrike.demo.RoundHighlights.Tier.*;
import static io.github.scsowo.pixelstrike.demo.RoundClock.Outcome.*;

/** Events from the live phase onward. Stats refer to real deaths, not players leaving the arena. */
public final class RoundFacts {
    public record Fact(RoundHighlights.Tier tier,String key,UUID player,int value) {
        public Object[] args(Map<UUID,String> names) {
            if (player==null) return value==0 ? new Object[0] : new Object[]{value};
            String name=names.get(player);
            if (key.equals("first_kill")) return new Object[]{value,name};
            return value==0 ? new Object[]{name} : new Object[]{name,value};
        }
    }
    private static final class Line {
        final Set<UUID> sources=new HashSet<>(),targets=new HashSet<>();
        double damage,fall;
        int jumps,lastKills,killsBeforeDeath;
        boolean stopped;
    }
    private final Map<UUID,Line> lines=new LinkedHashMap<>();
    private final Map<UUID,Integer> streaks=new HashMap<>();
    private final Set<UUID> dead=new HashSet<>(),attempts=new HashSet<>();
    void pauseTick() { start++; if(first!=null) firstTick++; }
    private long start,firstTick;
    private UUID first;

    public void begin(long tick) {
        start=tick;
        lines.clear();
        dead.clear();
        attempts.clear();
        first=null;
    }

    private Line line(UUID p) { return lines.computeIfAbsent(p,k->new Line()); }
    public void jump(UUID id) { line(id).jumps++; }
    public void defuseAttempt(UUID id) { attempts.add(id); }
    public void fall(UUID id,float amount) {
        if(amount>0 && Float.isFinite(amount)) line(id).fall+=amount;
    }
    public void hit(UUID source,UUID victim,float amount) {
        if (!(amount>0) || !Float.isFinite(amount)) return;
        line(source).damage+=amount;
        line(source).targets.add(victim);
        line(victim).sources.add(source);
    }

    public void death(UUID victim,UUID killer,long tick,boolean interrupted,Map<UUID,Boolean> teams) {
        if(!dead.add(victim) || killer==null) return;
        if(first==null) { first=killer; firstTick=tick; }
        Line k=line(killer);
        k.stopped|=interrupted;
        if(dead.contains(killer)) return;
        k.killsBeforeDeath++;
        boolean hadTeammate=false;
        for(var e:teams.entrySet()) {
            if(e.getKey().equals(killer) || !e.getValue().equals(teams.get(killer))) continue;
            if(!dead.contains(e.getKey())) return;
            hadTeammate=true;
        }
        if(hadTeammate) k.lastKills++;
    }

    private int seconds(long tick) { return Math.max(1,(int)((tick-start+19)/20)); }

    public List<Fact> finish(long now,RoundClock.Outcome result,Map<UUID,Boolean> teams,
                             Set<UUID> out,Map<UUID,Integer> kills) {
        var list=new ArrayList<Fact>();
        boolean t=result==EXPLODED || result==CT_OUT;
        int duration=seconds(now);
        // Out includes spectators and disconnects. Do not count them as eliminations.
        boolean complete=dead.containsAll(out);
        if(first!=null && seconds(firstTick)<=10)
            list.add(new Fact(COMMON,"first_kill",first,seconds(firstTick)));
        if(t && attempts.size()>=2)
            list.add(new Fact(attempts.size()>=3 ? EXCEPTIONAL : RARE,"ticking_time",null,attempts.size()));
        int winsize=0,lossize=0,teamKills=0,losses=0;
        for(var entry:teams.entrySet()) {
            UUID id=entry.getKey();
            boolean won=entry.getValue()==t;
            int total=kills.getOrDefault(id,0);
            boolean alive=!dead.contains(id) && !out.contains(id);
            if(won) {
                winsize++;
                teamKills+=total;
                if(!alive) losses++;
            } else lossize++;
            int streak=alive ? streaks.merge(id,1,Integer::sum) : 0;
            if(!alive) streaks.remove(id);
            if(streak>=3 && streak%3==0)
                list.add(new Fact(streak>=6 ? RARE : COMMON,"rounds_without_dying",id,streak));
            Line l=lines.get(id);
            if(l==null) continue;
            if(l.stopped) list.add(new Fact(RARE,"kill_defuser",id,0));
            if(l.lastKills>=2 && won && alive)
                list.add(new Fact(l.lastKills>=3 ? EXCEPTIONAL : RARE,"won_as_last_member",id,l.lastKills));
            if(total==0 && l.damage>=10)
                list.add(new Fact(COMMON,"damage_no_kills",id,(int)Math.round(l.damage)));
            if(l.targets.size()>=3)
                list.add(new Fact(COMMON,"damage_multiple_enemies",id,l.targets.size()));
            if(l.sources.size()>=3 && (alive || dead.contains(id)))
                list.add(new Fact(alive ? RARE : COMMON,alive ? "survived_multiple_attackers" :
                        "died_from_multiple_attackers",id,l.sources.size()));
            if(dead.contains(id) && l.killsBeforeDeath>=3)
                list.add(new Fact(COMMON,"killed_before_dying",id,l.killsBeforeDeath));
            else if(total>=3) list.add(new Fact(COMMON,"killed_enemies",id,total));
            if(l.jumps>=10) list.add(new Fact(COMMON,"num_times_jumped",id,l.jumps));
            if(l.fall>=5) list.add(new Fact(COMMON,"fall_damage",id,(int)Math.round(l.fall)));
        }
        if(complete && winsize>=2 && lossize>=2) {
            if(teamKills==0 && (result==DEFUSED || result==EXPLODED || result==TIME))
                list.add(new Fact(result==TIME ? COMMON : RARE,t ? "t_win_no_kills" : "ct_win_no_kills",null,0));
            if(losses==0 && teamKills>0)
                list.add(new Fact(COMMON,t ? "t_win_no_casualties" : "ct_win_no_casualties",null,0));
            if(duration<=20 && teamKills==lossize && (result==T_OUT || result==CT_OUT))
                list.add(new Fact(RARE,t ? "ter_win_time" : "ct_win_time",null,duration));
            else if(duration<=15 && first!=null)
                list.add(new Fact(COMMON,"short_round",null,duration));
        }
        return list;
    }
}
