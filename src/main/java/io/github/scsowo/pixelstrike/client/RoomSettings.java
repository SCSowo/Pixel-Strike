package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.RoomChrome.*;
import static io.github.scsowo.pixelstrike.client.VanillaIcons.*;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Personal preferences and full-width links to server management pages. */
final class RoomSettings {
    private static final int X=72,W=406;
    private RoomSettings() {}
    private static int adminY(ArenaScreen room) {return RoomPage.movement(room.n)?146:82;}
    static Component initial() {return Component.translatableWithFallback("pixelstrike.inventory.initial","初始装备");}
    static Component inventory() {return text("inventoryAdmin","库存管理");}

    static void init(ArenaScreen room) {
        if(RoomPage.movement(room.n)) {
            row(room,83,RUN,text("movement","CS 式移动方式"),
                    ()->room.request("csMovement",room.n.getBoolean("csMovement")?"0":"1"));
        }
        if(!(room instanceof ManagementScreen admin) || !room.edit()) return;
        int y=adminY(room);
        row(room,y,MAP,tr("mapSettings"),admin::openMaps);
        row(room,y+29,BOX,inventory(),()->{
            if(room.n.getBoolean("gunAdmin")) admin.openEquipment("gunAdmin",0);
            else PersonalScreen.load("CT".equals(room.n.getString("team"))?30:0,"");
        });
        row(room,y+58,GUN,GunEditor.text("botPool"),()->{
            if(room.n.getBoolean("botBoard")) admin.openEquipment("botBoard",0);
            else admin.openEquipment("botPool","CT".equals(room.n.getString("team"))?2:0);
        }).active=room.n.getBoolean("botPools");
        if(room.n.contains("profileRevision")) row(room,y+87,BOT,tr("aiProfiles"),()->{
            admin.openingProfiles=true;
            room.request("aiProfiles","");
        });
        if(room.n.getBoolean("gunAdmin")) {
            int bottom=y+(room.n.contains("profileRevision")?116:87);
            row(room,bottom,FLAG,initial(),
                    ()->admin.openEquipment("startPool","CT".equals(room.n.getString("team"))?3:1));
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
    private static Button row(ArenaScreen room,int y,VanillaIcons glyph,Component label,Runnable click) {
        boolean toggle=glyph==RUN;
        int h=toggle?36:29;
        var button=new Button(X,y,W,h,label,b->click.run(),s->s.get()) {
            @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                var font=Minecraft.getInstance().font;
                boolean over=active && isHoveredOrFocused();
                int x=X,r=X+W,mid=y+h/2;
                g.fill(x,y,r,y+h,0xff3c3b56);
                g.fill(x+1,y+1,r-1,y+h,over?0xff353450:0xff202237);
                if(over) g.fill(x,y,x+2,y+h,ACCENT);
                if(!active) g.setColor(.5f,.5f,.5f,1);
                glyph.draw(g,x+8,mid-7,14,active?ACCENT:MUTED);
                if(!active) g.setColor(1,1,1,1);
                g.drawString(font,label,x+27,mid-(toggle?10:4),active?WHITE:MUTED,false);
                if(toggle) {
                    g.drawString(font,text("personalOnly","仅对自己生效"),x+27,mid+2,0xffbabcd0,false);
                    boolean on=room.n.getBoolean("csMovement");
                    checkbox(g,r-20,mid,on,over);
                } else {
                    NEXT.draw(g,r-17,mid-4,8,active?WHITE:MUTED);
                }
            }
        };
        room.setting(button);
        return button;
    }
}
