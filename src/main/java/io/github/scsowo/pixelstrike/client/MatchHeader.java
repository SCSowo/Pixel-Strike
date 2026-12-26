package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.ObjectiveTime;
import io.github.scsowo.pixelstrike.network.MatchBoard;
import net.minecraft.nbt.CompoundTag;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Shared score strip. Only the public scoreboard is needed to count living players. */
final class MatchHeader {
    private MatchHeader() {}

    record Pause(int ticks,int total,String missing) {
        static Pause read(CompoundTag info) {
            int ticks=info.getInt("pauseTicks");
            return ticks<=0?null:new Pause(ticks,Math.max(ticks,info.getInt("pauseTotal")),info.getString("missingPlayer"));
        }
        boolean waiting() {return !missing.isEmpty();}
        int ink() {return waiting()?0xffffcb70:0xff88e5b5;}
        String time() {return ObjectiveTime.display(ObjectiveTime.seconds(ticks));}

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
            ui.fill(mid-half,59,mid-half+Math.max(1,Math.round(2f*half*ticks/total)),61,ink());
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
            int width=Math.round(33*Math.max(0,Math.min(1,progress)));
            ui.fill(mid-33,5,mid+33,43,0xff231824);
            if(width>0) {
                ui.fill(mid-width,5,mid+width,43,0xff78283a);
                ui.fill(mid-width,5,mid+width,7,0xffff6e70);
            }
            // Small timer pack with two terminals and a lit display.
            int x=mid-23;
            ui.fill(x-4,11,x+4,22,0xffffe5dd);
            ui.fill(x-3,9,x-1,11,0xffffe5dd);
            ui.fill(x+1,9,x+3,11,0xffffe5dd);
            ui.fill(x-3,13,x+3,16,0xff461520);
            ui.fill(x-2,18,x+2,20,0xffaa263d);
        }
        ui.text(timer,planted?mid+6:mid,10,planted?48:64,1.45f,true,tint);
        if(pause!=null) pause.draw(ui,mid);
        int round=board.t()+board.ct()+(board.result()?0:1);
        ui.text(ui.tr("tab.round",round),mid,28,64,.9f,true,MUTED);
    }

    private static void team(ReviewPanel.Surface ui,int mid,boolean left,boolean attack,int score,int alive,int total) {
        int side=left?-1:1,ink=attack?T:CT;
        int x=mid+side*99;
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
