package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import static io.github.scsowo.pixelstrike.client.VanillaIcons.*;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Shared 550 x 306 canvas and navigation for the four room destinations. */
final class RoomChrome {
    private static final VanillaIcons[] NAV={BATTLE,BOX,TROPHY};
    private static final int START=170,STEP=70;
    private static final ResourceLocation SKY=ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/room_sky.png");
    private RoomChrome() {}

    static Component text(String key,String fallback,Object... args) {
        return Component.translatableWithFallback("pixelstrike.room."+key,fallback,args);
    }

    static Component tabName(int tab) {
        return switch(tab) {
            case 1 -> ArenaScreen.tr("loadout");
            case 2 -> text("stats","战绩");
            case 3 -> text("preferences","设置");
            default -> text("battle","对战");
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

    static int hit(double x,double y,boolean active,boolean gear) {
        if(y<0 || y>=44) return -1;
        if(gear && x>=512 && x<538 && y>=9 && y<35) return 3;
        if(x<START || x>=START+3*STEP) return -1;
        int tab=(int)(x-START)/STEP;
        return active && tab!=0?-1:tab;
    }

    static void draw(GuiGraphics g,int mx,int my,int tab,boolean active,boolean gear) {
        var font=Minecraft.getInstance().font;
        background(g);
        g.fill(0,0,550,44,0xef0b0d1b);
        g.fill(0,44,550,45,0xff212234);
        logo(g,14,9,26);
        var title=switch(tab){
            case 1 -> text("locker","我的库存");
            case 2 -> text("history","全服战绩");
            case 3 -> tabName(3);
            default -> ArenaScreen.tr(active?"live":"room");
        };
        g.drawString(font,"PIXEL STRIKE",46,10,ACCENT,false);
        g.pose().pushPose();
        g.pose().translate(46,23,0);
        g.pose().scale(1.18f,1.18f,1);
        g.drawString(font,title,0,0,WHITE,true);
        g.pose().popPose();
        int over=hit(mx,my,active,gear);
        for(int i=0;i<3;i++) {
            int x=START+STEP*i;
            if(tab==i) {
                g.fillGradient(x,0,x+STEP,44,0x00b8a5ff,0x24b8a5ff);
                g.fill(x+6,43,x+STEP-6,45,ACCENT);
            } else if(over==i) g.fill(x,0,x+STEP,44,0x12b8a5ff);
            int ink=i==tab||over==i?WHITE:active&&i!=0?0xff57586d:0xffb8bad3;
            var name=tabName(i);
            int left=x+(STEP-20-font.width(name))/2;
            if(active && i!=0) g.setColor(.45f,.45f,.5f,1);
            NAV[i].draw(g,left,14,16,tab==i?ACCENT:ink);
            if(active && i!=0) g.setColor(1,1,1,1);
            g.drawString(font,name,left+20,18,ink,false);
        }
        if(gear) {
            if(over==3 || tab==3) g.fill(515,12,535,32,0xff222137);
            GEAR.draw(g,517,14,16,over==3||tab==3?ACCENT:0xffb8bad3);
        }
    }
}
