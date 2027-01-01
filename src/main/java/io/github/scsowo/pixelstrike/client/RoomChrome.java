package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Shared 550 x 306 canvas and navigation for the four room destinations. */
final class RoomChrome {
    static final int RUN=0,MAP=1,BOT=2,GUN=3,GEAR=4,FLAG=5,NEXT=6,EYE=7,SWAP=8,PLAY=9,
            BOX=10,BATTLE=11,TROPHY=12,DOWN=13,MORE=14,TRASH=15;
    private static final int[] NAV={BATTLE,BOX,TROPHY};
    private static final ItemStack SWORD=new ItemStack(Items.IRON_SWORD),CHEST=new ItemStack(Items.CHEST),
            JOURNAL=new ItemStack(Items.WRITABLE_BOOK),CHART=new ItemStack(Items.MAP);
    private static final int START=170,STEP=70;
    private static final ResourceLocation SKY=ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/room_sky.png");
    private static final ResourceLocation ICONS=ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/room_icons.png");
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

    static void icon(GuiGraphics g,int glyph,int x,int y,int size,int color) {
        ItemStack item=switch(glyph) {
            case BATTLE -> SWORD;
            case BOX -> CHEST;
            case TROPHY -> JOURNAL;
            case MAP -> CHART;
            default -> null;
        };
        if(item!=null) {
            var pose=g.pose();
            pose.pushPose();
            pose.translate(x+size*.5f,y+size*.5f,-125);
            pose.scale(size/16f,size/16f,1);
            g.renderItem(item,-8,-8);
            if(glyph==BATTLE) {
                pose.translate(0,0,2);
                pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-90));
                g.renderItem(item,-8,-8);
            }
            pose.popPose();
            return;
        }
        g.setColor((color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f,1);
        g.blit(ICONS,x,y,size,size,glyph*16f,0f,16,16,256,34);
        g.setColor(1,1,1,1);
    }

    static void versus(GuiGraphics g,int x,int y) {
        g.setColor(.05f,.04f,.12f,1);
        g.blit(ICONS,x+1,y+2,24,16,0f,17f,26,17,256,34);
        g.setColor(1,1,1,1);
        g.blit(ICONS,x,y,24,16,0f,17f,26,17,256,34);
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
            icon(g,NAV[i],left,14,16,tab==i?ACCENT:ink);
            if(active && i!=0) g.setColor(1,1,1,1);
            g.drawString(font,name,left+20,18,ink,false);
        }
        if(gear) {
            if(over==3 || tab==3) g.fill(515,12,535,32,0xff222137);
            icon(g,GEAR,519,16,12,over==3||tab==3?ACCENT:0xffb8bad3);
        }
    }
}
