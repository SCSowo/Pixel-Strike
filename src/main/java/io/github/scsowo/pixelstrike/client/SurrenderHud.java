package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.MatchSeats;
import io.github.scsowo.pixelstrike.demo.ObjectiveTime;
import net.minecraft.nbt.CompoundTag;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** A team-private ballot anchored to the player's own side of the score strip. */
record SurrenderHud(int id,int yes,int need,int total,double expires,boolean mine,boolean voted,
                    boolean attack,boolean left,int duration,double opened,double changed,float from) {
    private static final int WIDTH=156, HEIGHT=54, GAP=3;
    static final int EDGE=MatchHeader.TEAM_CENTER+WIDTH/2;
    static final int GREEN=0xff83e6ab, EMPTY=0xff394558;

    static SurrenderHud read(CompoundTag store,double now,SurrenderHud previous) {
        if(!store.contains("surrender")) return null;
        var n=store.getCompound("surrender");
        int ticks=n.getInt("ticks"),total=n.getInt("total"),need=n.getInt("need"),yes=n.getInt("yes");
        String team=store.getString("team");
        boolean attack=team.equals("T");
        if(!attack && !team.equals("CT") || ticks<=0 || total>MatchSeats.CASUAL ||
                need>total || yes<0 || yes>=need) return null;
        int id=n.getInt("id");
        boolean same=previous!=null && previous.id==id && previous.expires>now;
        boolean steady=same && previous.yes==yes;
        return new SurrenderHud(id,yes,need,total,now+ticks,n.getBoolean("mine"),
                n.getBoolean("voted"),attack,attack!=store.getCompound("board").getBoolean("swapped"),
                n.getInt("duration"),same?previous.opened:now,steady?previous.changed:now,
                steady?previous.from:same?previous.lit(now):0);
    }

    private static float ease(double ticks) {
        float t=(float)Math.max(0,Math.min(1,1-ticks/3.5));
        return 1-t*t*t;
    }

    float lit(double now) {return from+(yes-from)*ease(now-changed);}
    float offset(double now) {return 7*(1-ease(now-opened));}

    int bottom(boolean paused) {return BoardLayout.headerHeight(paused)+GAP+HEIGHT;}

    void draw(ReviewPanel.Surface ui,boolean paused,double now) {
        int seconds=ObjectiveTime.seconds((int)Math.ceil(expires-now));
        if(seconds<=0) return;
        int x=left?-EDGE:EDGE-WIDTH, y=bottom(paused)-HEIGHT;
        int ink=attack?T:CT;
        ui.fill(x,y,x+WIDTH,y+HEIGHT,0xf509111d);
        ui.fill(x,y,x+WIDTH,y+2,EMPTY);
        HudBar.fill(ui::fill,x,y,WIDTH,2,duration>0?(float)((expires-now)/duration):1,ink);
        ui.label(ui.tr(mine?"ui.surrender_mine":"ui.surrender_mate"),x+7,y+6,WIDTH-43,ink);
        ui.label(ui.tr("ui.surrender_question"),x+7,y+18,WIDTH-43,WHITE);
        ui.center(seconds+"s",x+WIDTH-20,y+6,31,seconds<=5?WARNING:MUTED);
        ui.center(yes+"/"+need,x+WIDTH-20,y+18,31,WHITE);
        // Each segment is one eligible human. The fraction is the same threshold shown in F6.
        int span=WIDTH-12;
        float count=lit(now);
        for(int i=0;i<total;i++) {
            int start=x+7+i*span/total, end=x+5+(i+1)*span/total;
            if(count<i+1) ui.fill(start,y+30,end,y+36,EMPTY);
            HudBar.fill(ui::fill,start,y+30,end-start,6,count-i,GREEN);
        }
        if(voted) {
            ui.center(ui.tr("menu.surrenderVoted"),x+WIDTH/2,y+41,WIDTH-14,MUTED);
        } else {
            ui.center(ui.tr("ui.surrender_accept"),x+WIDTH/4,y+41,WIDTH/2-6,GREEN);
            ui.center(ui.tr("ui.surrender_decline"),x+3*WIDTH/4,y+41,WIDTH/2-6,WARNING);
        }
    }
}
