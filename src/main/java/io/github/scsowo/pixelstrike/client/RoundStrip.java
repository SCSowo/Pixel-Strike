package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.RoundClock;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** TAB and the archive use the same spacing and breaks. Only played rounds are selectable. */
final class RoundStrip {
    static final int HEIGHT=39;
    private static final int GAP=5;
    static final int LEGACY=RoundClock.REGULATION+1;

    static int slots(boolean solo,boolean overtime,int played) {
        if(solo) return LEGACY;
        if(overtime || played>LEGACY) return RoundClock.MAX_ROUNDS;
        return played==LEGACY?LEGACY:RoundClock.REGULATION;
    }

    @FunctionalInterface interface Target {
        boolean hover(int left,int top,int width,int number);
    }

    static void drawBoard(ReviewPanel.Surface g,int right,int y,String history,int slots,int ct,int t) {
        boolean show=ct>=0 && ct<=4 && t>=0 && t<=4;
        draw(g,0,show?right-50:right,y,history,slots,0,null);
        if(!show) return;
        g.fill(right-57,y+5,right-56,y+33,0x7898aec4);
        g.text(g.tr("tab.lossBonus"),right-31,y+15,50,.9f,true,WHITE);
        for(int i=0;i<4;i++) {
            int x=right-52+i*11;
            g.fill(x,y+7,x+9,y+9,i<ct?CT:0xff414b56);
            g.fill(x,y+29,x+9,y+31,i<t?T:0xff414b56);
        }
    }

    static int draw(ReviewPanel.Surface g,int left,int right,int y,String history,int slots,int selected,Target target) {
        boolean overtime=slots==RoundClock.MAX_ROUNDS;
        int step=overtime?12:15,mark=step-2;
        int breaks=overtime?3:slots==LEGACY?2:1;
        int start=right-12-(slots*step-2+breaks*GAP);
        if(start-left<52) g.text(g.tr("tab.history"),left+7,y+15,start-left-9,.8f,false,0xffadbdcb);
        else g.label(g.tr("tab.history"),left+13,y+14,start-left-17,0xffadbdcb);
        int preview=selected;
        int x=start;
        for(int i=0;i<slots;i++,x+=step) {
            if(i==RoundClock.HALF || i==RoundClock.REGULATION || i==RoundClock.REGULATION+RoundClock.OT_HALF) {
                x+=GAP;
                g.fill(x-4,y+5,x-3,y+33,overtime && i==RoundClock.REGULATION?UiStyle.ACCENT:0x7898aec4);
            }
            if(i>=history.length()) {
                g.fill(x,y+18,x+mark,y+20,0x50435263);
                continue;
            }
            int number=i+1;
            boolean hover=target!=null && target.hover(x-1,y+1,step,number);
            if(hover) preview=number;
            if(hover || selected==number) g.fill(x-1,y+1,x+mark+1,y+HEIGHT-1,0x30b8a5ff);
            char reason=history.charAt(i);
            boolean attack=ReviewStats.attackWon(reason);
            g.fill(x,y+18,x+mark,y+20,attack?T:CT);
            g.outcome(x+mark/2,y+(attack?28:10),reason,overtime?.625f:.75f);
        }
        return preview;
    }
}
