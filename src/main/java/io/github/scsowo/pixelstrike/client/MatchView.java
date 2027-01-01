package io.github.scsowo.pixelstrike.client;

import java.util.Map;
import java.util.HashMap;
import java.util.UUID;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.Soundtrack;
import io.github.scsowo.pixelstrike.demo.ObjectiveTime;
import io.github.scsowo.pixelstrike.demo.RoundClock;
import io.github.scsowo.pixelstrike.network.MatchBoard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import static io.github.scsowo.pixelstrike.client.MatchHeader.finalScore;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class MatchView {
    private static final int W=484, CT=UiStyle.CT, T=UiStyle.T, WHITE=0xfff5f7ff, MUTED=0xffadbdcb;
    private static final int[] columns={249,284,319,354,397,450};
    private static final int CASH=205;
    private static final String[] labels={"ping","kills","deaths","assists","damage","mvp"};
    private static MatchBoard board,last;
    private static final java.util.Map<java.util.UUID,MatchBoard.Row> roster=new java.util.HashMap<>();
    private static java.util.UUID pendingAce;
    private static BroadcastHud tv;
    private static long tvTime;
    private record Frag(String from,WeaponIcon gun,String to,boolean attacker,long time) {}
    private static final java.util.Deque<Frag> feed=new java.util.ArrayDeque<>();
    static void face(GuiGraphics g,Minecraft mc,java.util.UUID id,int x,int y,int size) {
        var info=mc.getConnection()==null?null:mc.getConnection().getPlayerInfo(id);
        if(info!=null) {
            PlayerFaceRenderer.draw(g,info.getSkinLocation(),x,y,size);
            return;
        }
        var data=ShopScreen.enrolled()?ShopScreen.boardInfo():tv==null?null:tv.boardInfo();
        byte code=data==null?0:data.getCompound("botSkins").getByte(id.toString());
        PlayerFaceRenderer.draw(g,BotRenderer.skin(code,id),x,y,size);
    }
    static void seatFace(GuiGraphics g,Minecraft mc,CompoundTag data,int seat,int x,int y,int size) {
        UUID id=data.getUUID("u"+seat);
        byte code=data.getByte("botSkin"+seat);
        if(code==0) face(g,mc,id,x,y,size);
        else PlayerFaceRenderer.draw(g,BotRenderer.skin(code,id),x,y,size);
    }
    private static final Map<UUID,Long> recentVictims=new HashMap<>();
    static void clock(io.github.scsowo.pixelstrike.demo.HudClock tick) {
        if(tv==null || ShopScreen.enrolled() || !tick.apply(tv.boardInfo(),null)) return;
        tv.timers.sync(tv.boardInfo(),MatchHeader.now());
        tvTime=net.minecraft.Util.getMillis();
    }
    static void overlay(CompoundTag tag) {
        long now=net.minecraft.Util.getMillis();
        if(tag.getString("overlay").equals("tv")) {tv=new BroadcastHud(tag,tv);tvTime=now;}
        else if(tag.getString("overlay").equals("ace") && tag.hasUUID("player")) {
            pendingAce=tag.getUUID("player");
        }
        else if(tag.getString("overlay").equals("frag")) {
            if(tag.contains("ffaDeath") && tag.hasUUID("victimId")) {
                if(!FfaHud.frag(tag,now)) return;
            } else if(tag.hasUUID("victimId")) {
                recentVictims.values().removeIf(t->now-t>1500);
                if(recentVictims.putIfAbsent(tag.getUUID("victimId"),now)!=null) return;
            }
            TacticalReplay.frag(tag);
            feed.addFirst(new Frag(tag.getString("killer"),WeaponIcon.read(tag,"",tag.getString("gun")),
                    tag.getString("victim"),tag.getBoolean("attack"),now));
            if(feed.size()>5) feed.removeLast();
        }
    }
    @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        HeadshotFeedback.clear();
        TacticalReplay.clear();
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
        if(last.overtime()) game.putBoolean("overtime",true);
        if(last.surrenderedBy()!=0) {
            game.putInt("surrenderedBy",last.surrenderedBy());
            game.putBoolean("swapped",last.switched());
        }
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
    private static boolean broadcasting(long now) {
        return tv!=null && now-tvTime<=2000 && !ShopScreen.enrolled();
    }
    static BoardLayout.Broadcast broadcastLayout(GuiGraphics g) {
        if(board==null || ffaInfo()!=null || !broadcasting(net.minecraft.Util.getMillis())) return null;
        int t=0;
        for(var row:board.rows()) if(row.attacker()) t++;
        return BoardLayout.broadcast(g.guiWidth(),g.guiHeight(),Math.max(t,board.rows().size()-t));
    }
    private static boolean playerHeader() {
        return board!=null && !board.solo() && ShopScreen.enrolled()
                && ShopScreen.boardInfo().hasUUID("matchBar");
    }

    private static boolean stripVisible(Minecraft mc) {
        return mc.screen==null && !mc.options.hideGui && !held(mc) && !forced();
    }

    // F7 normally enlarges the radar. Consume only a new press while the choice is on screen,
    // including repeats of that same press after the server has acknowledged the vote.
    private static int capturedMapKey=GLFW.GLFW_KEY_UNKNOWN;
    @SubscribeEvent public static void voteKey(net.minecraftforge.client.event.InputEvent.Key event) {
        int key=event.getKey();
        if(key!=GLFW.GLFW_KEY_F7 && key!=GLFW.GLFW_KEY_F8) return;
        if(key==capturedMapKey) {
            if(event.getAction()==GLFW.GLFW_REPEAT) WatchView.drain(ArenaKeys.MAP);
            else capturedMapKey=GLFW.GLFW_KEY_UNKNOWN;
        }
        if(event.getAction()!=GLFW.GLFW_PRESS) return;
        var mc=Minecraft.getInstance();
        var vote=ShopScreen.ballot();
        if(vote==null || vote.voted() || world!=mc.level || !playerHeader() || !stripVisible(mc)) return;
        if(ArenaKeys.MAP.matches(key,event.getScanCode())) {
            capturedMapKey=key;
            WatchView.drain(ArenaKeys.MAP);
        }
        ArenaScreen.voteSurrender(vote.id(),key==GLFW.GLFW_KEY_F7?"yes":"no");
    }

    @SubscribeEvent public static void scoreStrip(net.minecraftforge.client.event.CustomizeGuiOverlayEvent.BossEventProgress e) {
        var mc=Minecraft.getInstance();
        if(world!=mc.level || !playerHeader()) return;
        var info=ShopScreen.boardInfo();
        var bar=e.getBossEvent();
        if(!bar.getId().equals(info.getUUID("matchBar"))) return;
        e.setCanceled(true);
        if(!stripVisible(mc)) {
            e.setIncrement(0);
            return;
        }
        var g=e.getGuiGraphics();
        float scale=BoardLayout.playerScale(g.guiWidth(),g.guiHeight());
        e.setIncrement((int)Math.ceil(ShopScreen.headerHeight()*scale)+3);
        g.pose().pushPose();
        g.pose().translate(g.guiWidth()/2,e.getY()-12,0);
        g.pose().scale(scale,scale,1);
        var painter=new ReviewPainter(g,mc);
        double now=MatchHeader.now();
        var pause=ShopScreen.timers.status(info,now);
        float progress=ShopScreen.timers.round.fraction(now,pause!=null?info.getFloat("fuseFraction"):bar.getProgress());
        MatchHeader.draw(painter,board,0,!info.getBoolean("swapped"),pause,progress);
        var vote=ShopScreen.ballot();
        if(vote!=null) {
            g.pose().pushPose();
            g.pose().translate(0,vote.offset(now),0);
            vote.draw(painter,pause!=null,now);
            g.pose().popPose();
        }
        if(pause==null && !board.planted()) {
            int half=BoardLayout.HEADER_HALF;
            g.fill(-half,43,half,45,0xff343e50);
            HudBar.fill(g::fill,-half,43,2*half,2,progress,switch(bar.getColor()) {
                case BLUE -> CT;
                case GREEN -> 0xff8bd5a5;
                default -> MUTED;
            });
        }
        g.pose().popPose();
    }

    private static final int FEED_MS=5200;

    public static boolean showingFrags() {
        var mc=Minecraft.getInstance();
        if(board==null || board.solo() || mc.level!=world || mc.player==null || mc.screen!=null
                || mc.options.hideGui || feed.isEmpty() || held(mc) || forced()) return false;
        long now=net.minecraft.Util.getMillis();
        return now-feed.getFirst().time<=FEED_MS && (ShopScreen.enrolled() || broadcasting(now));
    }

    private static void live(GuiGraphics g,Minecraft mc) {
        if(board==null || mc.screen!=null || mc.options.hideGui || world!=mc.level) return;
        long now=net.minecraft.Util.getMillis();
        feed.removeIf(f->now-f.time>FEED_MS);
        var layout=broadcastLayout(g);
        boolean broadcast=layout!=null;
        var font=mc.font;
        float scale=broadcast?layout.scale():1;
        if(broadcast) {
            g.pose().pushPose();
            g.pose().scale(scale,scale,1);
        }
        int width=(int)(g.guiWidth()/scale);
        int right=width-6,limit=Math.min(105,(width/2-48)/2);
        boolean ffa=ffaInfo()!=null;
        int y=ffa?(width<800?52:36):broadcast?6:width<600?36:6;
        if(!broadcast && playerHeader()) {
            float scaleHud=BoardLayout.playerScale(width,g.guiHeight());
            var vote=ShopScreen.ballot();
            boolean rightVote=vote!=null && !vote.left();
            int edge=rightVote?SurrenderHud.EDGE:BoardLayout.HEADER_HALF;
            if(width/2-edge*scaleHud<2*limit+56)
                y=(int)Math.ceil((rightVote?vote.bottom(ShopScreen.paused()):BoardLayout.headerHeight(ShopScreen.paused()))*scaleHud)+5;
        }
        // Reserve the right wing for eliminations even with ten cards below it.
        if(broadcast) limit=layout.feedNameWidth(width);
        for(var f:feed) {
            if(broadcast && y+18>layout.top()-3) break;
            String from=font.plainSubstrByWidth(f.from,limit),to=font.plainSubstrByWidth(f.to,limit);
            int icon=right-24-font.width(to),x=icon-19-font.width(from);
            g.fill(x-5,y,right,y+18,0xdc0b121b);
            g.fill(right-2,y,right,y+18,ffa?UiStyle.ACCENT:f.attacker?T:CT);
            g.drawString(font,from,x,y+5,ffa?WHITE:f.attacker?T:CT,false);
            f.gun.draw(g,icon,y+9,false);
            g.drawString(font,to,icon+17,y+5,ffa?MUTED:f.attacker?CT:T,false);
            y+=20;
        }
        if(broadcast) {
            tv.draw(g,mc,board,width,(int)(g.guiHeight()/scale),layout.top());
            g.pose().popPose();
        }
    }
    private static ClientLevel world;
    private static long received,opened=-1;

    public static void accept(MatchBoard next) {
        board=next.rows().isEmpty() ? null : next;
        roster.clear();
        for(var row:next.rows()) roster.put(row.id(),row);
        if(board==null) {tv=null;feed.clear();recentVictims.clear();FfaHud.clear();}
        if(board==null || !board.result()) {
            pendingAce=null;
            var mc=Minecraft.getInstance();
            if(mc.screen instanceof AceScreen screen) screen.onClose();
        } else if(finalScore(board)) last=board;
        world=board==null ? null : Minecraft.getInstance().level;
        if (world!=null) received=world.getGameTime();
        else opened=-1;
    }

    static int sideColor(java.util.UUID id) {
        var row=roster.get(id);
        return row==null?WHITE:row.attacker()?T:CT;
    }

    public static MatchOutline outline(net.minecraft.world.entity.Entity entity) {
        if(board==null || board.solo() || world==null || entity.level()!=world
                || world.getGameTime()-received>60) return MatchOutline.VANILLA;
        var target=roster.get(entity.getUUID());
        if(target==null) return MatchOutline.VANILLA;
        var mc=Minecraft.getInstance();
        if(mc.level!=world || mc.player==null || entity==mc.player) return MatchOutline.VANILLA;
        if(ffaInfo()!=null) return MatchOutline.HIDDEN;
        var viewer=roster.get(mc.player.getUUID());
        boolean broadcast=viewer==null && !WatchView.watching() && broadcasting(net.minecraft.Util.getMillis());
        return MatchOutline.resolve(viewer,target,broadcast,
                entity==mc.getCameraEntity() || !entity.isAlive() || entity.isSpectator());
    }

    static int awards(java.util.UUID id) {
        var row=roster.get(id);
        return row!=null && world==Minecraft.getInstance().level?row.awards():0;
    }

    static boolean halftime() {
        return ShopScreen.enrolled() && board!=null && world!=null && world==Minecraft.getInstance().level &&
                world.getGameTime()-received<=60 && MatchHeader.changingSides(board);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void name(net.minecraftforge.client.event.RenderNameTagEvent e) {
        if(!(e.getEntity() instanceof net.minecraft.world.entity.LivingEntity target)) return;
        var outline=outline(target);
        if(outline==MatchOutline.VANILLA) return;
        e.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
        if(outline==MatchOutline.HIDDEN && ffaInfo()!=null)
            FfaHud.marker(e,target,ffaInfo(),world.getGameTime()-received);
        if(outline!=MatchOutline.HIDDEN && Minecraft.renderNames())
            TeamLabels.collect(e,target,roster.get(target.getUUID()).name(),outline.rgb);
    }

    @SubscribeEvent public static void beginFrame(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
        if(event.phase==net.minecraftforge.event.TickEvent.Phase.START) TeamLabels.clear();
    }

    @SubscribeEvent public static void labels(RenderGuiEvent.Pre event) {
        var mc=Minecraft.getInstance();
        if(world!=null && world==mc.level && mc.screen==null && !mc.options.hideGui && !visible(mc)) {
            var layout=broadcastLayout(event.getGuiGraphics());
            var g=event.getGuiGraphics();
            int top=layout!=null?Math.round(64*layout.scale()):playerHeader()?
                    (int)Math.ceil(ShopScreen.headerHeight()*BoardLayout.playerScale(g.guiWidth(),g.guiHeight()))+3:0;
            TeamLabels.draw(g,mc.font,top);
        }
    }

    private static boolean wasHeld, loggedDraw;
    private static long lastPressLog=-1000;

    private static boolean tab(Minecraft mc) {
        return mc.isWindowActive() && org.lwjgl.glfw.GLFW.glfwGetKey(mc.getWindow().getWindow(),
                org.lwjgl.glfw.GLFW.GLFW_KEY_TAB)==org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    // Other mods can own the vanilla player-list mapping. Poll TAB only in gameplay.
    static boolean held(Minecraft mc) {
        if(mc.screen instanceof ShopScreen shop) return shop.showingBoard();
        return mc.screen==null && (mc.options.keyPlayerList.isDown()
                || ((board!=null || ShopScreen.enrolled()) && tab(mc)));
    }

    static boolean shopBoard(Minecraft mc,boolean held) {
        return board!=null && world==mc.level && mc.player!=null && !mc.options.hideGui && ShopScreen.enrolled()
                && (held || tab(mc));
    }

    @SubscribeEvent public static void inspect(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if(event.phase!=net.minecraftforge.event.TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();
        // Never interrupt a post-win plant, a death screen or another menu.
        if(pendingAce!=null && world==mc.level && board!=null && board.result() && !board.solo()
                && mc.screen==null && mc.player!=null && mc.player.isAlive() && !mc.player.isUsingItem()) {
            for(var row:board.rows()) if(row.id().equals(pendingAce)) {
                mc.setScreen(new AceScreen(row.name()));
                break;
            }
            pendingAce=null;
        }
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
        return mc.player!=null && !mc.options.hideGui && (mc.screen==null && forced() || held(mc));
    }

    @SubscribeEvent
    public static void positionChat(net.minecraftforge.client.event.CustomizeGuiOverlayEvent.Chat e) {
        var mc=Minecraft.getInstance();
        if(mc.screen!=null || visible(mc)) return;
        var layout=broadcastLayout(e.getGuiGraphics());
        if(layout!=null) e.setPosX(Math.max(e.getPosX(),Math.round((BroadcastHud.WIDTH+10)*layout.scale())));
    }

    @SubscribeEvent
    public static void vanilla(RenderGuiOverlayEvent.Pre e) {
        if(ShopScreen.enrolled() && e.getOverlay().id().equals(VanillaGuiOverlay.FOOD_LEVEL.id()))
            e.setCanceled(true);
        if (e.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_LIST.id()) && visible(Minecraft.getInstance()))
            e.setCanceled(true);
    }

    private static Component text(String key,Object... args) {
        return Component.translatable("pixelstrike.tab."+key,args);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void opening(net.minecraftforge.client.event.ScreenEvent.Opening e) {
        if(ShopScreen.enrolled() && (ShopScreen.journey(e.getNewScreen()) ||
                e.getNewScreen()!=null && e.getNewScreen().getClass().getName().equals("com.tacz.guns.client.gui.GunRefitScreen"))) e.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void render(RenderGuiEvent.Post e) {
        var mc=Minecraft.getInstance();
        boolean show=visible(mc);
        var info=ffaInfo();
        if(info!=null && board!=null && mc.level==world && mc.player!=null) {
            if(mc.screen==null && !mc.options.hideGui) {
                var g=e.getGuiGraphics();
                if(!show && !board.result()) {
                    live(g,mc);
                    if(info.contains("ffaRespawn")) {
                        var killer=info.hasUUID("ffaKiller")?roster.get(info.getUUID("ffaKiller")):null;
                        FfaHud.recap(g,mc,info,killer,Math.max(0,world.getGameTime()-received)+e.getPartialTick());
                    }
                }
                deathmatch(g,mc,info,show || board.result());
            }
            return;
        }
        if (!show) { opened=-1;live(e.getGuiGraphics(),mc);return; }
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
    private static CompoundTag ffaInfo() {
        var data=ShopScreen.enrolled()?ShopScreen.boardInfo():tv==null?null:tv.boardInfo();
        return data!=null && data.contains("ffaLimit")?data:null;
    }
    private static void deathmatch(GuiGraphics g,Minecraft mc,CompoundTag info,boolean full) {
        var rows=board.rows();
        var leader=rows.get(0);
        var self=roster.get(mc.player.getUUID());
        var font=mc.font;
        int height=full?52+rows.size()*16:26;
        float scale=Math.min(1f,Math.min((g.guiWidth()-10)/324f,(g.guiHeight()-12f)/height));
        g.pose().pushPose();
        g.pose().translate(g.guiWidth()/2f,full?(g.guiHeight()-height*scale)/2:5,0);
        g.pose().scale(scale,scale,1);
        g.fill(-162,0,162,height,0xe2121522);
        int limit=info.getInt("ffaLimit");
        g.fill(-162,0,-162+324*leader.kills()/limit,2,UiStyle.ACCENT);
        g.drawString(font,ArenaScreen.tr("ffa"),-153,9,UiStyle.ACCENT,false);
        face(g,mc,leader.id(),-119,6,14);
        g.drawString(font,font.plainSubstrByWidth(leader.name(),54),-101,9,WHITE,false);
        if(board.result()) g.drawCenteredString(font,"#1  "+leader.kills(),0,9,0xffffd37a);
        else {
            g.drawCenteredString(font,Integer.toString(leader.kills()),-35,9,0xffffd37a);
            g.drawCenteredString(font,ObjectiveTime.display(board.seconds()),0,9,WHITE);
        }
        if(self!=null) {
            int place=board.ffaRank(self);
            g.drawCenteredString(font,"#"+place,36,9,place==1?0xffffd37a:UiStyle.CT);
            String score=self.kills()+" / "+limit;
            String label=text("kills").getString()+"  "+score;
            if(font.width(label)>80) label=score;
            g.drawString(font,label,153-font.width(label),9,WHITE,false);
        }
        if(!full) FfaHud.status(g,mc,info,world.getGameTime()-received);
        if(full) {
            int[] x={10,50,90,134};
            for(int j=0;j<x.length;j++) g.drawCenteredString(font,text(labels[j+1]),x[j],31,MUTED);
            int rank=1;
            for(int i=0;i<rows.size();i++) {
                var row=rows.get(i);
                if(i>0 && MatchBoard.FFA_ORDER.compare(row,rows.get(i-1))!=0) rank=i+1;
                int y=45+i*16;
                if(row==self) g.fill(-160,y-2,160,y+13,UiStyle.SELECTED);
                int color=rank==1?0xffffd37a:row.alive()?WHITE:MUTED;
                g.drawString(font,"#"+rank,-154,y+1,color,false);
                face(g,mc,row.id(),-128,y,12);
                g.drawString(font,font.plainSubstrByWidth(row.name(),94),-110,y+1,color,false);
                int[] values={row.kills(),row.deaths(),row.assists(),row.damage()};
                for(int j=0;j<x.length;j++) g.drawCenteredString(font,Integer.toString(values[j]),x[j],y+1,color);
            }
        }
        g.pose().popPose();
    }

    private static void heading(GuiGraphics g,Minecraft mc,boolean solo,CompoundTag info) {
        var font=mc.font;
        var painter=new ReviewPainter(g,mc);
        var mode=solo?text("solo"):info.contains("teamSize")
                ?ArenaScreen.tr(info.getInt("teamSize")==10?"casual":"competitive"):text("match");
        UiStyle.logo(g,11,5,14);
        g.drawString(font,mode,30,8,WHITE,false);
        if(info.contains("slot")) {
            int x=36+font.width(mode);
            g.fill(x,7,x+1,17,0xff58657a);
            painter.label(ReviewPanel.mapName(painter,info),x+6,8,164-x,MUTED);
        }
        if(info.contains("nevada")) {
            var kit=Soundtrack.read(info);
            UiStyle.disc(g,kit,10,19);
            String title=UiStyle.music(kit).getString();
            painter.text(title,30,23,145,Math.min(.85f,144f/Math.max(1,font.width(title))),false,MUTED);
        }
    }

    private static void draw(GuiGraphics g,Minecraft mc,MatchBoard b) {
        var font=mc.font;
        int ct=(int)b.rows().stream().filter(r -> !r.attacker()).count();
        int slots=Math.max(b.solo() ? 1 : 5,Math.max(ct,b.rows().size()-ct));
        int step=slots>5?14:17;
        int section=slots*step+14;
        int header=59;
        int h=header+2+section*(b.solo() ? 1 : 2)+RoundStrip.HEIGHT+2;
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
        var info=ShopScreen.enrolled()?ShopScreen.boardInfo():tv==null?new CompoundTag():tv.boardInfo();
        heading(g,mc,b.solo(),info);
        var timers=ShopScreen.enrolled() || tv==null?ShopScreen.timers:tv.timers;
        double frameTick=MatchHeader.now();
        var pause=timers.status(info,frameTick);
        if(pause==null) {
            g.drawCenteredString(font,finalScore(b)?"—":b.planted() ? "C4 "+b.seconds() : ObjectiveTime.display(b.seconds()),
                    242,16,b.planted() ? T : WHITE);
            if(!finalScore(b) && info.contains("timerTotal")) {
                g.fill(200,29,284,31,0xff374255);
                HudBar.fill(g::fill,200,29,84,2,timers.round.fraction(frameTick,0),b.planted()?UiStyle.WARNING:UiStyle.ACCENT);
            }
        } else {
            var ui=new ReviewPainter(g,mc);
            ui.fill(179,3,305,37,0xcc08121d);
            ui.text((pause.waiting()?"⏸  ":"▶  ")+pause.time(),242,6,120,1.2f,true,pause.ink());
            ui.text(pause.waiting()?ui.tr("shop.pause")+"  "+pause.missing():ObjectiveTime.display(b.seconds()),
                    242,23,120,.8f,true,WHITE);
            HudBar.fill(g::fill,179,35,126,2,pause.ticks()/pause.total(),pause.ink());
        }
        int number=MatchHeader.round(b);
        Component round;
        if(b.surrenderedBy()!=0) round=Component.literal(b.surrenderedBy()==1?"Team A  ":"Team B  ")
                .append(ArenaScreen.tr("surrender"));
        else if(MatchHeader.draw(b)) round=text("draw");
        else if(finalScore(b)) round=text("final");
        else if(b.overtime()) round=number<=RoundClock.REGULATION?text("overtime")
                :text("overtime").copy().append("  ").append(text("round",number));
        else round=number==RoundStrip.LEGACY?text("decider"):text("round",number);
        g.drawString(font,round,W-14-font.width(round),16,b.overtime()?UiStyle.ACCENT:MUTED,false);
        g.fill(12,39,W-12,40,0x445e768b);
        g.drawString(font,text("player"),99,46,MUTED,false);
        var cash=info.getCompound("cash");
        if(!cash.isEmpty()) g.drawCenteredString(font,text("cash"),CASH,46,MUTED);
        for (int i=0;i<columns.length;i++) g.drawCenteredString(font,text(labels[i]),columns[i],46,MUTED);
        section(g,mc,b,false,header,section,step,cash);
        int mid=header+section;
        boolean levels=!b.solo() && info.contains("ctLoss") && info.contains("tLoss");
        RoundStrip.drawBoard(new ReviewPainter(g,mc),W,mid,b.history(),
                RoundStrip.slots(b.solo(),b.overtime(),Math.max(number,b.history().length())),
                levels?info.getInt("ctLoss"):-1,levels?info.getInt("tLoss"):-1);
        if(!b.solo()) section(g,mc,b,true,mid+RoundStrip.HEIGHT,section,step,cash);
        pose.popPose();
    }

    private static void section(GuiGraphics g,Minecraft mc,MatchBoard b,boolean t,int top,int height,int step,CompoundTag cash) {
        int color=b.solo() ? WHITE : t ? T : CT;
        var font=mc.font;
        g.fillGradient(6,top,W-6,top+height-2,0x20000000|(color&0xffffff),0x05000000|(color&0xffffff));
        g.fill(6,top,8,top+height-2,color);
        int total=0,alive=0;
        for (var row:b.rows()) {
            if (row.attacker()!=t) continue;
            int y=top+7+step*total++;
            if (row.alive()) alive++;
            boolean self=mc.player.getUUID().equals(row.id());
            if (self) {
                g.fill(70,y,W-10,y+step-1,UiStyle.SELECTED);
                g.fill(70,y,72,y+step-1,UiStyle.ACCENT);
            } else if (total%2==1) g.fill(70,y,W-10,y+step-1,0x10ffffff);
            y+=(step-17)/2;
            var info=mc.getConnection().getPlayerInfo(row.id());
            face(g,mc,row.id(),80,y+2,12);
            if (!row.alive()) {
                g.fill(80,y+2,92,y+14,0xc0101520);
                g.drawCenteredString(font,"×",86,y+4,MUTED);
            }
            int ink=row.alive() ? self?WHITE:color : 0xff87919d;
            g.drawString(font,font.plainSubstrByWidth(row.name(),cash.isEmpty()?118:84),99,y+4,ink,false);
            String id=row.id().toString();
            if(cash.contains(id)) g.drawCenteredString(font,"$"+cash.getInt(id),CASH,y+4,0xffa1e5b2);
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
