package io.github.scsowo.pixelstrike.demo;

import java.util.HashMap;
import java.util.UUID;
import net.minecraft.nbt.*;

public final class ServerRankingsTest {
    private static CompoundTag row(int player,String name,boolean attack,int kills,int deaths) {
        var row=new CompoundTag();
        row.putUUID("id",new UUID(0,player));
        row.putString("name",name);
        row.putBoolean("attack",attack);
        row.putIntArray("total",new int[]{kills,deaths,0,0,0});
        return row;
    }
    private static CompoundTag match(int t,int ct,CompoundTag... rows) {
        var game=new CompoundTag();
        game.putInt("t",t);
        game.putInt("ct",ct);
        var entries=new ListTag();
        for(var row:rows) entries.add(row);
        game.put("rows",entries);
        return game;
    }
    private static ListTag ranking(ServerMatches archive,int page,int viewer) {
        var tag=new CompoundTag();
        archive.rankings(tag,page,new UUID(0,viewer));
        return tag.getList("leaders",Tag.TAG_COMPOUND);
    }
    public static void main(String[] args) {
        var chunks=new HashMap<Integer,ServerMatches.Segment>();
        var archive=new ServerMatches(i->chunks.computeIfAbsent(i,j->new ServerMatches.Segment(new CompoundTag())),0);
        assert ranking(archive,0,1).isEmpty();
        var bot=row(3,"Scout",false,60,1);
        bot.putBoolean("bot",true);
        archive.append(match(13,9,row(1,"Old",true,11,4),row(2,"Alpha",false,16,6),bot));
        var first=ranking(archive,0,1);
        assert first.size()==2 && first.getCompound(1).getBoolean("self");
        assert !ranking(archive,0,2).getCompound(1).getBoolean("self");
        var surrender=match(1,9,row(1,"Alpha",true,7,3),row(2,"Alpha",false,2,6));
        surrender.putInt("surrenderedBy",1);
        surrender.putBoolean("swapped",true);
        archive.append(surrender);
        archive.append(match(15,15,row(1,"Alpha",false,0,0)));
        var latest=ranking(archive,-1,1);
        var best=latest.getCompound(0);
        assert best.getUUID("id").equals(new UUID(0,1)) && best.getString("name").equals("Alpha");
        assert best.getInt("played")==3 && best.getInt("wins")==2;
        assert best.getInt("kills")==18 && best.getInt("deaths")==7;
        assert latest.getCompound(1).getInt("kills")==18 && latest.getCompound(1).getInt("wins")==0;
        assert first.getCompound(1).getString("name").equals("Old");
        for(int i=0;i<61;i++) archive.append(match(13,1,row(4+i,"Player"+i,true,1,0)));
        var menu=new CompoundTag();
        archive.rankings(menu,Integer.MAX_VALUE,new UUID(0,64));
        assert menu.getInt("matchCount")==64 && menu.getInt("playerCount")==63;
        assert menu.getInt("rankPages")==11 && menu.getInt("rankPage")==10;
        assert menu.getList("leaders",Tag.TAG_COMPOUND).size()==3;

        // Old servers stored just a match count. Rebuild across the segment boundary once.
        var legacy=new CompoundTag();
        legacy.putInt("count",64);
        var migrated=new ServerMatches(chunks::get,legacy);
        assert ranking(migrated,0,1).equals(ranking(archive,0,1));
        var saved=migrated.save(new CompoundTag());
        var reloaded=new ServerMatches(i->{throw new AssertionError("Unnecessary segment read");},saved);
        assert ranking(reloaded,10,64).equals(ranking(archive,10,64));
        assert !ranking(reloaded,0,2).getCompound(0).contains("self");
        saved.putInt("indexed",65);
        assert ranking(new ServerMatches(chunks::get,saved),0,1).equals(ranking(archive,0,1));
        saved.putInt("indexed",64);
        saved.getList("leaders",Tag.TAG_COMPOUND).getCompound(0).remove("id");
        assert ranking(new ServerMatches(chunks::get,saved),0,1).equals(ranking(archive,0,1));
        System.out.println("Server ranking pages, bot filtering, surrender and legacy indexing passed");
    }
}
