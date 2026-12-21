package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.*;
import java.util.UUID;

public class MvpTotalTest {
    private static final UUID OWNER=UUID.randomUUID();

    private static CompoundTag game(int count,boolean legacy) {
        var game=new CompoundTag();
        var rows=new ListTag();
        var other=new CompoundTag();
        other.putUUID("id",UUID.randomUUID());
        other.putIntArray("total",new int[]{22,3,2,1234,7});
        rows.add(other);
        var mine=new CompoundTag();
        if(!legacy) mine.putUUID("id",OWNER);
        mine.putIntArray("total",new int[]{5,7,1,423,count});
        mine.putIntArray("half",new int[]{1,3,1,215,count});
        rows.add(mine);
        game.put("rows",rows);
        game.putInt("self",1);
        return game;
    }

    public static void main(String[] args) {
        var profile=new CompoundTag();
        var history=new ListTag();
        history.add(game(3,true));
        history.add(game(2,false));
        var missing=game(7,false);
        missing.remove("self");
        history.add(missing);
        var badIndex=game(7,false);
        badIndex.putInt("self",-1);
        history.add(badIndex);
        var wrongOwner=game(7,false);
        wrongOwner.putInt("self",0);
        history.add(wrongOwner);
        profile.put("pixelstrike:results",history);
        var original=history.copy();
        assert MatchArchive.awardMvp(profile,OWNER)==6;
        assert history.equals(original);
        assert MatchArchive.awardMvp(profile,OWNER)==7;
        // The completed game already includes those two awards.
        MatchArchive.addResult(profile,OWNER,game(2,false));
        assert MatchArchive.mvpTotal(profile.copy(),OWNER)==7;
        var restored=profile.copy();
        restored.putString("pixelstrike:music","windward");
        assert MatchArchive.awardMvp(restored,OWNER)==8;
        assert MatchArchive.mvpTotal(profile,OWNER)==7;

        // A player who earns nothing for 12 matches must also keep earlier totals.
        var nonWinner=new CompoundTag();
        nonWinner.put("pixelstrike:results",original);
        for(int i=0;i<12;i++) MatchArchive.addResult(nonWinner,OWNER,game(0,false));
        assert nonWinner.getList("pixelstrike:results",Tag.TAG_COMPOUND).size()==12;
        assert MatchArchive.awardMvp(nonWinner,OWNER)==6;
        assert MatchArchive.awardMvp(new CompoundTag(),OWNER)==1;
        System.out.println("Lifetime MVP migration, rollover and profile persistence passed");
    }
}
