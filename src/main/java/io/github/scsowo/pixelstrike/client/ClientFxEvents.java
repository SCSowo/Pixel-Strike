package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import org.joml.Matrix4f;

import java.util.List;


/**
 * 爆炸冲击波渲染：红色半透明球壳 + 经纬网格线 + 贴地环带 + 镜头震动。
 *
 * <p>面用 QUADS 模式画（{@code debugQuads()}），线用 {@code lines()} 模式叠一层。</p>
 */
@Mod.EventBusSubscriber(modid = PixelStrike.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientFxEvents {

    private static final int STACKS = 48;
    private static final int SLICES = 96;
    private static final int RING_SEGMENTS = 96;
    private static final int MERIDIANS = 24;
    private static final int PARALLELS = 12;
    private static final int LINE_SEGMENTS = 48;

    private static final ResourceLocation GUI_ICONS = ResourceLocation.tryParse("minecraft:textures/gui/icons.png");

    // 红色系
    private static final float FILL_R = 1.0f;
    private static final float FILL_G = 0.33f;
    private static final float FILL_B = 0.28f;
    private static final float LINE_R = 1.0f;
    private static final float LINE_G = 0.52f;
    private static final float LINE_B = 0.42f;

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
        if (effects.isEmpty() && !GlassFx.visible()) {
            return;
        }

        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);

        for (ClientFx.Fx fx : effects) {
            float progress = fx.progress(now, event.getPartialTick());
            float ringProgress = 1.0f - (1.0f - progress) * (1.0f - progress);
            float fade = 1.0f - progress;

            // 视觉球壳可以蔓延到很远，伤害范围完全不受影响
            float radius = fx.visualRadius * progress;

            VertexConsumer quads = buffers.getBuffer(RenderType.debugQuads());
            // 半透明红色球面
            drawSphere(pose, quads, fx.pos, radius, FILL_R, FILL_G, FILL_B, 0.20f * fade);

            // 贴地环带只用伤害半径，避免大地图上穿模
            float ringRadius = fx.damageRadius * Math.min(1.0f, ringProgress * 1.15f);
            drawGroundRing(pose, quads, fx.pos, ringRadius, Math.max(0.4f, fx.damageRadius * 0.12f),
                    LINE_R, LINE_G, LINE_B, 0.55f * fade);

            VertexConsumer lines = buffers.getBuffer(RenderType.lines());
            // 经纬网格线
            drawLatLongLines(pose, lines, fx.pos, radius,
                    LINE_R, LINE_G, LINE_B, 0.80f * fade);
        }

        if (GlassFx.visible()) GlassFx.draw(buffers.getBuffer(RenderType.debugQuads()),
                pose.last().pose(), event.getPartialTick());
        pose.popPose();
        buffers.endBatch();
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

    // ---------------------------------------------------------------- 球面

    private static void drawSphere(PoseStack pose, VertexConsumer consumer, Vec3 center,
                                   float radius, float red, float green, float blue, float alpha) {
        if (radius <= 0.01f) {
            return;
        }
        Matrix4f matrix = pose.last().pose();

        for (int i = 0; i < STACKS; i++) {
            double phi1 = Math.PI * i / STACKS;
            double phi2 = Math.PI * (i + 1) / STACKS;
            for (int j = 0; j < SLICES; j++) {
                double theta1 = 2.0 * Math.PI * j / SLICES;
                double theta2 = 2.0 * Math.PI * (j + 1) / SLICES;

                vertex(consumer, matrix, center, radius, phi1, theta1, red, green, blue, alpha);
                vertex(consumer, matrix, center, radius, phi2, theta1, red, green, blue, alpha);
                vertex(consumer, matrix, center, radius, phi2, theta2, red, green, blue, alpha);
                vertex(consumer, matrix, center, radius, phi1, theta2, red, green, blue, alpha);
            }
        }
    }

    /** 经线 + 纬线。 */
    private static void drawLatLongLines(PoseStack pose, VertexConsumer consumer, Vec3 center,
                                         float radius, float red, float green, float blue, float alpha) {
        if (radius <= 0.01f) {
            return;
        }
        Matrix4f matrix = pose.last().pose();

        // 经线
        for (int m = 0; m < MERIDIANS; m++) {
            double theta = 2.0 * Math.PI * m / MERIDIANS;
            Vec3 prev = null;
            for (int s = 0; s <= LINE_SEGMENTS; s++) {
                double phi = Math.PI * s / LINE_SEGMENTS;
                Vec3 p = spherePoint(center, radius, phi, theta);
                if (prev != null) {
                    line(consumer, matrix, prev, p, red, green, blue, alpha);
                }
                prev = p;
            }
        }

        // 纬线（南北极不重复画）
        for (int pIdx = 1; pIdx < PARALLELS; pIdx++) {
            double phi = Math.PI * pIdx / PARALLELS;
            Vec3 prev = null;
            int segs = LINE_SEGMENTS * 2;
            for (int s = 0; s <= segs; s++) {
                double theta = 2.0 * Math.PI * s / segs;
                Vec3 p = spherePoint(center, radius, phi, theta);
                if (prev != null) {
                    line(consumer, matrix, prev, p, red, green, blue, alpha);
                }
                prev = p;
            }
        }
    }

    private static Vec3 spherePoint(Vec3 center, float radius, double phi, double theta) {
        double sinPhi = Math.sin(phi);
        return new Vec3(
                center.x + radius * sinPhi * Math.cos(theta),
                center.y + radius * Math.cos(phi),
                center.z + radius * sinPhi * Math.sin(theta));
    }

    private static void line(VertexConsumer consumer, Matrix4f matrix, Vec3 from, Vec3 to,
                             float red, float green, float blue, float alpha) {
        Vec3 dir = to.subtract(from);
        if (dir.lengthSqr() < 1.0E-6) {
            return;
        }
        dir = dir.normalize();
        float nx = (float) dir.x;
        float ny = (float) dir.y;
        float nz = (float) dir.z;

        consumer.vertex(matrix, (float) from.x, (float) from.y, (float) from.z)
                .color(red, green, blue, alpha).normal(nx, ny, nz).endVertex();
        consumer.vertex(matrix, (float) to.x, (float) to.y, (float) to.z)
                .color(red, green, blue, alpha).normal(nx, ny, nz).endVertex();
    }

    // ---------------------------------------------------------------- 地面环

    private static void drawGroundRing(PoseStack pose, VertexConsumer consumer, Vec3 center,
                                       float radius, float width, float red, float green, float blue, float alpha) {
        if (radius <= 0.01f) {
            return;
        }
        Matrix4f matrix = pose.last().pose();
        float y = (float) (center.y - 0.92);
        float inner = Math.max(0.0f, radius - width);

        for (int i = 0; i < RING_SEGMENTS; i++) {
            double a1 = 2.0 * Math.PI * i / RING_SEGMENTS;
            double a2 = 2.0 * Math.PI * (i + 1) / RING_SEGMENTS;

            float ox1 = (float) (center.x + Math.cos(a1) * radius);
            float oz1 = (float) (center.z + Math.sin(a1) * radius);
            float ox2 = (float) (center.x + Math.cos(a2) * radius);
            float oz2 = (float) (center.z + Math.sin(a2) * radius);
            float ix1 = (float) (center.x + Math.cos(a1) * inner);
            float iz1 = (float) (center.z + Math.sin(a1) * inner);
            float ix2 = (float) (center.x + Math.cos(a2) * inner);
            float iz2 = (float) (center.z + Math.sin(a2) * inner);

            consumer.vertex(matrix, ox1, y, oz1).color(red, green, blue, alpha).endVertex();
            consumer.vertex(matrix, ox2, y, oz2).color(red, green, blue, alpha).endVertex();
            consumer.vertex(matrix, ix2, y, iz2).color(red, green, blue, alpha).endVertex();
            consumer.vertex(matrix, ix1, y, iz1).color(red, green, blue, alpha).endVertex();
        }
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Vec3 center, float radius,
                               double phi, double theta, float red, float green, float blue, float alpha) {
        float x = (float) (center.x + radius * Math.sin(phi) * Math.cos(theta));
        float y = (float) (center.y + radius * Math.cos(phi));
        float z = (float) (center.z + radius * Math.sin(phi) * Math.sin(theta));
        consumer.vertex(matrix, x, y, z).color(red, green, blue, alpha).endVertex();
    }
}
