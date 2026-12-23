package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.ObjectiveTime;
import io.github.scsowo.pixelstrike.network.MatchBoard;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Shared score strip. Only the public scoreboard is needed to count living players. */
final class MatchHeader {
    private MatchHeader() {}

    static void draw(ReviewPanel.Surface ui,MatchBoard board,int mid,boolean aAttacks,boolean paused,float progress) {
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
        boolean planted=board.planted() && !paused;
        int seconds=board.seconds();
        int tint=paused?ACCENT:planted && seconds<=10?WARNING:planted?T:WHITE;
        String timer=paused?ui.tr("shop.pause"):planted?"C4 "+seconds:ObjectiveTime.display(seconds);
        if(planted) {
            ui.fill(mid-33,5,mid+33,43,0xff48202d);
            if(progress>0) {
                ui.fill(mid-half,43,mid+half,46,0xff382733);
                ui.fill(mid-half,43,mid-half+Math.round(2f*half*Math.min(1f,progress)),46,tint);
            }
        }
        ui.text(timer,mid,10,64,paused?1f:1.45f,true,tint);
        int round=board.t()+board.ct()+(board.result()?0:1);
        ui.text(ui.tr("tab.round",round),mid,28,64,.9f,true,MUTED);
    }

    private static void team(ReviewPanel.Surface ui,int mid,boolean left,boolean attack,int score,int alive,int total) {
        int side=left?-1:1,ink=attack?T:CT;
        int x=mid+side*99;
        ui.fill(x-35,5,x+35,43,0x25000000|(ink&0xffffff));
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
