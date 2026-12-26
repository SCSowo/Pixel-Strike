package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import java.lang.reflect.Method;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class WatchScope {
    private static final ResourceLocation LENS=ResourceLocation.fromNamespaceAndPath("minecraft","textures/misc/spyglass_scope.png");
    private static Method aim,zoom;
    private static boolean unavailable;
    private static double base;
    private static float progress,magnification;
    private static int subject=-1;

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void before(ViewportEvent.ComputeFov e) {
        if(e.usedConfiguredFov()) base=e.getFOV();
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void after(ViewportEvent.ComputeFov e) {
        if(!e.usedConfiguredFov()) return;
        subject=-1;
        var mc=Minecraft.getInstance();
        var p=WatchHud.focused(mc);
        if(p==null || WatchHud.duration()>0 || unavailable || !mc.options.getCameraType().isFirstPerson()) return;
        var stack=p.getMainHandItem();
        if(stack.isEmpty() || !stack.hasTag() || !stack.getTag().contains("GunId")) return;
        try {
            if(aim==null) {
                aim=Class.forName("com.tacz.guns.api.entity.IGunOperator").getMethod("getSynAimingProgress");
                zoom=Class.forName("com.tacz.guns.api.item.IGun").getMethod("getAimingZoom",ItemStack.class);
            }
            if(!aim.getDeclaringClass().isInstance(p) || !zoom.getDeclaringClass().isInstance(stack.getItem())) return;
            progress=(float)aim.invoke(p);
            if(!(progress>0)) return;
            magnification=(float)zoom.invoke(stack.getItem(),stack);
            if(!Float.isFinite(magnification) || magnification<=0) return;
            subject=p.getId();
            // TaCZ may have already used the local held item. Apply the subject's zoom only once.
            e.setFOV(io.github.scsowo.pixelstrike.demo.WatchRules.zoomFov(base,magnification,progress));
        } catch(ReflectiveOperationException | LinkageError ex) {
            unavailable=true;
            PixelStrike.LOGGER.warn("Spectator aim hook unavailable",ex);
        }
    }

    @SubscribeEvent public static void lens(RenderGuiEvent.Pre e) {
        var mc=Minecraft.getInstance();
        var p=WatchHud.focused(mc);
        if(p==null || p.getId()!=subject || mc.options.hideGui || mc.screen!=null || progress<.2f) return;
        var g=e.getGuiGraphics();
        int w=g.guiWidth(),h=g.guiHeight(),x=w/2,y=h/2;
        if(magnification>=2 && progress>.65f) {
            int r=Math.min(x,y);
            g.blit(LENS,x-r,y-r,0,0,2*r,2*r,2*r,2*r);
            g.fill(0,0,x-r,h,0xff000000);
            g.fill(x+r,0,w,h,0xff000000);
            g.fill(x-r,0,x+r,y-r,0xff000000);
            g.fill(x-r,y+r,x+r,h,0xff000000);
            g.fill(x-r,y,x+r,y+1,0xe0000000);
            g.fill(x,y-r,x+1,y+r,0xe0000000);
        }
        g.fill(x-1,y-1,x+2,y+2,0x85000000);
        g.fill(x,y,x+1,y+1,0xffff5142);
    }
}
