package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.MatchBoard;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import java.util.*;

public final class MatchArchive {
    private static final String KEY="pixelstrike:results";
    private static final String MVP_TOTAL="pixelstrike:mvp_total";
    static final class State {
        long start;
        int slot;
        CompoundTag first;
        boolean saved;
        final Map<UUID,int[]> rounds=new HashMap<>();
        String history="";
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    static long matchId() {return state().start;}
    static void remember(ListTag games,CompoundTag game) {
        games.add(0,game);
        while(games.size()>12) games.remove(games.size()-1);
    }

    // Snapshot after the MVP is awarded, before the next round or side swap.
    static void round(MatchStats stats,Set<UUID> players) {
        state().history=stats.history();
        int offset=(state().history.length()-1)*5;
        for(var id:players) {
            var row=stats.row(id);
            int[] values=state().rounds.computeIfAbsent(id,k->new int[RoundClock.MAX_ROUNDS*5]);
            values[offset]=row.kills;
            values[offset+1]=row.deaths;
            values[offset+2]=row.assists;
            values[offset+3]=(int)Math.round(row.damage);
            values[offset+4]=row.awards;
        }
    }

    private static long lastId;
    static void begin(int selected) {
        var roomState=state();
        roomState.slot=selected;
        roomState.start=lastId=Math.max(System.currentTimeMillis(),lastId+1);
        roomState.first=null;
        roomState.rounds.clear();
        roomState.history="";
        roomState.saved=false;
    }

    static CompoundTag profile(ServerPlayer p) {
        var root=p.getPersistentData();
        if(!root.contains(Player.PERSISTED_NBT_TAG,Tag.TAG_COMPOUND))
            root.put(Player.PERSISTED_NBT_TAG,new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }
    public static ListTag results(ServerPlayer p) {return profile(p).getList(KEY,Tag.TAG_COMPOUND);}

    // Seed once from completed matches. The oldest records only identify the owner by index.
    static long mvpTotal(CompoundTag profile,UUID owner) {
        if(profile.contains(MVP_TOTAL,Tag.TAG_LONG)) return profile.getLong(MVP_TOTAL);
        long total=0;
        var games=profile.getList(KEY,Tag.TAG_COMPOUND);
        for(int i=0;i<games.size();i++) {
            var game=games.getCompound(i);
            if(!game.contains("self",Tag.TAG_INT)) continue;
            var rows=game.getList("rows",Tag.TAG_COMPOUND);
            var row=rows.getCompound(game.getInt("self"));
            if(row.hasUUID("id") && !owner.equals(row.getUUID("id"))) continue;
            var stats=row.getIntArray("total");
            if(stats.length==5 && stats[4]>0) total+=stats[4];
        }
        profile.putLong(MVP_TOTAL,total);
        return total;
    }

    static long awardMvp(CompoundTag profile,UUID owner) {
        long total=mvpTotal(profile,owner)+1;
        profile.putLong(MVP_TOTAL,total);
        return total;
    }

    static void addResult(CompoundTag profile,UUID owner,CompoundTag game) {
        // Migrate even non-winners before the oldest result rolls out.
        mvpTotal(profile,owner);
        var history=profile.getList(KEY,Tag.TAG_COMPOUND);
        remember(history,game);
        profile.put(KEY,history);
    }

    public static ListTag review(ServerPlayer player) {
        return review(results(player),Arena.get(player.serverLevel()));
    }

    // Preserve the name saved at match start. Resolve old "#n" placeholders
    // against their own slot on the packet copy, never the lobby selection.
    static ListTag review(ListTag records,Arena maps) {
        var copy=records.copy();
        for(int i=0;i<copy.size();i++) {
            var game=copy.getCompound(i);
            String name=game.getString("map");
            int id;
            if(game.contains("slot",Tag.TAG_INT)) {
                if(!name.isBlank()) continue;
                id=game.getInt("slot");
            } else {
                // Only the original eight slots ever used these placeholders.
                if(name.length()!=2 || name.charAt(0)!='#' || name.charAt(1)<'0' || name.charAt(1)>'8') continue;
                id=name.charAt(1)-'0';
            }
            if(id<0 || id>Arena.SLOTS) continue;
            game.putInt("slot",id);
            game.putString("map",id==0?"":maps.slots.getCompound(Integer.toString(id)).getString("name"));
        }
        return copy;
    }

    static void putMap(CompoundTag target,CompoundTag arena) {
        target.putInt("slot",state().slot);
        target.putString("map",arena.getString("name"));
    }

    static void snapshot(ServerLevel level,CompoundTag arena,List<MatchBoard.Row> rows,RoundClock clock) {
        var game=capture(arena,rows,clock);
        if(game==null) return;
        // Bot UUIDs belong to one lineup and cannot identify a player across matches.
        var entries=game.getList("rows",Tag.TAG_COMPOUND);
        for(int i=0;i<rows.size();i++) if(Guards.isBot(rows.get(i).id())) entries.getCompound(i).putBoolean("bot",true);
        ServerMatches.get(level.getServer()).append(game);
        for(int i=0;i<rows.size();i++) {
            var p=level.getPlayerByUUID(rows.get(i).id());
            if(!(p instanceof ServerPlayer player)) continue;
            var mine=game.copy();
            mine.putInt("self",i);
            addResult(profile(player),player.getUUID(),mine);
        }
    }

    static CompoundTag capture(CompoundTag arena,List<MatchBoard.Row> rows,RoundClock clock) {
        var roomState=state();
        // Only the regulation half is stored separately. The round-27 swap must not
        // replace it. Every subsequent split is available in the cumulative round rows.
        if(roomState.saved || !clock.finished() && (roomState.first!=null || clock.tScore+clock.ctScore!=RoundClock.HALF)) return null;
        var current=new CompoundTag();
        for(var r:rows) current.putIntArray(r.id().toString(),new int[]{r.kills(),r.deaths(),r.assists(),r.damage(),r.awards()});
        if(!clock.finished()) {roomState.first=current;return null;}
        roomState.saved=true;
        var game=new CompoundTag();
        putMap(game,arena);
        game.putLong("end",System.currentTimeMillis());
        game.putInt("seconds",(int)((game.getLong("end")-roomState.start)/1000));
        game.putString("history",roomState.history);
        game.putInt("ct",clock.ctScore);
        game.putInt("t",clock.tScore);
        // A legacy 13-12 match was final in round 25. Do not infer overtime from old scores.
        boolean overtime=clock.overtime();
        if(overtime) game.putBoolean("overtime",true);
        if(clock.surrenderedBy()!=0) game.putInt("surrenderedBy",clock.surrenderedBy());
        if(overtime || clock.surrenderedBy()!=0)
            game.putBoolean("swapped",clock.switched());
        var list=new ListTag();
        for(var r:rows) {
            var n=new CompoundTag();
            n.putString("name",r.name());
            n.putUUID("id",r.id());
            var byRound=roomState.rounds.get(r.id());
            if(byRound!=null) n.putIntArray("rounds",Arrays.copyOf(byRound,roomState.history.length()*5));
            n.putBoolean("attack",r.attacker());
            n.putIntArray("total",current.getIntArray(r.id().toString()));
            if(roomState.first!=null) n.putIntArray("half",roomState.first.getIntArray(r.id().toString()));
            list.add(n);
        }
        game.put("rows",list);
        game.putLong("matchId",roomState.start);
        game.putInt("self",-1);
        return game;
    }
}
