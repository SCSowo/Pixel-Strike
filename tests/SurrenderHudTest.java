package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import java.util.*;

public class SurrenderHudTest {
    static class Probe extends ReviewPanelTest.Probe {
        final List<String> lines=new ArrayList<>();
        int green,empty,x1,x2,top,bottom;
        @Override public String tr(String key,Object... args) {return key;}
        @Override public void text(String s,int x,int y,int width,float scale,boolean center,int color) {
            assert x>=x1 && x<x2 && y>=top && y+9<=bottom;
            lines.add(s);
        }
        @Override public void fill(int x,int y,int right,int end,int color) {
            if(bottom==0) {x1=x;x2=right;top=y;bottom=end;}
            assert x>=x1 && right<=x2 && x<right && y>=top && end<=bottom;
            if(color==SurrenderHud.GREEN) green++;
            if(color==SurrenderHud.EMPTY) empty++;
        }
    }

    public static void main(String[] args) {
        var store=new CompoundTag();
        assert SurrenderHud.read(store,50)==null;
        var n=new CompoundTag();
        store.put("surrender",n);
        n.putInt("id",9);
        n.putInt("ticks",521);
        n.putInt("total",5);
        n.putInt("need",4);
        n.putInt("yes",2);
        assert SurrenderHud.read(store,50)==null;
        var board=new CompoundTag();
        store.put("board",board);
        for(boolean swapped:new boolean[]{false,true}) for(boolean t:new boolean[]{false,true}) {
            board.putBoolean("swapped",swapped);
            store.putString("team",t?"T":"CT");
            var vote=SurrenderHud.read(store,50);
            assert vote.id()==9 && vote.expires()==571 && vote.attack()==t && vote.left()==(t!=swapped);
            for(boolean pause:new boolean[]{false,true}) {
                var p=new Probe();
                vote.draw(p,pause,50);
                assert p.top>BoardLayout.headerHeight(pause) && p.bottom==vote.bottom(pause);
                assert (p.x1+p.x2)/2==(vote.left()?-99:99);
                assert p.green==2 && p.empty==3;
                assert p.lines.containsAll(List.of("ui.surrender_mate","ui.surrender_question","27s",
                        "2/4","ui.surrender_accept","ui.surrender_decline"));
            }
            var expired=new Probe();
            vote.draw(expired,false,571);
            assert expired.lines.isEmpty() && expired.bottom==0;
        }
        n.putBoolean("mine",true);
        n.putBoolean("voted",true);
        n.putInt("total",10);
        n.putInt("need",8);
        n.putInt("yes",7);
        var p=new Probe();
        SurrenderHud.read(store,50).draw(p,false,570);
        assert p.green==7 && p.empty==3;
        assert p.lines.containsAll(List.of("ui.surrender_mine","menu.surrenderVoted","1s","7/8"));
        assert !p.lines.contains("ui.surrender_accept") && !p.lines.contains("ui.surrender_decline");
        n.putInt("ticks",0);
        assert SurrenderHud.read(store,50)==null;
    }
}
