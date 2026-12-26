package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.ObjectiveTime;
import io.github.scsowo.pixelstrike.demo.RoundClock;
import io.github.scsowo.pixelstrike.network.MatchBoard;
import net.minecraft.nbt.CompoundTag;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Shared score strip. Only the public scoreboard is needed to count living players. */
final class MatchHeader {
    static final int TEAM_CENTER=99;
    private MatchHeader() {}

    static boolean finalScore(MatchBoard board) {
        if(board==null || !board.result()) return false;
        if(board.surrenderedBy()!=0) return true;
        // An old server can still end a 12:12 tie with one decider. Solo has the same target.
        if(board.solo() || !board.overtime()) return Math.max(board.t(),board.ct())>=RoundClock.TARGET;
        return RoundClock.finished(board.t(),board.ct());
    }

    static boolean draw(MatchBoard board) {
        return board.result() && board.surrenderedBy()==0 && board.overtime()
                && RoundClock.draw(board.t(),board.ct());
    }

    static boolean changingSides(MatchBoard board) {
        if(board.solo() || !board.result() || finalScore(board)) return false;
        int rounds=board.t()+board.ct();
        return rounds==RoundClock.HALF || board.overtime() && rounds==RoundClock.REGULATION+RoundClock.OT_HALF;
    }

    static int round(MatchBoard board) {return board.t()+board.ct()+(board.result()?0:1);}

    static double now() {
        var mc=net.minecraft.client.Minecraft.getInstance();
        return mc.level==null?0:mc.level.getGameTime()+(double)mc.getFrameTime();
    }

    static final class Timers {
        final HudCountdown round=new HudCountdown(),pause=new HudCountdown();

        void sync(CompoundTag info,double now) {
            int waiting=info.getInt("pauseTicks");
            round.sync(info.getInt("timerTicks"),info.getInt("timerTotal"),waiting>0,now);
            pause.sync(waiting,info.getInt("pauseTotal"),false,now);
        }

        Pause status(CompoundTag info,double now) {
            if(info.getInt("pauseTicks")<=0) return null;
            return new Pause(pause.left(now),Math.max(1,info.getInt("pauseTotal")),info.getString("missingPlayer"));
        }
    }

    record Pause(float ticks,int total,String missing) {
        boolean waiting() {return !missing.isEmpty();}
        int ink() {return waiting()?0xffffcb70:0xff88e5b5;}
        String time() {return ObjectiveTime.display(ObjectiveTime.seconds((int)Math.ceil(ticks)));}

        void draw(ReviewPanel.Surface ui,int mid) {
            int half=BoardLayout.HEADER_HALF;
            ui.fill(mid-half,43,mid+half,60,waiting()?0xfa322717:0xfa10372b);
            int x=waiting()?mid-125:mid-27;
            if(waiting()) {
                ui.fill(x,47,x+3,56,ink());
                ui.fill(x+5,47,x+8,56,ink());
                ui.text(ui.tr("shop.pause"),mid-110,47,91,.95f,false,ink());
                ui.fill(mid-15,47,mid-14,56,0x55ffffff);
                ui.text(missing,mid-8,47,94,.95f,false,WHITE);
            } else {
                for(int i=0;i<5;i++) ui.fill(x+i,47+i,x+i+1,56-i,ink());
            }
            ui.text(time(),mid+(waiting()?111:6),46,40,1.15f,true,ink());
            HudBar.fill(ui::fill,mid-half,59,2*half,2,ticks/total,ink());
        }
    }

    static void draw(ReviewPanel.Surface ui,MatchBoard board,int mid,boolean aAttacks,Pause pause,float progress) {
        int a=0,b=0,aliveA=0,aliveB=0;
        for(var row:board.rows()) {
            if(row.attacker()==aAttacks) {
                a++;
                if(row.alive()) aliveA++;
            } else {
                b++;
                if(row.alive()) aliveB++;
            }
        }
        int half=BoardLayout.HEADER_HALF;
        ui.fill(mid-half,5,mid+half,43,0xf509111d);
        team(ui,mid,true,aAttacks,aAttacks?board.t():board.ct(),aliveA,a);
        team(ui,mid,false,!aAttacks,aAttacks?board.ct():board.t(),aliveB,b);
        boolean planted=board.planted();
        int seconds=board.seconds();
        int tint=planted && seconds<=10?WARNING:planted?T:WHITE;
        String timer=ObjectiveTime.display(seconds);
        if(planted) {
            ui.fill(mid-33,5,mid+33,43,0xff231824);
            HudBar.centered(ui::fill,mid,5,33,38,progress,0xff78283a);
            HudBar.centered(ui::fill,mid,5,33,2,progress,0xffff6e70);
            ui.redstone(mid-31,8);
        }
        ui.text(timer,planted?mid+6:mid,10,planted?48:64,1.45f,true,tint);
        if(pause!=null) pause.draw(ui,mid);
        else if(planted) {
            int halfWidth=BoardLayout.HEADER_HALF;
            ui.fill(mid-halfWidth,43,mid+halfWidth,45,0xff3e2331);
            HudBar.centered(ui::fill,mid,43,halfWidth,2,progress,0xffff6e70);
        }
        int round=round(board);
        String caption;
        if(board.surrenderedBy()!=0) caption=ui.tr("menu.surrender");
        else if(draw(board)) caption=ui.tr("tab.draw");
        else if(board.overtime()) caption=ui.tr("tab.overtime")+(round>RoundClock.REGULATION?" "+round:"");
        else caption=ui.tr("tab.round",round);
        ui.text(caption,mid,28,64,.9f,true,board.overtime() && board.surrenderedBy()==0?ACCENT:MUTED);
    }

    private static void team(ReviewPanel.Surface ui,int mid,boolean left,boolean attack,int score,int alive,int total) {
        int side=left?-1:1,ink=attack?T:CT;
        int x=mid+side*TEAM_CENTER;
        ui.fill(x-35,5,x+35,43,0x25000000|(ink&0xffffff));
        ui.fill(x-35,5,x+35,7,ink);
        ui.outcome(x+side*25,15,attack?'B':'D',.85f);
        ui.text((left?ReviewStats.Team.A:ReviewStats.Team.B).label(),x-side*8,11,46,1,true,WHITE);
        ui.text(ui.tr("tab.alive",alive,total),x,24,66,1,true,ink);
        ui.text(Integer.toString(score),mid+side*49,16,28,1.9f,true,ink);
        // One segment per seat, filled from the score outwards on both teams.
        for(int i=0;i<total;i++) {
            int start=mid+side*(66+i*66/total);
            int end=mid+side*(65+(i+1)*66/total);
            ui.fill(Math.min(start,end),37,Math.max(start,end),41,i<alive?ink:0xff394351);
        }
    }
}
