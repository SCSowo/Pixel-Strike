package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.ObjectiveTime;
import io.github.scsowo.pixelstrike.demo.RoundClock;
import io.github.scsowo.pixelstrike.network.MatchBoard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class MatchView {
    private static final int W=484, CT=0xff9cddff, T=0xffff9bbf, WHITE=0xfff5f7ff, MUTED=0xffadbdcb;
    private static final int[] columns={241,278,315,352,397,450};
    private static final String[] labels={"ping","kills","deaths","assists","damage","mvp"};
    private static MatchBoard board;
    private static ClientLevel world;
    private static long received,opened=-1;

    public static void accept(MatchBoard next) {
        board=next.rows().isEmpty() ? null : next;
        world=board==null ? null : Minecraft.getInstance().level;
        if (world!=null) received=world.getGameTime();
        else opened=-1;
    }

    static int sideColor(java.util.UUID id) {
        if(board!=null) for(var row:board.rows()) if(row.id().equals(id)) return row.attacker()?T:CT;
        return WHITE;
    }

    static int awards(java.util.UUID id) {
        if(board!=null && world==Minecraft.getInstance().level)
            for(var row:board.rows()) if(row.id().equals(id)) return row.awards();
        return 0;
    }

    static boolean halftime() {
        return board!=null && world!=null && world==Minecraft.getInstance().level &&
                world.getGameTime()-received<=60 && !board.solo() && board.result()
                && board.t()+board.ct()==RoundClock.HALF;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void name(net.minecraftforge.client.event.RenderNameTagEvent e) {
        var mc=Minecraft.getInstance();
        if(board==null || board.solo() || world==null || world!=mc.level || mc.player==null ||
                !(e.getEntity() instanceof net.minecraft.world.entity.player.Player other) ||
                other==mc.player || world.getGameTime()-received>60) return;
        Boolean mine=null,theirs=null;
        for(var row:board.rows()) {
            if(row.id().equals(mc.player.getUUID())) mine=row.attacker();
            if(row.id().equals(other.getUUID())) theirs=row.attacker();
        }
        if(mine!=null && theirs!=null && !mine.equals(theirs))
            e.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    private static boolean visible(Minecraft mc) {
        if (world!=mc.level || world==null || world.getGameTime()-received>60) {
            if (board!=null) accept(MatchBoard.EMPTY);
            return false;
        }
        return mc.player!=null && mc.screen==null && !mc.options.hideGui && (halftime() || mc.options.keyPlayerList.isDown());
    }

    @SubscribeEvent
    public static void vanilla(RenderGuiOverlayEvent.Pre e) {
        if (e.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_LIST.id()) && visible(Minecraft.getInstance()))
            e.setCanceled(true);
    }

    private static Component text(String key,Object... args) {
        return Component.translatable("pixelstrike.tab."+key,args);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void opening(net.minecraftforge.client.event.ScreenEvent.Opening e) {
        if(ShopScreen.enrolled() && ShopScreen.journey(e.getNewScreen())) e.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void render(RenderGuiEvent.Post e) {
        var mc=Minecraft.getInstance();
        if (!visible(mc)) { opened=-1; return; }
        var g=e.getGuiGraphics();
        var font=mc.font;
        var b=board;
        int ct=(int)b.rows().stream().filter(r -> !r.attacker()).count();
        int slots=Math.max(b.solo() ? 1 : 5,Math.max(ct,b.rows().size()-ct));
        int section=slots*17+14;
        int h=51+section*(b.solo() ? 1 : 2)+41;
        float s=Math.min(1f,Math.min(g.guiWidth()*0.67f/W,g.guiHeight()*0.74f/h));
        long now=net.minecraft.Util.getMillis();
        if (opened<0) opened=now;
        float slide=Math.max(0,1-(now-opened)/140f);
        var pose=g.pose();
        pose.pushPose();
        int inset=Math.min(130,Math.min(g.guiHeight()/3,g.guiWidth()/4))+13;
        ShopScreen.report(g,mc,inset);
        s=Math.min(s,(g.guiWidth()-inset-5)/W);
        pose.translate(Math.round(Math.max(inset,(g.guiWidth()-W*s)/2)),Math.round((g.guiHeight()-h*s)/2-8*slide*slide),250);
        pose.scale(s,s,1);
        g.fillGradient(0,0,W,h,0xf3111924,0xf1090d16);
        g.fill(0,0,W/2,1,CT);
        g.fill(W/2,0,W,1,T);
        g.drawString(font,text(b.solo() ? "solo" : "match"),13,12,WHITE,false);
        g.drawCenteredString(font,"CT  "+b.ct(),199,12,CT);
        g.drawCenteredString(font,b.t()+"  T",285,12,T);
        g.drawCenteredString(font,b.planted() ? "C4 "+b.seconds() : ObjectiveTime.display(b.seconds()),
                242,12,b.planted() ? T : WHITE);
        int number=b.t()+b.ct()+(b.result() ? 0 : 1);
        var round=Math.max(b.t(),b.ct())>=RoundClock.TARGET ? text("final")
                : number==RoundClock.MAX_ROUNDS ? text("decider") : text("round",number);
        g.drawString(font,round,W-14-font.width(round),12,MUTED,false);
        g.fill(12,29,W-12,30,0x445e768b);
        g.drawString(font,text("player"),99,36,MUTED,false);
        for (int i=0;i<columns.length;i++) g.drawCenteredString(font,text(labels[i]),columns[i],36,MUTED);
        section(g,mc,b,false,49,section);
        int mid=49+section;
        g.drawString(font,text("history"),13,mid+14,MUTED,false);
        for (int i=0;i<RoundClock.MAX_ROUNDS;i++) {
            int x=89+i*15+(i>=RoundClock.HALF ? 5 : 0)+(i>=24 ? 5 : 0);
            if(i==RoundClock.HALF || i==24) g.fill(x-4,mid+5,x-3,mid+33,0x7898aec4);
            g.fill(x,mid+18,x+13,mid+20,0x50435263);
            if (i>=b.history().length()) continue;
            char result=b.history().charAt(i);
            boolean t=result=='T' || result=='B';
            g.fill(x,mid+18,x+13,mid+20,t ? T : CT);
            RoundBanner.outcome(g,x+6,mid+(t ? 28 : 10),result,0.75f);
        }
        if (!b.solo()) section(g,mc,b,true,mid+39,section);
        pose.popPose();
    }

    private static void section(GuiGraphics g,Minecraft mc,MatchBoard b,boolean t,int top,int height) {
        int color=b.solo() ? WHITE : t ? T : CT;
        var font=mc.font;
        g.fillGradient(6,top,W-6,top+height-2,0x20000000|(color&0xffffff),0x05000000|(color&0xffffff));
        g.fill(6,top,8,top+height-2,color);
        int total=0,alive=0;
        for (var row:b.rows()) {
            if (row.attacker()!=t) continue;
            int y=top+7+17*total++;
            if (row.alive()) alive++;
            boolean self=mc.player.getUUID().equals(row.id());
            if (self) {
                g.fill(70,y,W-10,y+16,0x36000000|(color&0xffffff));
                g.fill(70,y,72,y+16,color);
            } else if (total%2==1) g.fill(70,y,W-10,y+16,0x10ffffff);
            var info=mc.getConnection().getPlayerInfo(row.id());
            var skin=info==null ? DefaultPlayerSkin.getDefaultSkin(row.id()) : info.getSkinLocation();
            PlayerFaceRenderer.draw(g,skin,80,y+2,12);
            if (!row.alive()) {
                g.fill(80,y+2,92,y+14,0xc0101520);
                g.drawCenteredString(font,"×",86,y+4,MUTED);
            }
            int ink=row.alive() ? color : 0xff87919d;
            g.drawString(font,font.plainSubstrByWidth(row.name(),118),99,y+4,ink,false);
            int[] values={info==null ? -1 : info.getLatency(),row.kills(),row.deaths(),row.assists(),
                    row.damage(),row.awards()};
            for (int i=0;i<values.length;i++)
                g.drawCenteredString(font,values[i]<0 ? "-" : Integer.toString(values[i]),columns[i],y+4,ink);
        }
        int cy=top+height/2;
        if (b.solo()) {
            g.drawCenteredString(font,text("solo"),39,cy-5,WHITE);
            return;
        }
        RoundBanner.icon(g,39,cy-30,!t,1.05f);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(39,cy-15,0);
        pose.scale(2.4f,2.4f,1);
        g.drawCenteredString(font,Integer.toString(t ? b.t() : b.ct()),0,0,color);
        pose.popPose();
        g.drawCenteredString(font,t ? "T" : "CT",39,cy+10,color);
        g.drawCenteredString(font,text("alive",alive,total),39,cy+25,MUTED);
    }
}
