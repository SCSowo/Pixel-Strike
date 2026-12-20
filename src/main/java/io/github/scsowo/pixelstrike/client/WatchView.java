package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.network.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class WatchView {
    private static int target=-2,wait;
    private static CameraType previous;
    private static boolean hud;
    public static void accept(int id) {
        var mc=Minecraft.getInstance();
        if(id==-2) {
            if(previous!=null) {
                if(mc.player!=null) mc.setCameraEntity(mc.player);
                mc.options.setCameraType(previous);
                mc.options.hideGui=hud;
                previous=null;
            }
            wait=0;
        } else if(id==-1) {
            if(target!=-1) wait=6;
        } else if(previous==null) {
            previous=mc.options.getCameraType();
            hud=mc.options.hideGui;
        }
        target=id;
    }
    private static LivingEntity focused(Minecraft mc) {
        return target>0 && mc.level!=null && mc.level.getEntity(target) instanceof LivingEntity p
                && p.isAlive() && !p.isSpectator() ? p:null;
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { accept(-2); }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if(target==-2) return;
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null) return;
        if(target>=0 && mc.player.isAlive() && !mc.player.isSpectator()) {
            accept(-2);
            return;
        }
        if(e.phase==TickEvent.Phase.START) {
            if(target>=0) {
                for(var key:mc.options.keyHotbarSlots) drain(key);
                drain(mc.options.keyTogglePerspective);
                drain(mc.options.keyPickItem);
                drain(mc.options.keySpectatorOutlines);
                drain(mc.options.keyAttack);
                drain(mc.options.keyUse);
            }
            return;
        }
        if(target==-1) {
            if(!mc.player.isAlive() && --wait<=0) {
                mc.player.respawn();
                if(mc.screen instanceof DeathScreen) mc.setScreen(null);
                wait=20;
            }
            return;
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.hideGui=false;
        mc.options.keyShift.setDown(false);
        mc.options.keyJump.setDown(false);
        var p=focused(mc);
        var camera=p==null?mc.player:p;
        if(mc.getCameraEntity()!=camera) mc.setCameraEntity(camera);
    }
    private static void drain(KeyMapping key) {
        key.setDown(false);
        while(key.consumeClick()) { }
    }
    @SubscribeEvent public static void movement(MovementInputUpdateEvent e) {
        if(target<0) return;
        var in=e.getInput();
        in.leftImpulse=in.forwardImpulse=0;
        in.up=in.down=in.left=in.right=in.jumping=in.shiftKeyDown=false;
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void mouse(InputEvent.MouseButton.Pre e) {
        var mc=Minecraft.getInstance();
        if(target<0 || mc.screen!=null || e.getButton()>2 || e.getAction()!=1) return;
        e.setCanceled(true);
        if(e.getButton()<2) PixelStrikeNetwork.CHANNEL.sendToServer(
                new ArenaPackets.Request("watch",e.getButton()==0?1:-1,""));
    }
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent e) {
        if(target>=0 && Minecraft.getInstance().screen==null) e.setCanceled(true);
    }
    @SubscribeEvent public static void panel(RenderGuiEvent.Post e) {
        var mc=Minecraft.getInstance();
        var p=focused(mc);
        if(p==null || mc.screen!=null || MatchView.held(mc) || MatchView.forced()) return;
        var g=e.getGuiGraphics();
        int x=g.guiWidth()/2,y=g.guiHeight()-80;
        int color=MatchView.sideColor(p.getUUID());
        int hp=Math.max(0,Math.min(100,Math.round(100*p.getHealth()/Math.max(1,p.getMaxHealth()))));
        var stack=p.getMainHandItem();
        String weapon=stack.isEmpty()?"—":stack.getHoverName().getString();
        g.fillGradient(x-107,y,x+107,y+40,0xf01a2837,0xf00b121b);
        g.fill(x-107,y,x-105,y+40,color);
        MatchView.face(g,mc,p.getUUID(),x-99,y+6,24);
        String health=hp+"%";
        int hpColor=hp<=25?0xffff8279:0xffe8f2ff;
        g.drawString(mc.font,health,x+99-mc.font.width(health),y+6,hpColor,false);
        g.drawString(mc.font,mc.font.plainSubstrByWidth(p.getName().getString(),135),x-67,y+6,color,false);
        g.renderItem(stack,x-68,y+15);
        g.drawString(mc.font,mc.font.plainSubstrByWidth(weapon,148),x-48,y+19,0xffd9e4f3,false);
        g.fill(x-99,y+33,x+99,y+36,0xff37424e);
        g.fill(x-99,y+33,x-99+198*hp/100,y+36,hp<=25?hpColor:color);
    }
    static boolean watching() {return target!=-2;}
}
