package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;

public class ReviewStatsTest {
    public static void main(String[] args) {
        var row=new CompoundTag();
        row.putBoolean("attack",true);
        row.putIntArray("total",new int[]{14,7,2,1800,4});
        row.putIntArray("half",new int[]{6,5,1,920,1});
        var game=new CompoundTag();
        game.putInt("ct",4);
        game.putInt("t",13);
        assert ReviewStats.score(game,true,0,0)==13;
        assert ReviewStats.score(game,true,1,0)==-1;
        assert ReviewStats.stat(row,0,0,3)==1800;
        assert ReviewStats.stat(row,1,0,3)==920;
        assert ReviewStats.stat(row,2,0,3)==880;
        assert ReviewStats.stat(row,0,1,0)==0;
        assert !ReviewStats.attack(row,1,0) && ReviewStats.attack(row,2,0);
        row.putIntArray("rounds",new int[]{1,0,0,90,1, 3,1,0,300,1});
        assert ReviewStats.stat(row,0,1,0)==1;
        assert ReviewStats.stat(row,0,2,0)==2;
        assert ReviewStats.stat(row,0,2,3)==210;
        assert ReviewStats.stat(row,0,2,4)==0;
        game.putString("history","TTBBCCDDHHHHTBTTT");
        assert ReviewStats.score(game,true,1,0)==4;
        assert ReviewStats.score(game,false,1,0)==8;
        assert ReviewStats.score(game,true,2,0)==5;
        assert ReviewStats.score(game,true,0,2)==2;
        assert !ReviewStats.attack(row,0,12) && ReviewStats.attack(row,0,13);
        assert ReviewStats.score(game,true,0,13)==9;
        assert ReviewStats.score(game,false,0,13)==4;
        assert ReviewStats.score(game,true,0,17)==13;
        System.out.println("Match review tests passed");
    }
}
