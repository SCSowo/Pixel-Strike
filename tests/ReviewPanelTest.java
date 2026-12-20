package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.*;
import java.util.*;

public class ReviewPanelTest {
    static class Probe implements ReviewPanel.Surface {
        int a,b,icons;
        String scoreA,scoreB,personalRating,firstRating;
        final Set<String> topPlayers=new HashSet<>();
        String firstName,caption,firstSlot,heading;
        @Override public void fill(int x,int y,int x2,int y2,int color) {
            assert x>=0 && y>=0 && x2<=ReviewPanel.W && y2<=ReviewPanel.H;
            assert x<x2 && y<y2;
        }
        @Override public void logo(int x,int y,int size) {
            assert x>=0 && y>=0 && x+size<=ReviewPanel.LEFT && y+size<=30;
        }
        @Override public void art(int x,int y,int u,int v,int w,int h) {
            assert u>=0 && v>=0 && u+w<=36 && v+h<=16;
            assert x>=0 && y>=0 && x+w<=ReviewPanel.W && y+h<=ReviewPanel.H;
        }
        @Override public void face(UUID id,int x,int y,int size) {}
        @Override public void outcome(int x,int y,char reason,float scale) {
            assert "CBTHD".indexOf(reason)>=0;
            if(y>200) icons++;
        }
        @Override public void text(String s,int x,int y,int w,float scale,boolean center,int color) {
            if(y==40 && x==12) firstSlot=s;
            if(y==10 && x==191) heading=s;
            if(y==117 && x==229) firstName=s;
            if(y==76) caption=s;
            if(y==44 && x==381) scoreA=s;
            if(y==44 && x==441) scoreB=s;
            if(y==117 && x==607) firstRating=s;
            if(y==337 && x==150) personalRating=s;
            if(s.equals("Team A")) a++;
            if(s.equals("Team B")) b++;
            if(y<202 && x==229 && s.startsWith("Player")) topPlayers.add(s);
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
        assert p.a==2 && p.b==2;
        assert p.topPlayers.equals(Set.of("Player0","Player1","Player2","Player3","Player4"));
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
    private static void checkStrip() {
        var points=new ArrayList<String>();
        var tab=new Probe() {
            @Override public void outcome(int x,int y,char reason,float scale) {
                assert x>=65 && x<RoundStrip.WIDTH && scale==.75f;
                assert y==(ReviewStats.attackWon(reason)?35:11);
                points.add(reason+"@"+x);
            }
        };
        String history="CTHBD".repeat(5);
        assert RoundStrip.draw(tab,0,0,"",0,null)==0 && points.isEmpty();
        assert RoundStrip.draw(tab,0,0,history,0,null)==0;
        var archived=new ArrayList<String>();
        var view=new Probe() {
            @Override public void outcome(int x,int y,char reason,float scale) {
                archived.add(reason+"@"+(x-ReviewPanel.MAIN));
            }
        };
        int hovered=RoundStrip.draw(view,ReviewPanel.MAIN,202,history,1,(x,y,width,round)->round==13);
        assert hovered==13 && points.size()==25 && points.equals(archived);
    }
    public static void main(String[] args) {
        checkStrip();
        var games=new ListTag();
        for(int i=0;i<12;i++) games.add(game());
        var closed=new boolean[1];
        var panel=new ReviewPanel(games,()->closed[0]=true);
        var first=draw(panel,-1,-1);
        assert first.firstSlot.equals("An unusually long arena name") && first.heading.equals(first.firstSlot);
        assert first.icons==25 && first.firstName.equals("Player4");
        assert first.scoreA.equals("13") && first.scoreB.equals("12");
        assert first.personalRating.equals("0.78") && first.firstRating.equals("0.81");
        assert panel.click(607,101);
        assert draw(panel,-1,-1).firstName.equals("Player0");
        assert panel.click(607,250);
        assert draw(panel,-1,-1).firstName.equals("Player4");
        assert panel.click(366,100);
        assert draw(panel,-1,-1).firstName.equals("Player0");
        assert panel.click(366,250);
        assert draw(panel,-1,-1).firstName.equals("Player4");
        assert panel.click(165,14) && panel.selected()==6;
        assert draw(panel,623,224).caption.equals("tab.round25") && panel.round()==0;
        assert panel.click(623,224) && panel.round()==25;
        assert draw(panel,-1,-1).caption.equals("tab.round25");
        assert panel.click(480,15) && panel.round()==0;
        assert draw(panel,-1,-1).firstName.equals("Player0");
        assert panel.click(546,15);
        draw(panel,-1,-1);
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
        old.putString("map","");
        old.putInt("slot",2);
        var unnamed=draw(panel,-1,-1);
        assert unnamed.firstSlot.equals("menu.unnamed") && unnamed.heading.equals(unnamed.firstSlot);
        old.putInt("slot",0);
        var test=draw(panel,-1,-1);
        assert test.firstSlot.equals("menu.test") && test.heading.equals(test.firstSlot);
        old.remove("slot");
        var missing=draw(panel,-1,-1);
        assert missing.firstSlot.equals("tab.final") && missing.heading.equals(missing.firstSlot);
        System.out.println("Review layout and interaction tests passed");
    }
}
