package io.github.scsowo.pixelstrike.demo;

import java.util.*;

public final class MatchStats {
    public static final class Line {
        public int kills, deaths, assists, awards;
        public double damage;
    }
    private final Map<UUID,Line> rows=new HashMap<>();
    private final Map<UUID,Map<UUID,Double>> helpers=new HashMap<>();
    private final Map<UUID,Double> roundDamage=new HashMap<>();
    private String history="";

    public Line row(UUID id) { return rows.computeIfAbsent(id,k -> new Line()); }
    public void begin() { helpers.clear(); roundDamage.clear(); }
    public UUID mvp(Map<UUID,Integer> kills,Set<UUID> winners,UUID objective,boolean defusal) {
        UUID leader=null;
        int best=0;
        double damage=-1;
        for(var entry:kills.entrySet()) {
            UUID id=entry.getKey();
            if(!winners.contains(id)) continue;
            double dealt=roundDamage.getOrDefault(id,0d);
            if(entry.getValue()>best || (entry.getValue()==best && dealt>damage)) {
                leader=id;
                best=entry.getValue();
                damage=dealt;
            }
        }
        if(best>=5) return leader;
        if(objective!=null && winners.contains(objective) &&
                (!defusal || best==0 || kills.getOrDefault(objective,0)>0)) return objective;
        return leader;
    }
    public static String badge(int kills,boolean objective,boolean attacker,boolean clutch) {
        if(kills>=5) return "ace";
        if(objective) return attacker ? "mvp_plant" : clutch ? "mvp_clutch" : "mvp_defuse";
        return kills==4 ? "mvp_four" : kills==3 ? "mvp_three" : "mvp_kills";
    }
    public void hit(UUID source,UUID victim,float amount) {
        if (!(amount>0) || !Float.isFinite(amount)) return;
        row(source).damage+=amount;
        roundDamage.merge(source,(double)amount,Double::sum);
        helpers.computeIfAbsent(victim,k -> new LinkedHashMap<>()).merge(source,(double)amount,Double::sum);
    }
    void recovered(UUID victim) {helpers.remove(victim);}
    public void death(UUID victim,UUID killer) {
        row(victim).deaths++;
        var contributors=helpers.remove(victim);
        if (killer==null) return;
        row(killer).kills++;
        if(contributors==null) return;
        UUID helper=null;
        double best=0;
        for(var entry:contributors.entrySet()) {
            double damage=entry.getValue();
            if(!killer.equals(entry.getKey()) && damage>=26 && damage>best) {
                helper=entry.getKey();
                best=damage;
            }
        }
        if(helper!=null) row(helper).assists++;
    }
    public void finish(char reason,UUID mvp) {
        if (mvp!=null) row(mvp).awards++;
        history+=reason;
        if (history.length()>RoundClock.MAX_ROUNDS) history=history.substring(history.length()-RoundClock.MAX_ROUNDS);
    }
    public String history() { return history; }
}
