package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;

import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Local highlight is separate from both the server's map and a confirmed vote. */
final class RoomMaps {
    private static final int X=368, WIDTH=170, PAGE=4;
    private int selected;

    static net.minecraft.network.chat.MutableComponent goal(CompoundTag menu) {
        return Component.translatableWithFallback("pixelstrike.vote.goal","%s 票开赛",menu.getInt("voteNeed"));
    }

    static int index(ListTag rows,CompoundTag menu,int selected) {
        int best=0,score=-1,mine=-1;
        for(int i=0;i<rows.size();i++) {
            int slot=rows.getCompound(i).getInt("slot");
            if(slot==selected) return i;
            if(slot==menu.getInt("voteMine")) mine=i;
            int rank=menu.getInt("votes"+slot)*2+(slot==menu.getInt("slot")?1:0);
            if(rank>score) {
                best=i;
                score=rank;
            }
        }
        return mine>=0?mine:best;
    }

    private static String name(CompoundTag row) {
        String name=row.getString("name");
        return name.isBlank()?tr("slot",row.getInt("slot")).getString():name;
    }

    private void preview(ArenaScreen room,int slot) {
        var screen=new MapScreen(room.n,room);
        screen.focusSlot(slot);
        Minecraft.getInstance().setScreen(screen);
    }

    void render(GuiGraphics g,ArenaScreen room,Font font) {
        var menu=room.n;
        var rows=menu.getList("maps",Tag.TAG_COMPOUND);
        if(rows.isEmpty()) {
            g.drawCenteredString(font,tr("noMaps"),X+WIDTH/2,155,MUTED);
            return;
        }
        int need=menu.getInt("voteNeed");
        int focus=index(rows,menu,selected);
        // Pin the target between polls so a new leader cannot redirect a pending click.
        selected=rows.getCompound(focus).getInt("slot");
        int first=focus/PAGE*PAGE;
        for(int i=first;i<Math.min(first+PAGE,rows.size());i++) {
            var row=rows.getCompound(i);
            int slot=row.getInt("slot"),y=76+(i-first)*36;
            int votes=menu.getInt("votes"+slot);
            boolean mine=menu.getInt("voteMine")==slot;
            boolean chosen=need>0?i==focus:slot==room.slot;
            boolean over=room.hover(X,y,WIDTH,30);
            g.fill(X,y,X+WIDTH,y+30,over?0xff443d60:chosen?SELECTED:0xff1e293a);
            if(chosen) g.fill(X,y,X+2,y+30,ACCENT);
            String tally=need>0?votes+"/"+need:slot==room.slot?tr("currentMap").getString():"";
            int right=X+WIDTH-8-font.width(tally);
            int baseline=y+(need>0?7:11);
            g.drawString(font,"#"+slot,X+8,baseline,MUTED,false);
            if(mine) {
                String tag=Component.translatableWithFallback("pixelstrike.vote.mine","已投").getString();
                g.drawString(font,tag,right-8-font.width(tag),baseline,ACCENT,false);
                right-=font.width(tag)+8;
            }
            g.drawString(font,MapScreen.shorten(font,name(row),right-X-36),X+28,baseline,WHITE,false);
            g.drawString(font,tally,X+WIDTH-8-font.width(tally),baseline,chosen?ACCENT:MUTED,false);
            if(need>0) {
                g.fill(X+8,y+22,X+WIDTH-8,y+24,0xff101927);
                g.fill(X+8,y+22,X+8+(WIDTH-16)*Math.min(votes,need)/need,y+24,ACCENT);
            }
            room.hit(X,y,WIDTH,30,()->{
                if(need>0) selected=slot;
                else if(room.edit() && slot!=room.slot) room.request("selectMap",Integer.toString(slot));
                else preview(room,slot);
            });
        }

        var target=rows.getCompound(focus);
        int slot=target.getInt("slot");
        room.buttonLabel(g,X,224,rows.size()>PAGE?82:WIDTH,
                Component.translatableWithFallback("pixelstrike.room.preview","地图预览"),ACCENT,false,()->preview(room,slot));
        if(rows.size()>PAGE) {
            if(first>0) room.chip(g,456,224,20,"prev",ACCENT,()->selected=rows.getCompound(first-PAGE).getInt("slot"));
            g.drawCenteredString(font,(first/PAGE+1)+"/"+((rows.size()+PAGE-1)/PAGE),497,230,MUTED);
            if(first+PAGE<rows.size()) room.chip(g,518,224,20,"next",ACCENT,()->selected=rows.getCompound(first+PAGE).getInt("slot"));
        }
        if(need<=0) return;
        boolean mine=menu.getInt("voteMine")==slot;
        var action=mine?Component.translatableWithFallback("pixelstrike.vote.mine","已投"):
                menu.getInt("voteMine")!=0?Component.translatableWithFallback("pixelstrike.vote.change","改投"):
                Component.translatableWithFallback("pixelstrike.vote.cast","投票");
        action.append("  "+MapScreen.shorten(font,name(target),WIDTH-font.width(action)-20));
        room.buttonLabel(g,X,ArenaScreen.FOOTER,WIDTH,action,mine?MUTED:ACCENT,!mine,
                mine?null:()->room.request("voteStart",Integer.toString(slot)));
    }
}
