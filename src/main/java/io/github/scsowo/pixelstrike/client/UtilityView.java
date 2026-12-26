package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.Flashbang;
import io.github.scsowo.pixelstrike.demo.SmokeCloud;
import io.github.scsowo.pixelstrike.demo.UtilityDelta;
import io.github.scsowo.pixelstrike.demo.UtilityItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class UtilityView {
    private record Flight(ItemStack stack,Vec3 pos,Vec3 velocity,int age) {}
    private static final List<Flight> flights=new ArrayList<>();
    private static final List<SmokeMesh> volumes=new ArrayList<>();
    // Keep the network order stable when the camera turns or crosses a cloud.
    private static final List<SmokeMesh> visible=new ArrayList<>(12);
    private static final UtilityDelta.Receiver frames=new UtilityDelta.Receiver();
    private static Vec3[] flames=new Vec3[0];
    private static ClientLevel world;
    private static long received,animated,flashTick;
    private static int flash;

    static void clear() {
        frames.clear();
        world=null;
        flash=0;
        clearTerrain();
    }

    private static void clearTerrain() {
        visible.clear();
        flights.clear();
        volumes.forEach(SmokeMesh::close);
        volumes.clear();
        flames=new Vec3[0];
    }

    static void accept(CompoundTag data) {
        if(world!=Minecraft.getInstance().level) clear();
        world=Minecraft.getInstance().level;
        if(world==null) {clear();return;}
        // Camera exposure is absolute even if a smoke delta has no usable base.
        flash=data.getInt("flash");
        flashTick=world.getGameTime();
        data=frames.apply(data);
        if(data==null) return;
        TacticalReplay.utility(data);
        flights.clear();
        received=animated=world.getGameTime();
        var cells=data.getLongArray("fire");
        var heights=data.getByteArray("fireY");
        flames=new Vec3[cells.length];
        for(int i=0;i<cells.length;i++) {
            double offset=i<heights.length?Byte.toUnsignedInt(heights[i])/255.0:.08;
            flames[i]=Vec3.atBottomCenterOf(BlockPos.of(cells[i])).add(0,offset,0);
        }
        for(var n:data.getList("throws",Tag.TAG_COMPOUND)) {
            if(flights.size()>=24) break;
            var t=(CompoundTag)n;
            UtilityItem.Kind kind;
            try {kind=UtilityItem.Kind.valueOf(t.getString("kind"));}
            catch(IllegalArgumentException ignored) {continue;}
            flights.add(new Flight(kind.stack(),new Vec3(t.getDouble("x"),t.getDouble("y"),t.getDouble("z")),
                    new Vec3(t.getFloat("dx"),t.getFloat("dy"),t.getFloat("dz")),t.getInt("age")));
        }
        int previousCount=volumes.size();
        int count=0;
        for(var n:data.getList("clouds",Tag.TAG_COMPOUND)) {
            if(count>=12) break;
            if(count==volumes.size()) volumes.add(new SmokeMesh());
            var volume=volumes.get(count);
            volume.update(SmokeCloud.load((CompoundTag)n,volume.cloud),received+count);
            count++;
        }
        if(count!=previousCount)
            PixelStrike.LOGGER.debug("[Pixel Strike] smoke received, active={}",count);
        while(volumes.size()>count) volumes.remove(volumes.size()-1).close();
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if(e.phase!=TickEvent.Phase.END || world==null) return;
        if(world!=Minecraft.getInstance().level) {
            clear();
            return;
        }
        long now=world.getGameTime();
        if(ShopScreen.paused()) {
            flashTick=now;
            return;
        }
        if(now>flashTick) {
            flash=(int)Math.max(0,flash-(now-flashTick));
            flashTick=now;
        }
        if(now-received>32) {
            if(flash<=0) clear();
            else if(!volumes.isEmpty() || !flights.isEmpty() || flames.length>0) clearTerrain();
            return;
        }
        // Static smoke snapshots are eight ticks apart. Projectile interpolation
        // is capped separately at two ticks; holes are still server-authoritative.
        if(now>animated) {
            animated=now;
            for(int i=0;i<volumes.size();i++) volumes.get(i).tick(now+i);
        }
        var rng=world.random;
        for(var p:flames) {
            world.addParticle(ParticleTypes.FLAME,p.x-.5+rng.nextDouble(),p.y,
                    p.z-.5+rng.nextDouble(),0,.035+rng.nextDouble()*.045,0);
            if(rng.nextInt(7)==0) world.addParticle(ParticleTypes.SMOKE,p.x,p.y+.27,p.z,0,.09,0);
        }
    }

    private static float elapsed(float partial) {
        return ShopScreen.paused()?0:Math.max(0,world.getGameTime()-received+partial);
    }

    private static int flashAlpha(float partial) {
        return Flashbang.alpha(flash-(ShopScreen.paused()?0:partial));
    }

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void flash(RenderGuiEvent.Post e) {
        var mc=Minecraft.getInstance();
        if(world==null || world!=mc.level || flash<=0 || mc.options.hideGui) return;
        int alpha=flashAlpha(mc.getFrameTime());
        if(alpha==0) return;
        var g=e.getGuiGraphics();
        g.fill(0,0,g.guiWidth(),g.guiHeight(),alpha<<24 | UtilityOverlay.FLASH_COLOR);
    }

    static boolean burning(Vec3 pos) {
        if(world==null || world!=Minecraft.getInstance().level) return false;
        for(var cell:flames) {
            if(pos.distanceToSqr(cell)<1.8)
                return true;
        }
        return false;
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        // Keep the local guide independent of the first utility snapshot.
        if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_PARTICLES) ThrowGuide.render(event);
        if(world==null || world!=Minecraft.getInstance().level) return;
        var camera=event.getCamera();
        var eye=camera.getPosition();
        var pose=event.getPoseStack();
        if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_ENTITIES && !flights.isEmpty()) {
            var mc=Minecraft.getInstance();
            var out=mc.renderBuffers().bufferSource();
            float dt=Math.min(2,elapsed(event.getPartialTick()));
            for(var f:flights) {
                var offset=f.pos.add(f.velocity.scale(dt)).subtract(eye);
                pose.pushPose();
                pose.translate(offset.x,offset.y,offset.z);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(26*(f.age+dt)));
                pose.scale(.48f,.48f,.48f);
                mc.getItemRenderer().renderStatic(f.stack,ItemDisplayContext.FIXED,
                        LevelRenderer.getLightColor(world,BlockPos.containing(f.pos)),OverlayTexture.NO_OVERLAY,pose,out,world,0);
                pose.popPose();
            }
            out.endBatch();
        }
        if(volumes.isEmpty() && flash<=0) return;
        // Slices can run parallel to rays near a wide FOV's edges. Composite the
        // camera's local extinction after all world targets, before hands and GUI.
        if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            int alpha=FogVolume.opacity(volumes,eye);
            // F1 skips RenderGuiEvent entirely. Draw exactly once on either path.
            int white=Minecraft.getInstance().options.hideGui?flashAlpha(event.getPartialTick()):0;
            if(alpha>0 || white>0) UtilityOverlay.draw(camera,alpha,animated,ShopScreen.paused()?0:event.getPartialTick(),white);
            return;
        }
        if(volumes.isEmpty()) return;
        // Fabulous composites a separate particle target. In the normal pipeline,
        // draw after sky clouds, when LevelRenderer already applied the camera pose.
        if(Minecraft.useShaderTransparency()) {
            if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        } else {
            if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
            pose=new PoseStack();
        }
        if(FogVolume.opacity(volumes,eye)==255) return;
        visible.clear();
        for(var v:volumes) {
            if(event.getFrustum()!=null && !event.getFrustum().isVisible(v.bounds)) continue;
            v.distance=v.cloud.center.distanceToSqr(eye);
            visible.add(v);
        }
        if(visible.isEmpty()) return;
        visible.sort(FogVolume.BACK_TO_FRONT);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            for(var volume:visible) volume.draw(pose.last().pose(),eye);
        } finally {
            VertexBuffer.unbind();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
    }
}
