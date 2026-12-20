package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.RoundClock;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** The same two tracks in TAB and the archive. Each icon belongs to the side that won that round. */
final class RoundStrip {
    static final int WIDTH=458,HEIGHT=46;

    @FunctionalInterface interface Target {
        boolean hover(int left,int top,int width,int number);
    }

    static int draw(ReviewPanel.Surface g,int x,int y,String history,int selected,Target target) {
        g.fill(x,y,x+WIDTH,y+HEIGHT,0xff0e151d);
        int n=Math.min(RoundClock.MAX_ROUNDS,history.length());
        if(n==0) return 0;
        int preview=selected;
        int stride=Math.min(20,382/n),start=x+65+(382-stride*n)/2;
        for(int i=0;i<n;i++) {
            int num=i+1,left=start+stride*i+(i<RoundClock.HALF?0:6),cx=left+stride/2;
            if(i==RoundClock.HALF) g.fill(left-4,y+4,left-2,y+42,0xff596268);
            boolean hover=target!=null && target.hover(left,y+1,stride,num);
            if(hover) preview=num;
            boolean attack=ReviewStats.attackWon(history.charAt(i)),on=hover || selected==num;
            int color=attack?T:CT;
            if(on) g.fill(left,y+1,left+stride,y+45,0x30b8a5ff);
            int top=y+(attack?29:3);
            g.fill(left+1,top,left+stride-1,top+14,attack?0xff633649:0xff2c5878);
            int edge=y+(attack?42:3);
            g.fill(left+1,edge,left+stride-1,edge+2,on?ACCENT:color);
            g.outcome(cx,top+(attack?6:8),history.charAt(i),.75f);
            if(on) g.fill(left,y+18,left+stride,y+28,ACCENT);
            g.text(""+num,cx,y+20,stride,.85f,true,on?0xff151b23:MUTED);
        }
        g.center(g.tr("tab.history"),x+31,y+10,56,MUTED);
        g.text(preview==0?""+n:preview+"/"+n,x+31,y+25,57,1.2f,true,preview==0?WHITE:ACCENT);
        return preview;
    }
}
