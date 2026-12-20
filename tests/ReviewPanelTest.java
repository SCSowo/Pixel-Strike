package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.*;
import java.util.*;

public class ReviewPanelTest {
    static class Probe implements ReviewPanel.Surface {
        int ct,t,icons;
        String firstName,caption;
        @Override public void fill(int x,int y,int x2,int y2,int color) {
            assert x>=0 && y>=0 && x2<=ReviewPanel.W && y2<=ReviewPanel.H;
            assert x<x2 && y<y2;
        }
        @Override public void art(int x,int y,int u,int v,int w,int h) {
            assert u>=0 && v>=0 && u+w<=458 && v+h<=352;
            assert x>=0 && y>=0 && x+w<=ReviewPanel.W && y+h<=ReviewPanel.H;
        }
        @Override public void face(UUID id,int x,int y,int size) {}
        @Override public void teamIcon(int x,int y,boolean defender) {if(defender) ct++;else t++;}
        @Override public void outcome(int x,int y,char reason,float scale) {
            assert "CBTHD".indexOf(reason)>=0;
            if(y>200) icons++;
        }
        @Override public void text(String s,int x,int y,int w,float scale,boolean center,int color) {
            if(y==117 && x==229) firstName=s;
            if(y==76) caption=s;
            assert y>=0 && y+8*scale<=ReviewPanel.H;
            assert x-(center?w/2:0)>=0 && x+(center?w/2:w)<=ReviewPanel.W;
        }
        @Override public String tr(String key,Object... args) {
            return key+(args.length==0?"":args[0]);
        }
    }
    private static Probe draw(ReviewPanel panel,int x,int y) {
        var p=new Probe();
        panel.render(p,x,y);
        assert p.ct==1 && p.t==1;
        return p;
    }
    private static CompoundTag game() {
        var game=new CompoundTag();
        game.putString("map","An unusually long arena name");
        game.putString("history","CTBHD".repeat(5));
        game.putInt("ct",13);
        game.putInt("t",12);
        var rows=new ListTag();
        for(int i=0;i<10;i++) {
            var row=new CompoundTag();
            row.putString("name","Player"+i);
            row.putBoolean("attack",i>=5);
            row.putIntArray("total",new int[]{10-i,1,i,i*100,0});
            row.putIntArray("half",new int[5]);
            row.putIntArray("rounds",new int[125]);
            rows.add(row);
        }
        game.put("rows",rows);
        return game;
    }
    public static void main(String[] args) {
        var games=new ListTag();
        for(int i=0;i<12;i++) games.add(game());
        var closed=new boolean[1];
        var panel=new ReviewPanel(games,()->closed[0]=true);
        var first=draw(panel,-1,-1);
        assert first.icons==25 && first.firstName.equals("Player4");
        assert panel.click(366,100);
        assert draw(panel,-1,-1).firstName.equals("Player0");
        assert panel.click(366,250);
        assert draw(panel,-1,-1).firstName.equals("Player4");
        assert panel.click(165,14) && panel.selected()==6;
        assert draw(panel,623,224).caption.equals("tab.round25") && panel.round()==0;
        assert panel.click(623,224) && panel.round()==25;
        assert draw(panel,-1,-1).caption.equals("tab.round25");
        assert panel.click(480,15) && panel.round()==0;
        assert draw(panel,-1,-1).firstName.equals("Player5");
        assert panel.click(110,55) && panel.round()==0;
        panel.move(-1);
        assert panel.selected()==5;
        draw(panel,-1,-1);
        assert panel.click(614,14) && closed[0];
        var old=games.getCompound(0);
        old.putInt("self",-1);
        for(var entry:old.getList("rows",Tag.TAG_COMPOUND)) {
            ((CompoundTag)entry).remove("rounds");
            ((CompoundTag)entry).remove("half");
        }
        panel.select(0);
        assert draw(panel,623,224).caption.equals("tab.final");
        assert !panel.click(623,224) && !panel.click(480,15);
        old.remove("history");
        assert draw(panel,-1,-1).icons==0;
        System.out.println("Review layout and interaction tests passed");
    }
}
