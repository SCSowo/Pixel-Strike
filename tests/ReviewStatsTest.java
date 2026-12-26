package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import io.github.scsowo.pixelstrike.client.ReviewStats.Team;

public class ReviewStatsTest {
    public static void main(String[] args) {
        var row=new CompoundTag();
        row.putBoolean("attack",true);
        row.putIntArray("total",new int[]{14,7,2,1800,4});
        row.putIntArray("half",new int[]{6,5,1,920,1});
        var game=new CompoundTag();
        game.putInt("ct",4);
        game.putInt("t",13);
        assert ReviewStats.score(game,Team.B,0,0)==13;
        assert ReviewStats.score(game,Team.B,1,0)==-1;
        assert ReviewStats.stat(row,0,0,3)==1800;
        assert ReviewStats.stat(row,1,0,3)==920;
        assert ReviewStats.stat(row,2,0,3)==880;
        assert ReviewStats.stat(row,0,1,0)==0;
        assert ReviewStats.team(game,row)==Team.B;
        assert ReviewStats.rating(game,row,0,0)==136; // Legacy archive has no history.
        assert ReviewStats.rating(game,row,0,1)==-1;
        row.putIntArray("rounds",new int[]{1,0,0,90,1, 3,1,0,300,1});
        assert ReviewStats.stat(row,0,1,0)==1;
        assert ReviewStats.stat(row,0,2,0)==2;
        assert ReviewStats.stat(row,0,2,3)==210;
        assert ReviewStats.stat(row,0,2,4)==0;
        game.putString("history","TTBBCCDDHHHHTBTTT");
        assert ReviewStats.score(game,Team.A,1,0)==4;
        assert ReviewStats.score(game,Team.B,1,0)==8;
        assert ReviewStats.score(game,Team.B,2,0)==5;
        assert ReviewStats.score(game,Team.A,0,2)==2;
        assert ReviewStats.score(game,Team.A,0,12)==4;
        assert ReviewStats.score(game,Team.B,0,12)==8;
        assert ReviewStats.score(game,Team.A,0,13)==4;
        assert ReviewStats.score(game,Team.B,0,13)==9;
        assert ReviewStats.score(game,Team.B,0,17)==13;
        assert Team.A.attacking(game,12) && !Team.A.attacking(game,13);
        assert ReviewStats.team(game,row)==Team.B;
        assert ReviewStats.rating(game,row,1,0)==101;
        assert ReviewStats.rating(game,row,2,0)==220;
        assert ReviewStats.rating(game,row,0,1)==186;
        assert ReviewStats.rating(game,row,0,2)==194;
        assert ReviewStats.rating(game,row,0,3)==-1;
        assert ReviewStats.displayRating(-1).equals("-");
        assert ReviewStats.displayRating(101).equals("1.01");
        assert ReviewStats.displayRating(220).equals("2.20");
        assert ReviewStats.rating(new CompoundTag(),row,0,0)==-1;

        game.putBoolean("solo",true);
        assert ReviewStats.team(game,row)==Team.A;
        assert ReviewStats.score(game,Team.A,0,0)==13;
        assert Team.A.attacking(game,13);
        game.remove("solo");
        game.putString("history","TC".repeat(10));
        row.putIntArray("total",new int[]{14,14,4,1500,2});
        assert ReviewStats.rating(game,row,0,0)==100;
        row.putIntArray("total",new int[]{14,14,4,1500,3});
        assert ReviewStats.rating(game,row,0,0)>100;
        assert ReviewStats.won(game,row);
        game.putInt("surrenderedBy",2);
        game.putBoolean("swapped",true);
        assert !ReviewStats.won(game,row);
        game.putString("history","T".repeat(9)+"C".repeat(3));
        game.putInt("ct",9);game.putInt("t",3);
        assert ReviewStats.score(game,Team.A,0,0)==9;
        assert ReviewStats.team(game,row)==Team.B;
        game.putInt("surrenderedBy",1);
        assert ReviewStats.won(game,row);
        game.putBoolean("swapped",false);
        assert !ReviewStats.won(game,row) && ReviewStats.team(game,row)==Team.A;
        System.out.println("Match review, team continuity and rating tests passed");
    }
}
