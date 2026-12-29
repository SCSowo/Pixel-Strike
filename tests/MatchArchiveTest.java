package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.MatchBoard;
import net.minecraft.nbt.*;

public class MatchArchiveTest {
    private static void name(Arena maps,int slot,String name) {
        maps.selected=slot;
        var arena=new CompoundTag();
        arena.putString("name",name);
        maps.store(arena);
    }

    private static CompoundTag game(String name) {
        var match=new CompoundTag();
        match.putString("map",name);
        return match;
    }

    private static void overtime(boolean draw) {
        MatchArchive.begin(1);
        var clock=new RoundClock();
        var stats=new MatchStats();
        var id=java.util.UUID.randomUUID();
        var arena=new CompoundTag();
        int end=draw?30:28;
        for(int i=1;i<=end;i++) {
            clock.phase=RoundClock.Phase.LIVE;
            // 12-12, then three wins by Team B as T. Team B defends after the second swap.
            boolean attack=i<=24?i%2==1:i<=27 || draw;
            clock.decide(attack?RoundClock.Outcome.CT_OUT:RoundClock.Outcome.T_OUT);
            stats.row(id).kills=i;
            stats.finish(attack?'T':'C',id);
            MatchArchive.round(stats,java.util.Set.of(id));
            var rows=java.util.List.of(new MatchBoard.Row(id,"Pixel",!clock.switched(),true,i,0,0,0,i));
            var saved=MatchArchive.capture(arena,rows,clock);
            if(i==end) {
                assert saved!=null && saved.getBoolean("overtime");
                assert saved.contains("swapped") && !saved.getBoolean("swapped");
                assert saved.getInt("ct")==(draw?15:16) && saved.getInt("t")==(draw?15:12);
                assert saved.getString("history").equals(stats.history());
                var row=saved.getList("rows",Tag.TAG_COMPOUND).getCompound(0);
                assert row.getBoolean("attack") && row.getIntArray("total")[0]==end;
                assert row.getIntArray("half")[0]==12;
                var values=row.getIntArray("rounds");
                assert values.length==end*5;
                for(int j=0;j<end;j++) assert values[j*5]==j+1 && values[j*5+4]==j+1;
                assert MatchArchive.capture(arena,rows,clock)==null;
            } else assert saved==null;
            clock.remaining=0;
            boolean swapped=clock.switchSides();
            assert swapped==(i==12 || i==27);
        }
    }

    public static void main(String[] args) {
        overtime(false);
        overtime(true);
        var chunks=new java.util.HashMap<Integer,ServerMatches.Segment>();
        var archive=new ServerMatches(i->chunks.computeIfAbsent(i,j->new ServerMatches.Segment(new CompoundTag())),0);
        var player=java.util.UUID.randomUUID();
        var other=java.util.UUID.randomUUID();
        var menu=new CompoundTag();
        archive.page(menu,0,player);
        assert menu.getInt("pages")==0;
        for(int i=0;i<65;i++) {
            var game=game("arena"+i);
            var rows=new ListTag();
            var member=new CompoundTag();
            member.putUUID("id",player);
            rows.add(member);
            game.put("rows",rows);
            archive.append(game);
        }
        chunks.replaceAll((i,s)->new ServerMatches.Segment(s.save(new CompoundTag())));
        archive=new ServerMatches(chunks::get,archive.save(new CompoundTag()).getInt("count"));
        archive.page(menu,-1,player);
        var page=menu.getList("games",10);
        assert menu.getInt("pages")==11 && page.size()==6;
        assert page.getCompound(0).getString("map").equals("arena64");
        assert page.getCompound(5).getString("map").equals("arena59");
        assert page.getCompound(0).getInt("self")==0;
        archive.page(menu,0,other);
        assert menu.getList("games",10).getCompound(0).getInt("self")==-1;
        assert page.getCompound(0).getInt("self")==0;
        archive.page(menu,Integer.MAX_VALUE,player);
        assert menu.getList("games",10).size()==5;
        assert menu.getList("games",10).getCompound(4).getString("map").equals("arena0");

        var room=new Arena();
        for(int i=1;i<=15;i++) MatchArchive.remember(room.completed,game("map"+i));
        var saved=Arena.load(room.save(new CompoundTag()));
        assert saved.completed.size()==12;
        assert saved.completed.getCompound(0).getString("map").equals("map15");
        assert saved.completed.getCompound(11).getString("map").equals("map4");
        var maps=new Arena();
        name(maps,2,"Warehouse");
        name(maps,8,"Plaza");
        var games=new ListTag();
        games.add(game("#2"));
        games.add(game("#8"));
        games.add(game("#0"));
        games.add(game("#1"));
        games.add(game("Original"));
        games.add(game("#12"));
        games.add(game("#x"));
        games.add(game(""));
        games.add(game("First name"));
        games.add(game("#1"));
        for(int i=7;i<10;i++) games.getCompound(i).putInt("slot",2);
        games.add(game("#9"));
        games.add(game("#A"));
        var before=games.copy();
        var review=MatchArchive.review(games,maps);
        assert games.equals(before) && maps.selected==8;
        String[] expected={"Warehouse","Plaza","","","Original","#12","#x","Warehouse","First name","#1","#9","#A"};
        for(int i=0;i<expected.length;i++) assert review.getCompound(i).getString("map").equals(expected[i]);
        assert review.getCompound(0).getInt("slot")==2;
        assert review.getCompound(2).contains("slot",Tag.TAG_INT) && review.getCompound(2).getInt("slot")==0;
        assert review.getCompound(3).getInt("slot")==1;
        name(maps,2,"Renamed");
        var later=MatchArchive.review(games,maps);
        assert later.getCompound(0).getString("map").equals("Renamed");
        assert later.getCompound(8).getString("map").equals("First name");
        assert review.getCompound(0).getString("map").equals("Warehouse");
        System.out.println("Match archive slot name tests passed");
    }
}
