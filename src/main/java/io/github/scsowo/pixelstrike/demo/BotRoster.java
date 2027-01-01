package io.github.scsowo.pixelstrike.demo;

import java.util.*;

/** Names, outfits and difficulty follow the bot across rounds and side switches, never the seat. */
public final class BotRoster {
    public static final List<String> STYLES=List.of("sailor","braids","phones","ribbon","hood");
    public static final int NAME_LIMIT=16, TEAM_LIMIT=24;
    public static final List<String> RANDOM_NAMES=List.of(
            "Nova","Echo","Scout","River","Frost","Kite","Flint","Ash","Sage","Bolt");

    private static final class Bot {
        int skill=1,style;
        String name="";
        boolean manual;
    }
    private final Map<UUID,Bot> bots=new LinkedHashMap<>();
    Set<UUID> ids() {return bots.keySet();}
    void add(UUID id) {bots.computeIfAbsent(id,key->new Bot());}

    // Called only on roster edits. Keep existing outfits unless a removal leaves
    // a duplicate while another style is unused. Team switches only flip the sign.
    void balanceStyles(Map<UUID,Boolean> teams,boolean attack) {
        int[] counts=new int[STYLES.size()];
        var ids=new ArrayList<UUID>();
        bots.forEach((id,bot)->{
            if(Boolean.valueOf(attack).equals(teams.get(id))) {
                ids.add(id);
                if(bot.style!=0) counts[bot.style-1]++;
            }
        });
        for(int i=ids.size()-1;i>=0;i--) {
            UUID id=ids.get(i);
            var bot=bots.get(id);
            int best=Math.floorMod(id.hashCode(),counts.length);
            for(int step=1,start=best;step<counts.length;step++) {
                int next=(start+step)%counts.length;
                if(counts[next]<counts[best]) best=next;
            }
            if(bot.style!=0) {
                if(counts[bot.style-1]<=counts[best]+1) continue;
                counts[bot.style-1]--;
            }
            bot.style=best+1;
            counts[best]++;
        }
    }

    // Zero is reserved for humans and legacy snapshots. T positive, CT negative.
    byte skin(UUID id,boolean attack) {
        var bot=bots.get(id);
        return bot==null?0:(byte)(attack?bot.style:-bot.style);
    }

    int skill(UUID id) {return bots.containsKey(id)?bots.get(id).skill:1;}
    String nickname(UUID id) {return bots.containsKey(id)?bots.get(id).name:"";}

    public static String label(String name,int number) {
        return name.isEmpty()?"AI "+number:name;
    }

    // Only resolve current bot identities. An old click must not edit a replacement.
    UUID find(String compactId) {
        for(var id:ids()) if(id.toString().replace("-","").equals(compactId)) return id;
        return null;
    }
    void cycle(String compactId) {
        var bot=bots.get(find(compactId));
        if(bot!=null) bot.skill=(bot.skill+1)%4;
    }
    void setSkill(String compactId,int level) {
        var bot=bots.get(find(compactId));
        if(bot!=null && level>=0 && level<=3) bot.skill=level;
    }
    static boolean valid(String value,int limit) {
        return value.length()<=limit && value.codePoints().noneMatch(c->c=='§' || Character.isISOControl(c)
                || Character.getType(c)==Character.FORMAT || Character.getType(c)==Character.SURROGATE
                || Character.getType(c)==Character.LINE_SEPARATOR || Character.getType(c)==Character.PARAGRAPH_SEPARATOR);
    }
    boolean rename(String key,String name) {
        var bot=bots.get(find(key));
        if(bot==null || !valid(name,NAME_LIMIT)) return false;
        bot.name=name.strip();
        bot.manual=!bot.name.isEmpty();
        return true;
    }

    record Member(String name,int skill,boolean manual) {}

    // The two pages interleave five slots from each team. Skip holes and humans on both ends.
    private List<Bot> team(UUID[] seats,boolean side) {
        var team=new ArrayList<Bot>();
        for(int i=0;i<seats.length;i++) {
            var bot=bots.get(seats[i]);
            if(bot!=null && MatchSeats.attacker(i)==side) team.add(bot);
        }
        return team;
    }
    List<Member> snapshot(UUID[] seats,boolean side) {
        return team(seats,side).stream().map(bot->new Member(bot.name,bot.skill,bot.manual)).toList();
    }
    boolean apply(UUID[] seats,boolean side,List<Member> saved) {
        var team=team(seats,side);
        int count=Math.min(team.size(),saved.size());
        for(int i=0;i<count;i++) {
            var bot=team.get(i);
            var member=saved.get(i);
            bot.name=member.name();
            bot.skill=member.skill();
            bot.manual=member.manual();
        }
        return count>0;
    }

    public static Map<String,List<String>> lineups(List<? extends String> config) {
        Map<String,List<String>> teams=new LinkedHashMap<>();
        for(var entry:config) {
            String[] parts=entry.split("[|]",-1);
            if(parts.length!=6) continue;
            Arrays.setAll(parts,i->parts[i].strip());
            if(parts[0].isEmpty() || !valid(parts[0],TEAM_LIMIT)) continue;
            var players=List.of(parts).subList(1,6);
            var seen=new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
            if(players.stream().allMatch(n->!n.isEmpty() && valid(n,NAME_LIMIT) && seen.add(n)))
                teams.putIfAbsent(parts[0],players);
            if(teams.size()==64) break;
        }
        return teams;
    }

    // An existing bot identifies the selected team, including after a swap.
    boolean assign(UUID[] seats,String key,String action,List<String> lineup,Collection<String> players) {
        var anchor=find(key);
        int seat=anchor==null?-1:Arrays.asList(seats).indexOf(anchor);
        if(seat<0) return false;
        int first=seat/5*5;
        var names=new ArrayList<>(RANDOM_NAMES);
        if(action.equals("botRandom")) {
            var taken=new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
            taken.addAll(players);
            for(int i=0;i<seats.length;i++) {
                var bot=bots.get(seats[i]);
                if(bot!=null && (bot.manual || i/5!=seat/5)) taken.add(bot.name);
            }
            names.removeIf(taken::contains);
            Collections.shuffle(names);
        } else if(action.equals("botPro")) {
            if(lineup==null || lineup.size()!=5) return false;
        } else if(!action.equals("botReset")) return false;
        for(int i=0;i<5;i++) {
            var bot=bots.get(seats[first+i]);
            if(bot==null || bot.manual) continue;
            bot.name=switch(action) {
                case "botRandom" -> names.isEmpty()?"":names.remove(names.size()-1);
                case "botPro" -> lineup.get(i);
                default -> "";
            };
        }
        return true;
    }
}
