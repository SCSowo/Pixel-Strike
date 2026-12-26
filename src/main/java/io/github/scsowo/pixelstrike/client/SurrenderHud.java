package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.MatchSeats;
import io.github.scsowo.pixelstrike.demo.ObjectiveTime;
import net.minecraft.nbt.CompoundTag;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** A team-private ballot anchored to the player's own side of the score strip. */
record SurrenderHud(int id,int yes,int need,int total,long expires,boolean mine,boolean voted,
                    boolean attack,boolean left) {
    private static final int WIDTH=156, HEIGHT=54, GAP=3;
    static final int EDGE=MatchHeader.TEAM_CENTER+WIDTH/2;
    static final int GREEN=0xff83e6ab, EMPTY=0xff394558;

    static SurrenderHud read(CompoundTag store,long now) {
        if(!store.contains("surrender")) return null;
        var n=store.getCompound("surrender");
        int ticks=n.getInt("ticks"),total=n.getInt("total"),need=n.getInt("need"),yes=n.getInt("yes");
        String team=store.getString("team");
        boolean attack=team.equals("T");
        if(!attack && !team.equals("CT") || ticks<=0 || total>MatchSeats.CASUAL ||
                need>total || yes<0 || yes>=need) return null;
        return new SurrenderHud(n.getInt("id"),yes,need,total,now+ticks,n.getBoolean("mine"),
                n.getBoolean("voted"),attack,attack!=store.getCompound("board").getBoolean("swapped"));
    }

    int bottom(boolean paused) {return BoardLayout.headerHeight(paused)+GAP+HEIGHT;}

    void draw(ReviewPanel.Surface ui,boolean paused,long now) {
        int seconds=ObjectiveTime.seconds((int)(expires-now));
        if(seconds<=0) return;
        int x=left?-EDGE:EDGE-WIDTH, y=bottom(paused)-HEIGHT;
        int ink=attack?T:CT;
        ui.fill(x,y,x+WIDTH,y+HEIGHT,0xf509111d);
        ui.fill(x,y,x+WIDTH,y+2,ink);
        ui.label(ui.tr(mine?"ui.surrender_mine":"ui.surrender_mate"),x+7,y+6,WIDTH-43,ink);
        ui.label(ui.tr("ui.surrender_question"),x+7,y+18,WIDTH-43,WHITE);
        ui.center(seconds+"s",x+WIDTH-20,y+6,31,seconds<=5?WARNING:MUTED);
        ui.center(yes+"/"+need,x+WIDTH-20,y+18,31,WHITE);
        // Each segment is one eligible human. The fraction is the same threshold shown in F6.
        int span=WIDTH-12;
        for(int i=0;i<total;i++)
            ui.fill(x+7+i*span/total,y+30,x+5+(i+1)*span/total,y+36,i<yes?GREEN:EMPTY);
        if(voted) {
            ui.center(ui.tr("menu.surrenderVoted"),x+WIDTH/2,y+41,WIDTH-14,MUTED);
        } else {
            ui.center(ui.tr("ui.surrender_accept"),x+WIDTH/4,y+41,WIDTH/2-6,GREEN);
            ui.center(ui.tr("ui.surrender_decline"),x+3*WIDTH/4,y+41,WIDTH/2-6,WARNING);
        }
    }
}
