package io.github.scsowo.pixelstrike.demo;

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

    public static void main(String[] args) {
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
        var before=games.copy();
        var review=MatchArchive.review(games,maps);
        assert games.equals(before) && maps.selected==8;
        String[] expected={"Warehouse","Plaza","","","Original","#12","#x","Warehouse","First name","#1"};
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
