package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.MatchBoard;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import java.util.*;

public final class MatchArchive {
    private static final String KEY="pixelstrike:results";
    private static long start;
    private static CompoundTag first;
    private static boolean saved;

    static void begin() {
        start=System.currentTimeMillis();
        first=null;
        saved=false;
    }

    static CompoundTag profile(ServerPlayer p) {
        var root=p.getPersistentData();
        if(!root.contains(Player.PERSISTED_NBT_TAG,Tag.TAG_COMPOUND))
            root.put(Player.PERSISTED_NBT_TAG,new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }
    public static ListTag results(ServerPlayer p) {return profile(p).getList(KEY,Tag.TAG_COMPOUND);}

    static void snapshot(ServerLevel level,CompoundTag arena,List<MatchBoard.Row> rows,RoundClock clock) {
        if(saved || (!clock.finished() && first!=null)) return;
        var current=new CompoundTag();
        for(var r:rows) current.putIntArray(r.id().toString(),new int[]{r.kills(),r.deaths(),r.assists(),r.damage(),r.awards()});
        if(!clock.finished()) {first=current;return;}
        saved=true;
        var game=new CompoundTag();
        String map=arena.getString("name");
        game.putString("map",map.isBlank()?"#"+Arena.get(level).selected:map);
        game.putLong("end",System.currentTimeMillis());
        game.putInt("seconds",(int)((game.getLong("end")-start)/1000));
        game.putInt("ct",clock.ctScore);
        game.putInt("t",clock.tScore);
        var list=new ListTag();
        for(var r:rows) {
            var n=new CompoundTag();
            n.putString("name",r.name());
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
