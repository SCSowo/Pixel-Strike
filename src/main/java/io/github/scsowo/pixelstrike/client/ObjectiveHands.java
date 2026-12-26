package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.C4Item;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;
import java.util.*;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class ObjectiveHands {
    private record Sample(int duration,int elapsed,long at,boolean paused) {}
    private static final Map<UUID,Sample> actions=new HashMap<>();
    private static ClientLevel world;
    private static final ResourceLocation WHITE=ResourceLocation.fromNamespaceAndPath("minecraft","textures/block/white_concrete.png");

    static void accept(CompoundTag n) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || !n.hasUUID("actor")) return;
        if(world!=mc.level) {actions.clear();world=mc.level;}
        var id=n.getUUID("actor");
        int duration=n.getInt("duration");
        if(duration<=0) actions.remove(id);
        else actions.put(id,new Sample(duration,n.getInt("elapsed"),world.getGameTime(),n.getBoolean("paused")));
    }

    @SubscribeEvent public static void controls(TickEvent.ClientTickEvent e) {
        if(e.phase!=TickEvent.Phase.START) return;
        var mc=Minecraft.getInstance();
        if(world!=mc.level) {world=null;actions.clear();}
        if(!actions.isEmpty()) actions.values().removeIf(s->world.getGameTime()-s.at>12);
        if(!ObjectiveView.locked()) return;
        for(var key:mc.options.keyHotbarSlots) WatchView.drain(key);
        WatchView.drain(mc.options.keySwapOffhand);
        WatchView.drain(mc.options.keyDrop);
        WatchView.drain(mc.options.keyAttack);
        WatchView.drain(mc.options.keyPickItem);
    }

    private static ActionRig rig(LivingEntity p,float partial,boolean third) {
        if(p==null || !p.isAlive() || p.isSpectator()) return null;
        var mc=Minecraft.getInstance();
        if(p==mc.player) {
            if(p.getUseItem().getItem() instanceof C4Item)
                return new ActionRig(C4Item.PLANT_TICKS,p.getTicksUsingItem()+partial,third);
            if(!ObjectiveView.locked()) return null;
        }
        var s=world==p.level()?actions.get(p.getUUID()):null;
        if(s==null) return null;
        float delta=s.paused?0:Math.min(4,Math.max(0,world.getGameTime()-s.at+partial));
        return new ActionRig(s.duration,s.elapsed+delta,third);
    }

    private static LivingEntity camera() {
        var mc=Minecraft.getInstance();
        if(!mc.options.getCameraType().isFirstPerson()) return null;
        return mc.getCameraEntity()==mc.player?mc.player:WatchHud.focused(mc);
    }
    static boolean firstPerson() {
        var mc=Minecraft.getInstance();
        return !mc.options.hideGui && mc.screen==null && rig(camera(),0,false)!=null;
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void hand(RenderHandEvent e) {
        if(firstPerson()) e.setCanceled(true);
    }

    // Spectator cameras skip vanilla hand rendering. Draw both views in the same perspective pass.
    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void view(RenderGuiEvent.Pre e) {
        var mc=Minecraft.getInstance();
        if(mc.options.hideGui || mc.screen!=null) return;
        var p=camera();
        var rig=rig(p,mc.getFrameTime(),false);
        if(rig==null) return;
        var gui=e.getGuiGraphics();
        gui.flush();
        var stack=RenderSystem.getModelViewStack();
        stack.pushPose();
        RenderSystem.backupProjectionMatrix();
        try {
            stack.setIdentity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(ActionRig.firstView((float)gui.guiWidth()/gui.guiHeight()),VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.enableDepthTest();
            var mesh=new Mesh(new PoseStack(),gui.bufferSource(),LightTexture.FULL_BRIGHT);
            rig.draw(mesh);
            var human=p instanceof AbstractClientPlayer player?player:null;
            boolean slim=human!=null && human.getModelName().equals("slim");
            var skin=human!=null?human.getSkinTextureLocation():DefaultPlayerSkin.getDefaultSkin(p.getUUID());
            mesh.out=gui.bufferSource().getBuffer(RenderType.entityCutoutNoCull(skin));
            mesh.arm(rig,true,true,slim,human==null || human.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
            mesh.arm(rig,false,true,slim,human==null || human.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
            gui.bufferSource().endBatch();
        } finally {
            RenderSystem.restoreProjectionMatrix();
            stack.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }

    static final class Mesh extends ActionMesh {
        private final PoseStack stack;
        private final MultiBufferSource source;
        private VertexConsumer out;
        private boolean redstone;
        // Keep the sprite only for this draw so resource reloads never leave stale atlas coordinates.
        private net.minecraft.client.renderer.texture.TextureAtlasSprite shell;
        private final int light;
        Mesh(PoseStack stack,MultiBufferSource source,int light) {
            this.light=light;
            this.stack=stack;
            this.source=source;
        }
        @Override public void block(org.joml.Matrix4f transform) {
            stack.pushPose();
            stack.mulPoseMatrix(transform);
            stack.last().normal().mul(new org.joml.Matrix3f(transform));
            stack.translate(-4,-7.3,-4);
            stack.scale(8,8,8);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                    net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState(),
                    stack,source,light,OverlayTexture.NO_OVERLAY);
            stack.popPose();
            out=null;
        }
        @Override protected void vertex(Vector3f p,Vector3f n,float u,float v,int rgb) {
            if(rgb!=-1 && (out==null || (rgb==-2)!=redstone)) {
                redstone=rgb==-2;
                if(redstone) {
                    // Vanilla cube_all uses the same sprite for its six faces and its particles.
                    if(shell==null) shell=Minecraft.getInstance().getBlockRenderer()
                            .getBlockModel(net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState())
                            .getParticleIcon(net.minecraftforge.client.model.data.ModelData.EMPTY);
                    out=shell.wrap(source.getBuffer(RenderType.entityCutoutNoCull(shell.atlasLocation())));
                } else out=source.getBuffer(RenderType.entityCutoutNoCull(WHITE));
            }
            var matrix=stack.last();
            float size=rgb==-2?16:64;
            if(rgb==-2) rgb=0xffffff;
            out.vertex(matrix.pose(),p.x,p.y,p.z).color(rgb>>16&255,rgb>>8&255,rgb&255,255)
                    .uv(u/size,v/size).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                    .normal(matrix.normal(),n.x,n.y,n.z).endVertex();
        }
    }

    static ActionRig dismantling(float partial) {
        if(world==null || world!=Minecraft.getInstance().level) return null;
        for(var s:actions.values()) if(s.duration!=C4Item.PLANT_TICKS) {
            float delta=s.paused?0:Math.min(4,Math.max(0,world.getGameTime()-s.at+partial));
            return new ActionRig(s.duration,s.elapsed+delta);
        }
        return null;
    }

    public static boolean prop(LivingEntity p,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        var rig=rig(p,partial,true);
        if(rig==null) return false;
        if(p.isInvisible()) return true;
        pose.pushPose();
        pose.translate(0,1.5,0);
        pose.scale(-1f/16,-1f/16,1f/16);
        var mesh=new Mesh(pose,buffers,light);
        if(rig.plant) rig.draw(mesh);
        else rig.tool(mesh); // The shell stays on the floor. Only the hands carry tools.
        pose.popPose();
        return true;
    }

    public static void pose(PlayerModel<?> model,LivingEntity p) {
        var rig=rig(p,Minecraft.getInstance().getFrameTime(),true);
        if(rig==null) return;
        float bend=rig.bend;
        if(bend>0) {
            model.body.xRot=.58f*bend;
            model.body.y=5.1f*bend;
            model.jacket.copyFrom(model.body);
            model.head.y=5.8f*bend;
            model.head.z=-3*bend;
            model.leftArm.y=model.rightArm.y=2+6*bend;
            model.leftArm.z=model.rightArm.z=-2*bend;
            model.leftLeg.z=model.rightLeg.z=3*bend;
            model.leftPants.copyFrom(model.leftLeg);
            model.rightPants.copyFrom(model.rightLeg);
        }
        model.head.xRot=Math.max(model.head.xRot,.45f+.22f*bend);
        model.hat.copyFrom(model.head);
        arm(model.rightArm,model.rightSleeve,rig.right);
        arm(model.leftArm,model.leftSleeve,rig.left);
    }

    private static void arm(ModelPart arm,ModelPart sleeve,Vector3f hand) {
        float dx=hand.x+arm.x,dy=hand.y-24+arm.y,dz=hand.z-arm.z;
        double reach=Math.hypot(dx,dz);
        arm.setRotation(-(float)Math.atan2(reach,-dy),(float)Math.atan2(dx,-dz),0);
        arm.yScale=(float)Math.hypot(reach,dy)/10;
        sleeve.copyFrom(arm);
    }

    @SubscribeEvent public static void restore(RenderLivingEvent.Post<?,?> e) {
        if(e.getRenderer().getModel() instanceof PlayerModel<?> model && (actions.containsKey(e.getEntity().getUUID())
                || e.getEntity().getUseItem().getItem() instanceof C4Item)) {
            model.head.z=model.hat.z=0;
            model.rightArm.yScale=model.leftArm.yScale=model.rightSleeve.yScale=model.leftSleeve.yScale=1;
        }
    }
}
