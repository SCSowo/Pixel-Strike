package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.network.MatchBoard;
import java.util.*;

public class MatchHeaderTest {
    static class Probe extends ReviewPanelTest.Probe {
        final Map<Integer,String> labels=new HashMap<>();
        String caption;
        int blocks;
        @Override public void redstone(int x,int y) {
            assert x==-31 && y==8;
            blocks++;
        }
        int live,dead,barWidth,timerColor;
        float fuseWidth;
        public void fill(int x,int y,int x2,int y2,int color) {
            assert x>=-134 && x2<=134 && x<x2;
            if(y==5 && (color&0xffffff)==0x78283a) {
                assert x==-x2 || x2-x==1;
                fuseWidth+=(x2-x)*(color>>>24)/255f;
            }
            if(y==37) {
                if(color==UiStyle.CT || color==UiStyle.T) live++;
                else dead++;
            }
            if(y==43 && color==0xffff6e70 || y==59) barWidth=x2-x;
        }
        public String tr(String key,Object... args) {
            return key+Arrays.toString(args);
        }
        public void text(String s,int x,int y,int w,float scale,boolean center,int color) {
            if(y==10) timerColor=color;
            if(y==28) caption=s;
            else labels.put(x,s);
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
            MatchHeader.draw(p,snap,0,attacks,null,.25f);
            assert p.labels.get(-49).equals(attacks?"9":"7");
            assert p.labels.get(49).equals(attacks?"7":"9");
            assert p.labels.get(-91).equals("Team A") && p.labels.get(91).equals("Team B");
            assert p.labels.get(attacks?-99:99).equals("tab.alive[1, 2]");
            assert p.labels.get(6).equals("0:08") && p.timerColor==UiStyle.WARNING;
            assert p.blocks==1 && p.live==3 && p.dead==1 && p.barWidth==66 && Math.abs(p.fuseWidth-16.5f)<.005f;
        }
        for(int ticks=0;ticks<=800;ticks++) {
            var p=new Probe();
            MatchHeader.draw(p,snap,0,true,null,ticks/800f);
            assert Math.abs(p.fuseWidth-66*(ticks/800f))<.005f;
        }
        var paused=new Probe();
        var info=new net.minecraft.nbt.CompoundTag();
        var timers=new MatchHeader.Timers();
        assert timers.status(info,0)==null;
        info.putInt("pauseTicks",1200);
        info.putInt("pauseTotal",2400);
        info.putString("missingPlayer","Player_1");
        timers.sync(info,0);
        var waiting=timers.status(info,0);
        MatchHeader.draw(paused,snap,0,true,waiting,.25f);
        assert paused.labels.get(6).equals("0:08") && paused.barWidth==134 && Math.abs(paused.fuseWidth-16.5f)<.005f;
        assert paused.labels.get(-110).startsWith("shop.pause") && paused.labels.get(-8).equals("Player_1");
        assert paused.labels.get(111).equals("1:00") && paused.live==3 && paused.dead==1;
        info.remove("missingPlayer");
        info.putInt("pauseTotal",60);
        for(int seconds=3;seconds>0;seconds--) {
            info.putInt("pauseTicks",seconds*20-1);
            timers.sync(info,0);
            var resume=timers.status(info,0);
            assert !resume.waiting() && resume.ink()!=waiting.ink();
            var ready=new Probe();
            MatchHeader.draw(ready,snap,0,false,resume,1f);
            assert ready.labels.get(6).equals("0:0"+seconds) && !ready.labels.containsKey(-8);
            assert ready.labels.get(-49).equals("7");
        }
        info.putInt("pauseTicks",0);
        timers.sync(info,0);
        assert timers.status(info,0)==null;
        var normal=new Probe();
        MatchHeader.draw(normal,new MatchBoard(7,9,84,false,false,false,"",rows),0,true,null,1);
        assert normal.blocks==0 && normal.labels.get(0).equals("1:24") && normal.barWidth==0;
        assert normal.caption.equals("tab.round[17]");
        var conceded=new Probe();
        MatchHeader.draw(conceded,new MatchBoard(0,0,8,true,false,false,"",rows,2,false),0,true,null,1);
        assert conceded.caption.equals("menu.surrender[]");
        var start=new MatchBoard(12,12,15,false,false,false,"",rows);
        var ot=new Probe();
        MatchHeader.draw(ot,start,0,false,null,1);
        assert ot.caption.equals("tab.overtime[] 25");
        var first=new MatchBoard(13,12,6,true,false,false,"",rows);
        assert !MatchHeader.finalScore(first) && !MatchHeader.changingSides(first);
        assert MatchHeader.finalScore(new MatchBoard(13,12,6,true,false,false,"",rows,0,false,false));
        assert MatchHeader.finalScore(new MatchBoard(13,12,6,true,false,true,"",rows));
        assert MatchHeader.changingSides(new MatchBoard(6,6,8,true,false,false,"",rows));
        assert !MatchHeader.changingSides(new MatchBoard(12,12,8,true,false,false,"",rows));
        assert MatchHeader.changingSides(new MatchBoard(14,13,8,true,false,false,"",rows));
        assert !MatchHeader.changingSides(new MatchBoard(14,13,8,true,false,false,"",rows,1,true));
        assert !MatchHeader.finalScore(new MatchBoard(15,14,5,true,false,false,"",rows));
        assert MatchHeader.finalScore(new MatchBoard(16,12,5,true,false,false,"",rows));
        var tie=new MatchBoard(15,15,6,true,false,false,"",rows);
        assert MatchHeader.finalScore(tie) && MatchHeader.draw(tie);
        var drawn=new Probe();
        MatchHeader.draw(drawn,tie,0,true,null,1);
        assert drawn.caption.equals("tab.draw[]");
    }
}
