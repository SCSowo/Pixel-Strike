package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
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
    private static ClientLevel world;
    private static int target=-1,selected,duration,armorPoints;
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
        duration=selected=armorPoints=0;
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
            var bar=frame.getCompound("bar");
            armorPoints=bar.getInt("armor");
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
        if(e.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id()) && focused(Minecraft.getInstance())!=null)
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
            if(armorPoints>0) {
                int armor=(armorPoints+4)/5;
                int top=y-27-10*(int)Math.max(0,Math.ceil((p.getMaxHealth()+p.getAbsorptionAmount())/20)-1);
                for(int i=0;i<10;i++)
                    g.blit(GUI_ICONS_LOCATION,x+i*8,top,armor>=2*i+2?34:armor==2*i+1?25:16,9,9,9);
            }
            String name=mc.font.plainSubstrByWidth(p.getName().getString(),94);
            g.drawString(mc.font,name,x+182-mc.font.width(name),y-17,MatchView.sideColor(p.getUUID()),true);
            g.blit(WIDGETS_LOCATION,x,y,0,0,182,22);
            g.blit(WIDGETS_LOCATION,x+selected*20-1,y-1,0,22,24,22);
            boolean left=p.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT;
            if(!slots[9].isEmpty()) g.blit(WIDGETS_LOCATION,left?x-29:x+182,y-1,left?24:53,22,29,24);
            for(int i=0;i<slots.length;i++) {
                if(slots[i].isEmpty()) continue;
                int at=i==9?(left?x-26:x+192):x+3+20*i;
                g.renderItem(slots[i],at,y+3);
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
