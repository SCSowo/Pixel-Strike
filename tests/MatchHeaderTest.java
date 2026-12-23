package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.network.MatchBoard;
import java.util.*;

public class MatchHeaderTest {
    static class Probe extends ReviewPanelTest.Probe {
        final Map<Integer,String> labels=new HashMap<>();
        int live,dead,barWidth,timerColor;
        public void fill(int x,int y,int x2,int y2,int color) {
            assert x>=-134 && x2<=134 && x<x2;
            if(y==37) {
                if(color==UiStyle.CT || color==UiStyle.T) live++;
                else dead++;
            }
            if(y==43) barWidth=x2-x;
        }
        public String tr(String key,Object... args) {
            return key+Arrays.toString(args);
        }
        public void text(String s,int x,int y,int w,float scale,boolean center,int color) {
            if(y==10) timerColor=color;
            if(y!=28) labels.put(x,s);
        }
    }

    static MatchBoard.Row row(boolean attack,boolean alive) {
        return new MatchBoard.Row(UUID.randomUUID(),"player",attack,alive,0,0,0,0,0);
    }

    public static void main(String[] args) {
        var rows=List.of(row(true,true),row(false,true),row(true,false),row(false,true));
        var snap=new MatchBoard(7,9,8,false,true,false,"",rows);
        for(boolean attacks:new boolean[]{true,false}) {
            var p=new Probe();
            MatchHeader.draw(p,snap,0,attacks,false,.25f);
            assert p.labels.get(-49).equals(attacks?"9":"7");
            assert p.labels.get(49).equals(attacks?"7":"9");
            assert p.labels.get(-91).equals("Team A") && p.labels.get(91).equals("Team B");
            assert p.labels.get(attacks?-99:99).equals("tab.alive[1, 2]");
            assert p.labels.get(0).equals("C4 8") && p.timerColor==UiStyle.WARNING;
            assert p.live==3 && p.dead==1 && p.barWidth==67;
        }
        var paused=new Probe();
        MatchHeader.draw(paused,snap,0,true,true,.25f);
        assert paused.labels.get(0).startsWith("shop.pause") && paused.barWidth==0;
        var normal=new Probe();
        MatchHeader.draw(normal,new MatchBoard(7,9,84,false,false,false,"",rows),0,true,false,1);
        assert normal.labels.get(0).equals("1:24") && normal.barWidth==0;
    }
}
