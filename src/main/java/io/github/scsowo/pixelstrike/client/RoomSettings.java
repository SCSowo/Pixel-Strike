package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import java.util.function.Supplier;

import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.RoomChrome.*;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Render summaries from the latest server menu without losing focus on a poll. */
final class RoomSettings {
    private static final int X=72,W=406;
    private RoomSettings() {}
    private static int adminY(ArenaScreen room) {return RoomPage.movement(room.n)?146:82;}
    static Component initial() {return Component.translatableWithFallback("pixelstrike.inventory.initial","初始装备");}
    static Component knives() {return text("knifeAdmin","刀具管理");}

    static void init(ArenaScreen room,int tab) {
        var back=text("returnTab","返回%s",tabName(tab));
        room.setting(new Button(X+W-75,59,75,18,back,b->room.onClose(),s->s.get()){
            @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                g.fill(getX(),59,getX()+75,77,isHoveredOrFocused()?0xff44405e:0xff292b40);
                g.drawCenteredString(Minecraft.getInstance().font,getMessage(),getX()+37,64,WHITE);
            }
        });
        if(RoomPage.movement(room.n)) {
            row(room,83,RUN,text("movement","CS 式移动方式"),
                    ()->text("personalOnly","仅对自己生效").getString(),
                    ()->room.request("csMovement",room.n.getBoolean("csMovement")?"0":"1"));
        }
        if(!(room instanceof ManagementScreen admin) || !room.edit()) return;
        int y=adminY(room);
        row(room,y,MAP,tr("mapSettings"),()->RoomLobby.mapName(room.n),()->room.showPage(RoomPage.MAP));
        row(room,y+29,BOX,text("inventoryAdmin","库存管理"),()->{
            int count=room.n.getInt("gunCount");
            return count>0?text("gunCount","%s 款枪械",count).getString():"";
        },()->{
            if(room.n.getBoolean("gunAdmin")) {
                admin.openingGuns=true;
                PersonalScreen.request("gunAdmin",0,"");
            } else PersonalScreen.load("CT".equals(room.n.getString("team"))?30:0,"");
        });
        row(room,y+58,GUN,GunEditor.text("botPool"),()->{
            int manual=room.n.getInt("manualPools");
            if(!room.n.contains("manualPools")) return "";
            return manual==0?text("auto","自动").getString():text("manual","手动 %s / 4",manual).getString();
        },()->PersonalScreen.request("botPool","CT".equals(room.n.getString("team"))?2:0,"")).active=room.n.getBoolean("botPools");
        if(room.n.contains("profileRevision")) row(room,y+87,BOT,tr("aiProfiles"),()->{
            int a=0,b=0;
            for(int i=0;i<20;i++) if(room.n.getBoolean("bot"+i)) {
                if(io.github.scsowo.pixelstrike.demo.MatchSeats.attacker(i)) a++; else b++;
            }
            return "Team A "+a+"  ·  Team B "+b;
        },()->{admin.openingProfiles=true;room.request("aiProfiles","");});
        if(room.n.getBoolean("gunAdmin")) {
            int bottom=y+(room.n.contains("profileRevision")?116:87);
            row(room,X,bottom,W/2,FLAG,initial(),()->"",
                    ()->PersonalScreen.request("startPool","CT".equals(room.n.getString("team"))?3:1,""));
            row(room,X+W/2,bottom,W/2,BOX,knives(),()->"",()->PersonalScreen.knife("knives",0,""));
        }
    }

    static void headings(GuiGraphics g,ArenaScreen room) {
        if(RoomPage.movement(room.n)) heading(g,64,text("personal","个人设置"));
        if(room.edit()) heading(g,adminY(room)-17,text("admin","管理员设置"));
    }
    private static void heading(GuiGraphics g,int y,Component label) {
        g.fill(X,y-1,X+2,y+9,ACCENT);
        g.drawString(Minecraft.getInstance().font,label,X+7,y,0xffe0d9ff,false);
    }
    private static Button row(ArenaScreen room,int y,int glyph,Component label,Supplier<String> summary,Runnable click) {
        return row(room,X,y,W,glyph,label,summary,click);
    }
    private static Button row(ArenaScreen room,int x,int y,int width,int glyph,Component label,Supplier<String> summary,Runnable click) {
        boolean toggle=glyph==RUN;
        int h=toggle?36:29;
        var button=new Button(x,y,width,h,label,b->click.run(),s->s.get()) {
            @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                var font=Minecraft.getInstance().font;
                boolean over=active && isHoveredOrFocused();
                int r=x+width,mid=y+h/2;
                g.fill(x,y,r,y+h,0xff3c3b56);
                g.fill(x+1,y+1,r-1,y+h,over?0xff353450:0xff202237);
                if(over) g.fill(x,y,x+2,y+h,ACCENT);
                icon(g,glyph,x+10,mid-5,10,active?ACCENT:MUTED);
                g.drawString(font,label,x+27,mid-(toggle?10:4),active?WHITE:MUTED,false);
                if(toggle) {
                    g.drawString(font,summary.get(),x+27,mid+2,0xffbabcd0,false);
                    boolean on=room.n.getBoolean("csMovement");
                    g.fill(r-31,mid-6,r-10,mid+6,on?ACCENT:0xff505269);
                    int knob=on?r-20:r-29;
                    g.fill(knob,mid-4,knob+8,mid+4,on?0xff201d33:WHITE);
                } else {
                    String value=MapScreen.shorten(font,summary.get(),218);
                    g.drawString(font,value,r-25-font.width(value),mid-4,0xffc3c4d9,false);
                    icon(g,NEXT,r-17,mid-4,8,active?WHITE:MUTED);
                }
            }
        };
        room.setting(button);
        return button;
    }
}
