package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.SmokeCloud;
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
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import java.util.*;
import static io.github.scsowo.pixelstrike.client.FogVolume.*;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class UtilityView {
    private record Flight(ItemStack stack,Vec3 pos,Vec3 velocity,int age) {}
    private static final List<Flight> flights=new ArrayList<>();
    private static final List<FogVolume> volumes=new ArrayList<>();
    private static Vec3[] flames=new Vec3[0];
    private static ClientLevel world;
    private static long received,animated;
    private static int flash;

    static void clear() {
        world=null;
        flights.clear();
        volumes.clear();
        flames=new Vec3[0];
        flash=0;
    }

    static void accept(CompoundTag data) {
        world=Minecraft.getInstance().level;
        if(world==null) {clear();return;}
        flights.clear();
        received=animated=world.getGameTime();
        flash=data.getInt("flash");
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
            if(count==volumes.size()) volumes.add(new FogVolume());
            var volume=volumes.get(count++);
            volume.update(SmokeCloud.load((CompoundTag)n,volume.cloud));
        }
        if(count!=previousCount)
            PixelStrike.LOGGER.debug("[Pixel Strike] smoke received, active={}",count);
        volumes.subList(count,volumes.size()).clear();
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if(e.phase!=TickEvent.Phase.END || world==null) return;
        if(world!=Minecraft.getInstance().level || (!ShopScreen.paused() && world.getGameTime()-received>30)) {
            clear();
            return;
        }
        if(ShopScreen.paused()) return;
        long now=world.getGameTime();
        // Static smoke snapshots are eight ticks apart. Projectile interpolation
        // is capped separately at two ticks; holes are still server-authoritative.
        if(now>animated && now-received<=8) {
            animated=now;
            for(var volume:volumes) volume.tick();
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

    @SubscribeEvent public static void flash(RenderGuiEvent.Post e) {
        if(world==null || world!=Minecraft.getInstance().level || flash<=0) return;
        float left=flash-elapsed(Minecraft.getInstance().getFrameTime());
        if(left<=0) return;
        var g=e.getGuiGraphics();
        g.fill(0,0,g.guiWidth(),g.guiHeight(),(int)(250*Math.min(1,left/18))<<24 | 0xfff8e4);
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
        if(volumes.isEmpty()) return;
        // Fabulous composites a separate particle target. In the normal pipeline,
        // draw after sky clouds, when LevelRenderer already applied the camera pose.
        if(Minecraft.useShaderTransparency()) {
            if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        } else {
            if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
            pose=new PoseStack();
        }
        volumes.sort(Comparator.comparingDouble(v->-v.cloud.center.distanceToSqr(eye)));
        var look=camera.getLookVector();
        int axis=Math.abs(look.x)>Math.abs(look.z)?0:2;
        if(Math.abs(look.y)>Math.abs(look.get(axis))) axis=1;
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            var buf=Tesselator.getInstance().getBuilder();
            buf.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            for(var volume:volumes) {
                var center=volume.cloud.center;
                if(event.getFrustum()!=null && !event.getFrustum().isVisible(AABB.ofSize(center,SmokeCloud.SIZE,SmokeCloud.SIZE,SmokeCloud.SIZE))) continue;
                volume.prepare();
                var delta=center.subtract(eye);
                pose.pushPose();
                pose.translate(delta.x,delta.y,delta.z);
                layers(volume,pose.last().pose(),buf,axis,look.get(axis)>0);
                pose.popPose();
            }
            BufferUploader.drawWithShader(buf.end());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
    }

    // Traverse the dominant axis back to front. Depth testing cuts each layer
    // at opaque geometry, including when the camera is inside the smoke.
    private static void layers(FogVolume v,Matrix4f m,BufferBuilder b,int axis,boolean reverse) {
        int[] stride={1,N,N*N};
        int du=stride[(axis+1)%3],dv=stride[(axis+2)%3];
        for(int s=0;s<N;s++) {
            int k=reverse?N-1-s:s;
            for(int j=0;j<N;j++) for(int i=0;i<N;i++) {
                int color=v.color(k*stride[axis]+j*dv+i*du);
                if((color>>>24)==0) continue;
                // Flat faces span half a sample either side of the density point.
                // Interpolating adjacent corners would blur the block silhouette.
                vertex(b,m,axis,k,i,j,color);
                vertex(b,m,axis,k,i+1,j,color);
                vertex(b,m,axis,k,i+1,j+1,color);
                vertex(b,m,axis,k,i,j+1,color);
            }
        }
    }
    private static void vertex(BufferBuilder b,Matrix4f m,int axis,int k,int i,int j,int color) {
        float d=coord(k),u=coord(i)-STEP*.5f,v=coord(j)-STEP*.5f;
        if(axis==0) b.vertex(m,d,u,v);
        else if(axis==1) b.vertex(m,v,d,u);
        else b.vertex(m,u,v,d);
        b.color(color).endVertex();
    }
}
