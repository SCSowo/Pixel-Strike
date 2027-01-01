package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import io.github.scsowo.pixelstrike.client.RoomPage.Tab;
import static io.github.scsowo.pixelstrike.client.VanillaIcons.*;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Shared 550 x 306 canvas. Drawing and hit testing use the same centered set of visible tabs. */
final class RoomChrome {
    private static final int STEP=70;
    private static final ResourceLocation SKY=ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/room_sky.png");
    private RoomChrome() {}

    static Component text(String key,String fallback,Object... args) {
        return Component.translatableWithFallback("pixelstrike.room."+key,fallback,args);
    }

    private static Component tabName(Tab tab) {
        return switch(tab) {
            case HOME -> text("home","主页");
            case LOCKER -> ArenaScreen.tr("loadout");
            case HISTORY -> text("stats","战绩");
            case SETTINGS -> text("preferences","设置");
            case BATTLE -> text("battle","对战");
        };
    }

    private static VanillaIcons icon(Tab tab) {
        return switch(tab) {
            case HOME -> HOME;
            case LOCKER -> BOX;
            case HISTORY -> TROPHY;
            case SETTINGS -> GEAR;
            case BATTLE -> BATTLE;
        };
    }

    static void background(GuiGraphics g) {
        g.blit(SKY,0,0,550,306,0f,0f,1100,612,1100,612);
    }

    static void versus(GuiGraphics g,int x,int y) {
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x+12,y+8,0);
        var font=Minecraft.getInstance().font;
        float scale=Math.min(2f,24f/Math.max(1,font.width("VS")));
        pose.scale(scale,scale,1);
        g.drawCenteredString(font,"VS",0,-4,WHITE);
        pose.popPose();
    }

    static Tab hit(double x,double y,ArenaScreen room) {
        if(room==null || y<0 || y>=44) return null;
        if(RoomPage.settings(room.n)!=RoomPage.ROOM && x>=512 && x<538 && y>=9 && y<35) return Tab.SETTINGS;
        var tabs=room.tabs();
        int start=(MenuPage.W-tabs.size()*STEP)/2;
        if(x<start || x>=start+tabs.size()*STEP) return null;
        return tabs.get((int)(x-start)/STEP);
    }

    static void draw(GuiGraphics g,int mx,int my,Tab tab,ArenaScreen room) {
        var font=Minecraft.getInstance().font;
        background(g);
        g.fill(0,0,550,44,0xef0b0d1b);
        g.fill(0,44,550,45,0xff212234);
        logo(g,14,9,26);
        var title=switch(tab){
            case HOME -> text("directory","房间大厅");
            case LOCKER -> text("locker","我的库存");
            case HISTORY -> text("history","全服战绩");
            case SETTINGS -> tabName(tab);
            case BATTLE -> {
                if(RoomPage.directory(room.n) && !room.n.getBoolean("active")) {
                    int id=room.n.getInt("roomId");
                    yield roomName(id);
                }
                var titleKey=room.n.getBoolean("active")?"live":"room";
                var name=ArenaScreen.tr(titleKey);
                yield RoomPage.directory(room.n)?name.copy().append(" #"+room.n.getInt("roomId")):name;
            }
        };
        g.drawString(font,"PIXEL STRIKE",46,10,ACCENT,false);
        g.pose().pushPose();
        g.pose().translate(46,23,0);
        g.pose().scale(1.18f,1.18f,1);
        g.drawString(font,MapScreen.shorten(font,title.getString(),102),0,0,WHITE,true);
        g.pose().popPose();
        var over=hit(mx,my,room);
        var tabs=room==null?java.util.List.<Tab>of():room.tabs();
        int start=(MenuPage.W-tabs.size()*STEP)/2;
        for(int i=0;i<tabs.size();i++) {
            var target=tabs.get(i);
            int x=start+STEP*i;
            if(tab==target) {
                g.fillGradient(x,0,x+STEP,44,0x00b8a5ff,0x24b8a5ff);
                g.fill(x+6,43,x+STEP-6,45,ACCENT);
            } else if(over==target) g.fill(x,0,x+STEP,44,0x12b8a5ff);
            int ink=target==tab||over==target?WHITE:0xffb8bad3;
            if(target==Tab.HOME && tabs.contains(Tab.BATTLE)) {
                VanillaIcons.arrow(g,x+7,17,10,180,ink);
                var back=text("backHome","回主页");
                g.drawString(font,MapScreen.shorten(font,back.getString(),STEP-27),x+22,18,ink,false);
                g.fill(x+STEP-1,12,x+STEP,32,0xff35344b);
                continue;
            }
            var name=tabName(target);
            int left=x+(STEP-20-font.width(name))/2;
            icon(target).draw(g,left,14,16,ink);
            g.drawString(font,name,left+20,18,ink,false);
        }
        if(room!=null && RoomPage.settings(room.n)!=RoomPage.ROOM) {
            boolean lit=over==Tab.SETTINGS || tab==Tab.SETTINGS;
            if(lit) g.fill(515,12,535,32,0xff222137);
            GEAR.draw(g,517,14,16,lit?ACCENT:0xffb8bad3);
        }
    }

    static Component roomName(int id) {
        return id==1?text("publicRoom","公共房间  #%s",id):text("customRoom","房间  #%s",id);
    }
}
