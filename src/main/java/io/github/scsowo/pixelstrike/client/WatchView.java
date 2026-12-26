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
    private static CameraType beforeMatch;
    private static boolean hud;
    public static void accept(int id,net.minecraft.nbt.CompoundTag frame) {
        if(frame!=null && frame.contains("camera")) {
            WatchHud.accept(frame.getInt("camera"),frame);
            return;
        }
        accept(id);
        if(frame!=null) WatchHud.accept(id,frame);
    }
    public static void accept(int id) {
        if(id!=target || id<=0) WatchHud.reset();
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
    private static void restoreView(Minecraft mc) {
        if(beforeMatch==null) return;
        mc.options.setCameraType(beforeMatch);
        beforeMatch=null;
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        accept(-2);
        restoreView(Minecraft.getInstance());
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        var mc=Minecraft.getInstance();
        // A team match owns the combatant's view. Solo testing and free spectators keep F5.
        if(ShopScreen.enrolled() && ShopScreen.boardInfo().contains("teamSize")) {
            if(mc.player!=null && mc.player.isAlive() && !mc.player.isSpectator()) {
                if(beforeMatch==null) beforeMatch=previous==null?mc.options.getCameraType():previous;
                drain(mc.options.keyTogglePerspective);
                if(!mc.options.getCameraType().isFirstPerson()) mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
        } else if(previous==null) restoreView(mc);
        if(target==-2) return;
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
    static void drain(KeyMapping key) {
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
    static boolean watching() {return target!=-2;}
}
