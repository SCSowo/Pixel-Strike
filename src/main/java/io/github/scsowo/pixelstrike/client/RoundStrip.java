package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.RoundClock;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** TAB's fixed slots. The archive adds hit testing only for rounds that were played. */
final class RoundStrip {
    static final int HEIGHT=39;
    private static final int STEP=15,MARK=13,GAP=5;
    private static final int TRACK_WIDTH=(RoundClock.MAX_ROUNDS-1)*STEP+2*GAP+MARK;

    @FunctionalInterface interface Target {
        boolean hover(int left,int top,int width,int number);
    }

    static void drawBoard(ReviewPanel.Surface g,int right,int y,String history,int ct,int t) {
        boolean show=ct>=0 && ct<=4 && t>=0 && t<=4;
        draw(g,0,show?right-50:right,y,history,0,null);
        if(!show) return;
        g.fill(right-57,y+5,right-56,y+33,0x7898aec4);
        g.text(g.tr("tab.lossBonus"),right-31,y+15,50,.9f,true,WHITE);
        for(int i=0;i<4;i++) {
            int x=right-52+i*11;
            g.fill(x,y+7,x+9,y+9,i<ct?CT:0xff414b56);
            g.fill(x,y+29,x+9,y+31,i<t?T:0xff414b56);
        }
    }

    static int draw(ReviewPanel.Surface g,int left,int right,int y,String history,int selected,Target target) {
        int start=right-12-TRACK_WIDTH;
        if(start-left<52) g.text(g.tr("tab.history"),left+7,y+15,start-left-9,.8f,false,0xffadbdcb);
        else g.label(g.tr("tab.history"),left+13,y+14,start-left-17,0xffadbdcb);
        int preview=selected;
        for(int i=0;i<RoundClock.MAX_ROUNDS;i++) {
            int x=start+i*STEP+(i>=RoundClock.HALF?GAP:0)+(i>=2*RoundClock.HALF?GAP:0);
            if(i==RoundClock.HALF || i==2*RoundClock.HALF) g.fill(x-4,y+5,x-3,y+33,0x7898aec4);
            if(i>=history.length()) {
                g.fill(x,y+18,x+MARK,y+20,0x50435263);
                continue;
            }
            int number=i+1;
            boolean hover=target!=null && target.hover(x-1,y+1,STEP,number);
            if(hover) preview=number;
            if(hover || selected==number) g.fill(x-1,y+1,x+MARK+1,y+HEIGHT-1,0x30b8a5ff);
            char reason=history.charAt(i);
            boolean attack=ReviewStats.attackWon(reason);
            g.fill(x,y+18,x+MARK,y+20,attack?T:CT);
            g.outcome(x+6,y+(attack?28:10),reason,.75f);
        }
        return preview;
    }
}
