package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** Named snapshots shared by both teams and all dimensions of one save. */
public final class BotProfiles extends SavedData {
    public static final int LIMIT=64;
    private final Map<String,List<BotRoster.Member>> profiles=new LinkedHashMap<>();
    private int revision;

    public static BotProfiles get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                BotProfiles::load,BotProfiles::new,"pixelstrike_bot_profiles");
    }
    public int revision() {return revision;}
    private static boolean valid(String name) {
        return !name.isBlank() && name.equals(name.strip()) && BotRoster.valid(name,BotRoster.TEAM_LIMIT);
    }

    boolean edit(String action,String name,int expected,boolean side,BotRoster roster,UUID[] seats) {
        if(expected!=revision || !valid(name)) return false;
        var saved=profiles.get(name);
        switch(action) {
            case "aiSave","aiOverwrite" -> {
                if(action.equals("aiSave") ? saved!=null || profiles.size()>=LIMIT : saved==null) return false;
                var team=roster.snapshot(seats,side);
                if(team.isEmpty()) return false;
                profiles.put(name,team);
            }
            case "aiDelete" -> {
                if(profiles.remove(name)==null) return false;
            }
            case "aiUse" -> {return saved!=null && roster.apply(seats,side,saved);}
            default -> {return false;}
        }
        revision++;
        setDirty();
        return true;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        var entries=new ListTag();
        profiles.forEach((name,team)->{
            var entry=new CompoundTag();
            entry.putString("name",name);
            var members=new ListTag();
            for(var bot:team) {
                var row=new CompoundTag();
                row.putString("name",bot.name());
                row.putInt("skill",bot.skill());
                row.putBoolean("manual",bot.manual());
                members.add(row);
            }
            entry.put("members",members);
            entries.add(entry);
        });
        tag.put("entries",entries);
        tag.putInt("revision",revision);
        return tag;
    }

    static BotProfiles load(CompoundTag tag) {
        var result=new BotProfiles();
        result.revision=tag.getInt("revision");
        for(var value:tag.getList("entries",Tag.TAG_COMPOUND)) {
            var entry=(CompoundTag)value;
            String name=entry.getString("name");
            var rows=entry.getList("members",Tag.TAG_COMPOUND);
            if(!valid(name) || rows.isEmpty() || rows.size()>MatchSeats.CASUAL) continue;
            var team=new ArrayList<BotRoster.Member>();
            for(var valueRow:rows) {
                var row=(CompoundTag)valueRow;
                String nick=row.getString("name");
                int skill=row.getInt("skill");
                if(!BotRoster.valid(nick,BotRoster.NAME_LIMIT) || !row.contains("skill",Tag.TAG_INT)
                        || skill<0 || skill>3) break;
                team.add(new BotRoster.Member(nick,skill,row.getBoolean("manual") && !nick.isBlank()));
            }
            if(team.size()==rows.size()) result.profiles.putIfAbsent(name,List.copyOf(team));
            if(result.profiles.size()==LIMIT) break;
        }
        return result;
    }
}
