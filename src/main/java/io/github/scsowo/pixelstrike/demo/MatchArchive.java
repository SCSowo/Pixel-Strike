package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.MatchBoard;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import java.util.*;

public final class MatchArchive {
    private static final String KEY="pixelstrike:results";
    private static long start;
    private static int slot;
    private static CompoundTag first;
    private static boolean saved;
    private static final Map<UUID,int[]> rounds=new HashMap<>();
    private static String history="";

    // Snapshot after the MVP is awarded, before the next round or side swap.
    static void round(MatchStats stats,Set<UUID> players) {
        history=stats.history();
        int offset=(history.length()-1)*5;
        for(var id:players) {
            var row=stats.row(id);
            int[] values=rounds.computeIfAbsent(id,k->new int[RoundClock.MAX_ROUNDS*5]);
            values[offset]=row.kills;
            values[offset+1]=row.deaths;
            values[offset+2]=row.assists;
            values[offset+3]=(int)Math.round(row.damage);
            values[offset+4]=row.awards;
        }
    }

    static void begin(int selected) {
        slot=selected;
        start=System.currentTimeMillis();
        first=null;
        rounds.clear();
        history="";
        saved=false;
    }

    static CompoundTag profile(ServerPlayer p) {
        var root=p.getPersistentData();
        if(!root.contains(Player.PERSISTED_NBT_TAG,Tag.TAG_COMPOUND))
            root.put(Player.PERSISTED_NBT_TAG,new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }
    public static ListTag results(ServerPlayer p) {return profile(p).getList(KEY,Tag.TAG_COMPOUND);}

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
                if(name.length()!=2 || name.charAt(0)!='#') continue;
                id=name.charAt(1)-'0';
            }
            if(id<0 || id>Arena.SLOTS) continue;
            game.putInt("slot",id);
            game.putString("map",id==0?"":maps.slots.getCompound(Integer.toString(id)).getString("name"));
        }
        return copy;
    }

    static void putMap(CompoundTag target,CompoundTag arena) {
        target.putInt("slot",slot);
        target.putString("map",arena.getString("name"));
    }

    static void snapshot(ServerLevel level,CompoundTag arena,List<MatchBoard.Row> rows,RoundClock clock) {
        if(saved || (!clock.finished() && first!=null)) return;
        var current=new CompoundTag();
        for(var r:rows) current.putIntArray(r.id().toString(),new int[]{r.kills(),r.deaths(),r.assists(),r.damage(),r.awards()});
        if(!clock.finished()) {first=current;return;}
        saved=true;
        var game=new CompoundTag();
        putMap(game,arena);
        game.putLong("end",System.currentTimeMillis());
        game.putInt("seconds",(int)((game.getLong("end")-start)/1000));
        game.putString("history",history);
        game.putInt("ct",clock.ctScore);
        game.putInt("t",clock.tScore);
        var list=new ListTag();
        for(var r:rows) {
            var n=new CompoundTag();
            n.putString("name",r.name());
            n.putUUID("id",r.id());
            var byRound=rounds.get(r.id());
            if(byRound!=null) n.putIntArray("rounds",Arrays.copyOf(byRound,history.length()*5));
            n.putBoolean("attack",r.attacker());
            n.putIntArray("total",current.getIntArray(r.id().toString()));
            if(first!=null) n.putIntArray("half",first.getIntArray(r.id().toString()));
            list.add(n);
        }
        game.put("rows",list);
        for(int i=0;i<rows.size();i++) {
            var p=level.getPlayerByUUID(rows.get(i).id());
            if(!(p instanceof ServerPlayer player)) continue;
            var mine=game.copy();
            mine.putInt("self",i);
            var history=results(player);
            history.add(0,mine);
            while(history.size()>12) history.remove(history.size()-1);
            profile(player).put(KEY,history);
        }
    }
}
