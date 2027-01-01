package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/** C4 爆炸、玻璃碎片、镜头震动和伤害预览。 */
@Mod.EventBusSubscriber(modid = PixelStrike.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientFxEvents {

    private static final ResourceLocation GUI_ICONS = ResourceLocation.tryParse("minecraft:textures/gui/icons.png");

    private ClientFxEvents() {
    }

    @SubscribeEvent
    public static void onGlassTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.END && !Minecraft.getInstance().isPaused()) {
            GlassFx.tick();
            ClientFx.tickParticles();
        }
    }

    @SubscribeEvent
    public static void onMusicFrame(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
        if(event.phase==net.minecraftforge.event.TickEvent.Phase.START) RecordPlayer.frame();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        boolean late=event.getStage()==RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if(!late && event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if(late!=ObjectiveLight.shaders()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        long now = mc.level.getGameTime();
        List<ClientFx.Fx> effects = ClientFx.active(now);
        PoseStack pose = event.getPoseStack();
        if (!effects.isEmpty()) {
            BlastRenderer.draw(pose.last().pose(), event.getCamera(), effects, now, event.getPartialTick());
        }
        if (!GlassFx.visible()) return;

        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        GlassFx.draw(buffers.getBuffer(RenderType.debugQuads()), pose.last().pose(), event.getPartialTick());
        pose.popPose();
        buffers.endBatch(RenderType.debugQuads());
    }

    /** 爆炸时抖动镜头。 */
    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        var camera=event.getCamera();
        RifleCamera.apply(event);
        double time=mc.level.getGameTime()+event.getPartialTick();
        double yaw=0,pitch=0,roll=0;
        for(var fx:ClientFx.active(mc.level.getGameTime())) {
            double d=camera.getPosition().distanceTo(fx.pos);
            double t=time-fx.start;
            if(t<0 || t>=18) continue;
            double power=(.65+2.6*Math.max(0,1-d/Math.max(1,fx.damageRadius)))*Math.exp(-t*.19);
            yaw+=power*Math.sin(t*2.7);
            pitch+=power*(1.45*Math.sin(t*2.1)+.45*Math.cos(t*3.7));
            roll+=power*Math.sin(t*1.4);
        }
        var stagger=camera.getEntity()==null?null:ClientFx.stagger(camera.getEntity().getId());
        if(stagger!=null) {
            var h=stagger.hit();
            double w=stagger.weight(time);
            pitch+=12*w;
            roll+=14*w*(h.x()*camera.getLeftVector().x()+h.z()*camera.getLeftVector().z());
        }
        event.setYaw(event.getYaw()+(float)yaw);
        event.setPitch(event.getPitch()+(float)pitch);
        event.setRoll(event.getRoll()+(float)roll);
    }

    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void stagger(net.minecraftforge.client.event.RenderPlayerEvent.Pre e) {
        var p=e.getEntity();
        var effect=ClientFx.stagger(p.getId());
        if(effect==null || !p.isAlive() || p.isSpectator() || p.isSleeping()) return;
        float weight=effect.weight(p.level().getGameTime()+e.getPartialTick());
        var h=effect.hit();
        // EntityRenderDispatcher provides a per-entity pose frame, with origin at the feet.
        e.getPoseStack().mulPose(new org.joml.Quaternionf().rotationAxis(1.24f*weight,h.z(),0,-h.x()));
    }

    /** 在血条上叠加「预计被炸掉的伤害」：把会损失的心染成半透明红色。 */
    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        // 非生存/冒险模式不显示血条，也就不该显示预览
        if (mc.player.isCreative() || mc.player.isSpectator()) {
            return;
        }

        float damage = ClientFx.pendingDamage();
        if (damage <= 0.5f) {
            return;
        }

        GuiGraphics graphics = event.getGuiGraphics();
        int width = event.getWindow().getGuiScaledWidth();
        int height = event.getWindow().getGuiScaledHeight();

        int left = width / 2 - 91;
        int top = height - 39;
        float hp = mc.player.getHealth();
        float remaining = Math.max(0, hp - damage);
        int hearts = (int) Math.ceil(mc.player.getMaxHealth() / 2.0);
        int rows = (int) Math.ceil((mc.player.getMaxHealth() + Math.ceil(mc.player.getAbsorptionAmount())) / 20.0);
        int spacing = Math.max(3, 12 - rows);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0f, 0.30f, 0.30f, 0.55f);
        for (int i = 0; i < hearts; i++) {
            int start = i * 2;
            if (start >= hp || start + 2 <= remaining) continue;
            int x = left + i % 10 * 8;
            int y = top - i / 10 * spacing;
            graphics.blit(GUI_ICONS, x, y, 16, 0, 9, 9);
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }
}
