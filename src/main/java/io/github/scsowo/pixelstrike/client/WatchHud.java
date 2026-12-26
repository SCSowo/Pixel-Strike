package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class WatchHud {
    // These TaCZ overlays read the local inventory even when the camera follows another entity.
    private static final ResourceLocation GUN_HUD=ResourceLocation.fromNamespaceAndPath("tacz","tac_gun_hud_overlay");
    private static final ResourceLocation HEAT_BAR=ResourceLocation.fromNamespaceAndPath("tacz","tac_heat_bar");
    private static ClientLevel world;
    private static int target=-1,selected,duration;
    private static CompoundTag bar;
    private static boolean paused;
    private static long received;
    private static final HoldProgress action=new HoldProgress(4);
    private static final ItemStack[] slots=new ItemStack[10];
    private static Hearts hearts;

    static void reset() {
        if(target!=-1) DefusePanel.reset();
        action.reset();
        target=-1;
        world=null;
        duration=selected=0;
        bar=null;
        java.util.Arrays.fill(slots,ItemStack.EMPTY);
    }

    static void accept(int id,CompoundTag frame) {
        var mc=Minecraft.getInstance();
        if(mc.level==null) return;
        if(id!=target || mc.level!=world) reset();
        else if(world.getGameTime()-received>15) action.reset(); // A motion-only packet keeps the hotbar.
        target=id;
        world=mc.level;
        received=world.getGameTime();
        duration=frame.getInt("duration");
        paused=frame.getBoolean("paused");
        action.accept(duration,frame.getInt("elapsed"),(double)received+mc.getFrameTime(),paused);
        if(frame.contains("bar")) {
            bar=frame.getCompound("bar");
            selected=Math.max(0,Math.min(8,bar.getInt("selected")));
            for(int i=0;i<slots.length;i++) {
                var key=Integer.toString(i);
                slots[i]=bar.contains(key)?ItemStack.of(bar.getCompound(key)):ItemStack.EMPTY;
            }
        }
    }

    static LivingEntity focused(Minecraft mc) {
        if(world==null || mc.level!=world || mc.player==null || !mc.player.isSpectator()
                || mc.player==mc.getCameraEntity() || world.getGameTime()-received>15) return null;
        return mc.getCameraEntity() instanceof LivingEntity p && p.getId()==target && p.isAlive()?p:null;
    }
    static int duration() {return duration;}
    static int remaining(Minecraft mc) {
        return action.remaining((double)world.getGameTime()+mc.getFrameTime(),paused);
    }

    @SubscribeEvent public static void overlay(RenderGuiOverlayEvent.Pre e) {
        var id=e.getOverlay().id();
        if((id.equals(VanillaGuiOverlay.HOTBAR.id()) || id.equals(GUN_HUD) || id.equals(HEAT_BAR))
                && focused(Minecraft.getInstance())!=null)
            e.setCanceled(true);
    }

    @SubscribeEvent public static void draw(RenderGuiEvent.Post e) {
        var mc=Minecraft.getInstance();
        var p=focused(mc);
        if(p==null || mc.options.hideGui || mc.screen!=null || MatchView.held(mc) || MatchView.forced()) return;
        if(hearts==null) hearts=new Hearts(mc);
        hearts.draw(e.getGuiGraphics(),mc,p);
    }

    // Vanilla hearts and widget atlas, using a separate slot buffer so neither inventory is mutated.
    private static final class Hearts extends Gui {
        Hearts(Minecraft mc) {super(mc,mc.getItemRenderer());}
        void draw(GuiGraphics g,Minecraft mc,LivingEntity p) {
            int x=g.guiWidth()/2-91,y=g.guiHeight()-22;
            var player=p instanceof Player remote?remote:mc.player;
            int hp=(int)Math.ceil(p.getHealth());
            renderHearts(g,player,x,y-17,10,-1,p.getMaxHealth(),hp,hp,(int)Math.ceil(p.getAbsorptionAmount()),false);
            if(bar!=null) ShopScreen.drawGear(g,mc,bar,false);
            // Keep the vanilla spacer between hearts and slots without showing the spectator's XP.
            g.blit(GUI_ICONS_LOCATION,x,y-7,0,64,182,5);
            String name=mc.font.plainSubstrByWidth(p.getName().getString(),94);
            g.drawString(mc.font,name,x+182-mc.font.width(name),y-17,MatchView.sideColor(p.getUUID()),true);
            g.pose().pushPose();
            g.pose().translate(0,0,-90);
            g.blit(WIDGETS_LOCATION,x,y,0,0,182,22);
            g.blit(WIDGETS_LOCATION,x+selected*20-1,y-1,0,22,24,22);
            boolean left=p.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT;
            if(!slots[9].isEmpty()) g.blit(WIDGETS_LOCATION,left?x-29:x+182,y-1,left?24:53,22,29,24);
            g.pose().popPose();
            for(int i=0;i<slots.length;i++) {
                if(slots[i].isEmpty()) continue;
                int at=i==9?(left?x-26:x+192):x+3+20*i;
                g.renderItem(p,slots[i],at,y+3,i+1);
                g.renderItemDecorations(mc.font,slots[i],at,y+3);
            }
            var gun=slots[selected].getTag();
            if(gun!=null && gun.contains("GunCurrentAmmoCount")) {
                int rounds=gun.getInt("GunCurrentAmmoCount")+(gun.getBoolean("HasBulletInBarrel")?1:0);
                String ammo=rounds+" / "+gun.getInt("DummyAmmo");
                g.drawString(mc.font,ammo,x+182-mc.font.width(ammo),y-29,0xffffff,true);
            }
        }
    }
}
