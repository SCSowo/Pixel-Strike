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
    private static MatchBoard board,last;
    private static net.minecraft.nbt.CompoundTag tv;
    private static long tvTime;
    private record Frag(String from,String gun,String to,boolean attacker,long time) {}
    private static final java.util.Deque<Frag> feed=new java.util.ArrayDeque<>();
    static void face(GuiGraphics g,Minecraft mc,java.util.UUID id,int x,int y,int size) {
        var info=mc.getConnection()==null?null:mc.getConnection().getPlayerInfo(id);
        PlayerFaceRenderer.draw(g,info==null?DefaultPlayerSkin.getDefaultSkin(id):info.getSkinLocation(),x,y,size);
    }
    private static String weapon(String id) {
        if(id.equals("empty")) return "";
        return id.substring(id.indexOf(':')+1).replace('_',' ').toUpperCase(java.util.Locale.ROOT);
    }
    static void overlay(net.minecraft.nbt.CompoundTag tag) {
        long now=net.minecraft.Util.getMillis();
        if(tag.getString("overlay").equals("tv")) {tv=tag;tvTime=now;}
        else if(tag.getString("overlay").equals("frag")) {
            feed.addFirst(new Frag(tag.getString("killer"),weapon(tag.getString("gun")),
                    tag.getString("victim"),tag.getBoolean("attack"),now));
            if(feed.size()>5) feed.removeLast();
        }
    }
    @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        last=null;wasHeld=loggedDraw=false;accept(MatchBoard.EMPTY);
    }
    static boolean reviewable() {return last!=null;}
    static void review(net.minecraft.client.gui.screens.Screen parent) {
        if(last==null) return;
        var mc=Minecraft.getInstance();
        var game=new net.minecraft.nbt.CompoundTag();
        game.putInt("ct",last.ct());
        game.putInt("t",last.t());
        game.putInt("self",-1);
        game.putBoolean("solo",last.solo());
        game.putString("history",last.history());
        var rows=new net.minecraft.nbt.ListTag();
        for(var r:last.rows()) {
            var row=new net.minecraft.nbt.CompoundTag();
            row.putUUID("id",r.id());
            row.putString("name",r.name());
            row.putBoolean("attack",r.attacker());
            row.putIntArray("total",new int[]{r.kills(),r.deaths(),r.assists(),r.damage(),r.awards()});
            if(mc.player!=null && r.id().equals(mc.player.getUUID())) game.putInt("self",rows.size());
            rows.add(row);
        }
        game.put("rows",rows);
        var games=new net.minecraft.nbt.ListTag();
        games.add(game);
        var data=new net.minecraft.nbt.CompoundTag();
        data.putString("msg","records");
        data.put("games",games);
        mc.setScreen(new PersonalScreen(data,parent));
    }
    private static boolean finalScore(MatchBoard b) {
        return b!=null && b.result() && Math.max(b.ct(),b.t())>=RoundClock.TARGET;
    }
    static boolean forced() {return halftime() || (finalScore(board) && board.seconds()<=6);}
    @SubscribeEvent public static void chat(net.minecraftforge.client.event.ClientChatReceivedEvent.System e) {
        if(board==null || world!=Minecraft.getInstance().level) return;
        var text=e.getMessage().getString();
        int split=text.indexOf(" 被 ");
        if(split>0 && text.endsWith(" 击倒了") && text.length()>split+7) {
            String victim=text.substring(0,split),killer=text.substring(split+3,text.length()-4);
            if(board.rows().stream().anyMatch(row->row.name().equals(victim))
                    && board.rows().stream().anyMatch(row->row.name().equals(killer))) {
                e.setCanceled(true);
                return;
            }
        }
        if(e.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                && t.getKey().startsWith("death.") && t.getArgs().length>0) {
            String who=t.getArgs()[0] instanceof Component name?name.getString():String.valueOf(t.getArgs()[0]);
            if(board.rows().stream().anyMatch(r->r.name().equals(who))) e.setCanceled(true);
        }
    }
    private static void live(GuiGraphics g,Minecraft mc) {
        if(board==null || mc.screen!=null || mc.options.hideGui || world!=mc.level) return;
        long now=net.minecraft.Util.getMillis();
        feed.removeIf(f->now-f.time>5200);
        int y=10;
        var font=mc.font;
        for(var f:feed) {
            int right=g.guiWidth()-6;
            String gun="  "+f.gun+"  ";
            int x=right-8-font.width(f.from+gun+f.to);
            g.fill(x-3,y-3,right,y+11,0xc90b121b);
            g.drawString(font,f.from,x,y,f.attacker?T:CT,false);
            x+=font.width(f.from);
            g.drawString(font,gun,x,y,WHITE,false);
            g.drawString(font,f.to,x+font.width(gun),y,f.attacker?CT:T,false);
            y+=16;
        }
        if(tv==null || now-tvTime>2000 || ShopScreen.enrolled()) return;
        var pose=g.pose();pose.pushPose();
        float scale=Math.min(1f,Math.min(g.guiWidth()/460f,g.guiHeight()/260f));
        pose.scale(scale,scale,1);
        int width=(int)(g.guiWidth()/scale),mid=width/2;
        g.fill(mid-89,5,mid+89,32,0xef101927);
        g.fill(mid-89,5,mid-28,7,CT);g.fill(mid+28,5,mid+89,7,T);
        g.drawCenteredString(font,"CT  "+board.ct(),mid-58,11,CT);
        g.drawCenteredString(font,board.t()+"  T",mid+58,11,T);
        g.drawCenteredString(font,board.planted()?"C4 "+board.seconds():ObjectiveTime.display(board.seconds()),mid,11,WHITE);
        g.drawCenteredString(font,tv.getString("map")+"   /   "+(board.result()?"回合结束":"第 "+(board.ct()+board.t()+1)+" 回合"),mid,22,MUTED);
        int a=0,b=0;
        for(var row:board.rows()) {
            boolean t=row.attacker();
            int x=t?width-119:5,top=(int)(g.guiHeight()/scale)-144+(t?a++:b++)*26;
            int color=t?T:CT;
            var n=tv.getCompound(row.id().toString());
            int hp=Math.max(0,Math.min(100,n.getInt("hp")));
            g.fill(x,top,x+114,top+24,0xd00b1522);
            face(g,mc,row.id(),x+3,top+3,16);
            g.drawString(font,font.plainSubstrByWidth(row.name(),60),x+22,top+2,hp==0?MUTED:color,false);
            g.drawString(font,hp==0?"×":""+hp,x+90,top+2,WHITE,false);
            if(hp>0) {
                g.drawString(font,font.plainSubstrByWidth(n.getBoolean("carrier")?"C4":weapon(n.getString("gun")),48),x+22,top+12,MUTED,false);
                g.drawString(font,"$"+n.getInt("cash"),x+73,top+12,0xffa1e5b2,false);
                g.fill(x,top+22,x+114*hp/100,top+24,color);
            }
        }
        pose.popPose();
    }
    private static ClientLevel world;
    private static long received,opened=-1;

    public static void accept(MatchBoard next) {
        board=next.rows().isEmpty() ? null : next;
        if(board==null) {tv=null;feed.clear();}
        else if(finalScore(board)) last=board;
        world=board==null ? null : Minecraft.getInstance().level;
        if (world!=null) received=world.getGameTime();
        else opened=-1;
    }

    static int sideColor(java.util.UUID id) {
        if(board!=null) for(var row:board.rows()) if(row.id().equals(id)) return row.attacker()?T:CT;
        return WHITE;
    }

    public static Boolean glow(net.minecraft.world.entity.Entity entity) {
        var mc=Minecraft.getInstance();
        if(board==null || board.solo() || world==null || mc.level!=world || mc.player==null
                || entity==mc.player || entity.level()!=world || world.getGameTime()-received>60) return null;
        MatchBoard.Row self=null,other=null;
        for(var row:board.rows()) {
            if(row.id().equals(mc.player.getUUID())) self=row;
            if(row.id().equals(entity.getUUID())) other=row;
        }
        if(self==null || other==null) return null;
        return other.alive() && self.attacker()==other.attacker() && entity!=mc.getCameraEntity();
    }

    static int awards(java.util.UUID id) {
        if(board!=null && world==Minecraft.getInstance().level)
            for(var row:board.rows()) if(row.id().equals(id)) return row.awards();
        return 0;
    }

    static boolean halftime() {
        return ShopScreen.enrolled() && board!=null && world!=null && world==Minecraft.getInstance().level &&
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

    private static boolean wasHeld, loggedDraw;
    private static long lastPressLog=-1000;

    private static boolean tab(Minecraft mc) {
        return mc.isWindowActive() && org.lwjgl.glfw.GLFW.glfwGetKey(mc.getWindow().getWindow(),
                org.lwjgl.glfw.GLFW.GLFW_KEY_TAB)==org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    // Other mods can own the vanilla player-list mapping. Poll TAB only in gameplay.
    static boolean held(Minecraft mc) {
        return mc.screen==null && (mc.options.keyPlayerList.isDown()
                || ((board!=null || ShopScreen.enrolled()) && tab(mc)));
    }

    @SubscribeEvent public static void inspect(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if(event.phase!=net.minecraftforge.event.TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();
        boolean down=mc.player!=null && mc.screen==null && (mc.options.keyPlayerList.isDown() || tab(mc));
        if(!down) {wasHeld=false;loggedDraw=false;return;}
        if(wasHeld) return;
        wasHeld=true;
        long now=net.minecraft.Util.getMillis();
        if(now-lastPressLog<1000) return;
        lastPressLog=now;
        PixelStrike.LOGGER.info("[Board] TAB={} binding={} mappedDown={} enrolled={} rows={} ageTicks={} hidden={} visible={}",
                tab(mc),mc.options.keyPlayerList.getKey().getName(),mc.options.keyPlayerList.isDown(),
                ShopScreen.enrolled(),board==null?0:board.rows().size(),
                world!=null && world==mc.level?world.getGameTime()-received:-1,mc.options.hideGui,visible(mc));
    }

    private static boolean visible(Minecraft mc) {
        if (world!=mc.level || world==null || world.getGameTime()-received>200) {
            if (board!=null) accept(MatchBoard.EMPTY);
            return false;
        }
        return mc.player!=null && mc.screen==null && !mc.options.hideGui && (forced() || held(mc));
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
        if (!visible(mc)) { opened=-1;live(e.getGuiGraphics(),mc);return; }
        var g=e.getGuiGraphics();
        g.flush();
        g.pose().pushPose();
        try {
            g.pose().setIdentity();
            draw(g,mc,board);
            g.flush();
        } finally {
            g.pose().popPose();
        }
        if(!loggedDraw && held(mc) && net.minecraft.Util.getMillis()-lastPressLog<1000) {
            loggedDraw=true;
            PixelStrike.LOGGER.info("[Board] rendered rows={} gui={}x{}",board.rows().size(),
                    e.getGuiGraphics().guiWidth(),e.getGuiGraphics().guiHeight());
        }
    }
    private static void draw(GuiGraphics g,Minecraft mc,MatchBoard b) {
        var font=mc.font;
        int ct=(int)b.rows().stream().filter(r -> !r.attacker()).count();
        int slots=Math.max(b.solo() ? 1 : 5,Math.max(ct,b.rows().size()-ct));
        int section=slots*17+14;
        int h=51+section*(b.solo() ? 1 : 2)+41;
        var layout=BoardLayout.fit(g.guiWidth(),g.guiHeight(),h,false,ShopScreen.hasReport());
        float s=layout.scale();
        long now=net.minecraft.Util.getMillis();
        if (opened<0) opened=now;
        float slide=Math.max(0,1-(now-opened)/140f);
        var pose=g.pose();
        pose.pushPose();
        ShopScreen.report(g,mc,layout);
        pose.translate(layout.left(),layout.top()-Math.round(8*slide*slide*s),250);
        pose.scale(s,s,1);
        g.fillGradient(0,0,W,h,0xf3111924,0xf1090d16);
        g.fill(0,0,W/2,1,CT);
        g.fill(W/2,0,W,1,T);
        g.drawString(font,text(b.solo() ? "solo" : "match"),13,12,WHITE,false);
        g.drawCenteredString(font,"CT  "+b.ct(),199,12,CT);
        g.drawCenteredString(font,b.t()+"  T",285,12,T);
        g.drawCenteredString(font,finalScore(b)?"—":b.planted() ? "C4 "+b.seconds() : ObjectiveTime.display(b.seconds()),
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
