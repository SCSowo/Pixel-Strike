package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.WatchRules;
import java.lang.reflect.Method;
import java.util.Optional;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL11;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class WatchScope {
    private static Method aim,zoom;
    private static boolean unavailable,nativeFov,loggedError;
    private static double base;
    private static float rendering=-1;
    private static ModelApi models;
    private static boolean unsupported;

    private static LivingEntity subject(Minecraft mc) {
        var p=WatchHud.focused(mc);
        return p!=null && mc.options.getCameraType().isFirstPerson() && WatchHud.duration()==0
                && !p.isSleeping()?p:null;
    }

    private static boolean gun(ItemStack stack) {
        return !stack.isEmpty() && stack.hasTag() && stack.getTag().contains("GunId");
    }

    @SubscribeEvent public static void prepare(TickEvent.RenderTickEvent e) {
        if(e.phase!=TickEvent.Phase.START) return;
        var mc=Minecraft.getInstance();
        var p=subject(mc);
        if(p==null || !gun(p.getMainHandItem())) return;
        // TaCZ enables stencil when drawing a lens. Allocating it mid-pass erases the world underneath.
        var target=mc.getMainRenderTarget();
        if(!target.isStencilEnabled()) {
            target.enableStencil();
            target.bindWrite(true);
        }
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void before(ViewportEvent.ComputeFov e) {
        if(e.usedConfiguredFov()) {
            nativeFov=false;
            base=e.getFOV();
        }
    }

    public static ItemStack fovItem(ItemStack local) {
        var mc=Minecraft.getInstance();
        if(WatchHud.focused(mc)==null) return local;
        nativeFov=true;
        var p=subject(mc);
        return p==null?ItemStack.EMPTY:p.getMainHandItem();
    }

    // Older integrations may lack one of the TaCZ camera hooks. Never multiply an already zoomed FOV.
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void after(ViewportEvent.ComputeFov e) {
        if(!e.usedConfiguredFov() || nativeFov) return;
        var p=subject(Minecraft.getInstance());
        if(p==null || e.getCamera().getEntity()!=p) return;
        float progress=progress(p);
        if(progress<=0) return;
        var stack=p.getMainHandItem();
        try {
            if(zoom==null) zoom=Class.forName("com.tacz.guns.api.item.IGun").getMethod("getAimingZoom",ItemStack.class);
            if(zoom.getDeclaringClass().isInstance(stack.getItem()))
                e.setFOV(WatchRules.zoomFov(base,(float)zoom.invoke(stack.getItem(),stack),progress));
        } catch(ReflectiveOperationException | LinkageError ex) {
            warn(ex);
        }
    }

    private static float progress(LivingEntity p) {
        if(unavailable || !gun(p.getMainHandItem())) return 0;
        try {
            if(aim==null) aim=Class.forName("com.tacz.guns.api.entity.IGunOperator").getMethod("getSynAimingProgress");
            if(!aim.getDeclaringClass().isInstance(p)) return 0;
            float value=(float)aim.invoke(p);
            return Float.isFinite(value)?Math.min(1,Math.max(0,value)):0;
        } catch(ReflectiveOperationException | LinkageError ex) {
            unavailable=true;
            warn(ex);
            return 0;
        }
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void crosshair(RenderGuiOverlayEvent.Pre e) {
        if(!e.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) return;
        var p=subject(Minecraft.getInstance());
        if(p!=null && progress(p)>0) e.setCanceled(true);
    }

    public static float renderAim() {return rendering;}

    public static void render(Camera camera,float partial) {
        var mc=Minecraft.getInstance();
        var p=subject(mc);
        if(p==null || camera.getEntity()!=p || mc.options.hideGui || unsupported || rendering>=0) return;
        float progress=progress(p);
        if(progress<=0) return;
        try {
            if(models==null) models=new ModelApi();
            models.draw(mc,p,partial,progress);
        } catch(ReflectiveOperationException | LinkageError | RuntimeException ex) {
            unsupported=models==null;
            warn(ex);
        }
    }

    private static void warn(Throwable ex) {
        if(!loggedError) PixelStrike.LOGGER.warn("Cannot render TaCZ spectator sight",ex);
        loggedError=true;
    }

    // TaCZ is optional. Resolve its public render entry points once, but look up live models after pack reloads.
    private static final class ModelApi {
        final Method display,model,texture,transparent,transform,render,hands,setHands,clean;

        ModelApi() throws ReflectiveOperationException {
            var api=Class.forName("com.tacz.guns.api.TimelessAPI");
            var view=Class.forName("com.tacz.guns.client.resource.GunDisplayInstance");
            var bedrock=Class.forName("com.tacz.guns.client.model.BedrockGunModel");
            var firstPerson=Class.forName("com.tacz.guns.client.event.FirstPersonRenderGunEvent");
            display=api.getMethod("getGunDisplay",ItemStack.class);
            model=view.getMethod("getGunModel");
            texture=view.getMethod("getModelTexture");
            transparent=view.getMethod("enablesTransparency");
            transform=firstPerson.getMethod("applyFirstPersonGunTransform",LocalPlayer.class,ItemStack.class,
                    PoseStack.class,bedrock,float.class);
            render=bedrock.getMethod("render",PoseStack.class,ItemStack.class,ItemDisplayContext.class,
                    RenderType.class,int.class,int.class);
            hands=bedrock.getMethod("getRenderHand");
            setHands=bedrock.getMethod("setRenderHand",boolean.class);
            clean=bedrock.getMethod("cleanAnimationTransform");
        }

        void draw(Minecraft mc,LivingEntity p,float partial,float progress) throws ReflectiveOperationException {
            var stack=p.getMainHandItem();
            var view=((Optional<?>)display.invoke(null,stack)).orElse(null);
            if(view==null) return;
            var gun=model.invoke(view);
            if(gun==null) return;
            var skin=(ResourceLocation)texture.invoke(view);
            var type=(boolean)transparent.invoke(view)?RenderType.entityTranslucent(skin):RenderType.entityCutout(skin);
            int light=mc.getEntityRenderDispatcher().getPackedLightCoords(p,partial);
            boolean oldHands=(boolean)hands.invoke(gun);
            var lightMap=mc.gameRenderer.lightTexture();
            var pose=new PoseStack();
            pose.translate(0,1.5f,0);
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            lightMap.turnOnLightLayer();
            rendering=progress;
            try {
                // Use the actual iron sight / attachment path and reticle without starting local draw/reload animations.
                setHands.invoke(gun,false);
                transform.invoke(null,mc.player,stack,pose,gun,partial);
                render.invoke(gun,pose,stack,ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,type,light,OverlayTexture.NO_OVERLAY);
                mc.renderBuffers().bufferSource().endBatch();
            } finally {
                rendering=-1;
                lightMap.turnOffLightLayer();
                GL11.glDisable(GL11.GL_STENCIL_TEST);
                RenderSystem.colorMask(true,true,true,true);
                RenderSystem.depthMask(true);
                setHands.invoke(gun,oldHands);
                clean.invoke(gun);
            }
        }
    }
}
