package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.C4Item;
import io.github.scsowo.pixelstrike.demo.Guards;
import io.github.scsowo.pixelstrike.demo.Defuse;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;
import java.util.*;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class ObjectiveHands {
    private record Sample(int duration,int elapsed,long at,float partial,boolean paused,int generation,Vec3 placement) {
        float time(float frame) {
            return elapsed+(paused?0:Mth.clamp(world.getGameTime()-at+frame-partial,0,4));
        }
        boolean opening() {
            var state=ObjectiveView.objective();
            return duration!=C4Item.PLANT_TICKS && state!=null && !state.defused()
                    && (generation==-1 || generation==state.generation());
        }
    }
    private static final Map<UUID,Sample> actions=new HashMap<>();
    private static ClientLevel world;
    private static int facingGeneration=-1;
    private static float facing;
    static float facing() {
        var state=ObjectiveView.objective();
        return state!=null && facingGeneration==state.generation()?facing:0;
    }
    private static final ResourceLocation WHITE=ResourceLocation.fromNamespaceAndPath("minecraft","textures/block/white_concrete.png");

    static void accept(CompoundTag n) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || !n.hasUUID("actor")) return;
        if(world!=mc.level) {actions.clear();world=mc.level;facingGeneration=-1;}
        var id=n.getUUID("actor");
        int duration=n.getInt("duration");
        // Retain the angle of the final hold for the empty shell after the hands are gone.
        if(n.contains("facing") && (!actions.containsKey(id) || n.getInt("generation")!=facingGeneration)) {
            facingGeneration=n.getInt("generation");
            facing=n.getFloat("facing");
        }
        if(duration<=0) actions.remove(id);
        else actions.put(id,new Sample(duration,n.getInt("elapsed"),world.getGameTime(),mc.getFrameTime(),
                n.getBoolean("paused"),n.contains("generation")?n.getInt("generation"):-1,
                n.contains("placement")?Defuse.modelCenter(Vec3.atCenterOf(BlockPos.of(n.getLong("placement")))):null));
    }

    @SubscribeEvent public static void controls(TickEvent.ClientTickEvent e) {
        if(e.phase!=TickEvent.Phase.START) return;
        var mc=Minecraft.getInstance();
        if(world!=mc.level) {world=null;actions.clear();facingGeneration=-1;}
        if(!actions.isEmpty()) actions.entrySet().removeIf(entry->{
            long age=world.getGameTime()-entry.getValue().at;
            return age<0 || age>12;
        });
        if(!ObjectiveView.locked()) return;
        for(var key:mc.options.keyHotbarSlots) WatchView.drain(key);
        WatchView.drain(mc.options.keySwapOffhand);
        WatchView.drain(mc.options.keyDrop);
        WatchView.drain(mc.options.keyAttack);
        WatchView.drain(mc.options.keyPickItem);
    }

    private static ActionRig.Target contact(LivingEntity p,Sample sample,float partial,boolean planting) {
        var feet=p.getPosition(partial);
        Vec3 center;
        if(planting) center=sample!=null && sample.placement!=null?sample.placement:feet.add(0,.25,0);
        else {
            var state=ObjectiveView.objective();
            if(state==null) return null;
            center=Defuse.modelCenter(state.center());
        }
        // Invert body rotation and the vanilla player renderer's scale and -1/8 block crouch offset.
        float yaw=(Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot)-180)*Mth.DEG_TO_RAD;
        var local=center.subtract(feet).scale(16).toVector3f().rotateY(yaw);
        boolean player=p instanceof AbstractClientPlayer;
        if(player && p.isCrouching()) local.y+=2;
        return new ActionRig.Target(local,planting?0:facing()+yaw,player?.9375f:1);
    }

    private static ActionRig rig(LivingEntity p,float partial,boolean third) {
        if(p==null || !p.isAlive() || p.isSpectator()) return null;
        var mc=Minecraft.getInstance();
        var s=world==p.level()?actions.get(p.getUUID()):null;
        int duration;
        float time;
        if(p==mc.player && p.getUseItem().getItem() instanceof C4Item) {
            duration=C4Item.PLANT_TICKS;
            time=p.getTicksUsingItem()+partial;
        } else if(p==WatchHud.focused(mc)) {
            duration=WatchHud.duration();
            if(duration<=0) return null;
            time=duration-WatchHud.remaining(mc)/50f;
        } else {
            if(p==mc.player && !ObjectiveView.locked()) return null;
            if(s==null || s.duration!=C4Item.PLANT_TICKS && !s.opening()) return null;
            duration=s.duration;
            time=s.time(partial);
        }
        return new ActionRig(duration,time,third,third?contact(p,s,partial,duration==C4Item.PLANT_TICKS):null);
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
            boolean slim=p instanceof Guards.Guard || (human!=null && human.getModelName().equals("slim"));
            var skin=human!=null?human.getSkinTextureLocation():
                    p instanceof Guards.Guard bot?BotRenderer.skin(bot.skin(),bot.getUUID()):DefaultPlayerSkin.getDefaultSkin(p.getUUID());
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
        private static final ItemStack SHEARS=new ItemStack(Items.SHEARS);
        private final PoseStack stack;
        private final MultiBufferSource source;
        private VertexConsumer out;
        // Cache only during this draw. Resource reloads can change the active model and atlas.
        private TextureAtlasSprite[] faces;
        private TextureAtlasSprite shell;
        private final int light;
        Mesh(PoseStack stack,MultiBufferSource source,int light) {
            this.light=light;
            this.stack=stack;
            this.source=source;
        }
        @Override public void shears(org.joml.Matrix4f transform) {
            var mc=Minecraft.getInstance();
            stack.pushPose();
            stack.mulPoseMatrix(transform);
            stack.last().normal().rotate(transform.getUnnormalizedRotation(new org.joml.Quaternionf()));
            mc.getItemRenderer().renderStatic(SHEARS,ItemDisplayContext.NONE,light,OverlayTexture.NO_OVERLAY,
                    stack,source,mc.level,0);
            stack.popPose();
            out=null;
        }
        @Override public void block(org.joml.Matrix4f transform) {
            stack.pushPose();
            stack.mulPoseMatrix(transform);
            stack.last().normal().mul(new org.joml.Matrix3f(transform));
            stack.translate(-4,-7.3,-4);
            stack.scale(8,8,8);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                    Blocks.REDSTONE_BLOCK.defaultBlockState(),
                    stack,source,light,OverlayTexture.NO_OVERLAY);
            stack.popPose();
            out=null;
        }
        @Override protected void shellFace(int x,int y,int z) {
            if(faces==null) {
                var state=Blocks.REDSTONE_BLOCK.defaultBlockState();
                var model=Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
                var random=RandomSource.create(42L);
                faces=new TextureAtlasSprite[6];
                for(var side:Direction.values()) {
                    random.setSeed(42L);
                    var quads=model.getQuads(state,side,random,ModelData.EMPTY,null);
                    faces[side.ordinal()]=quads.isEmpty()?model.getParticleIcon(ModelData.EMPTY):quads.get(0).getSprite();
                }
            }
            var sprite=faces[Direction.getNearest(x,y,z).ordinal()];
            if(sprite!=shell || out==null) {
                shell=sprite;
                out=sprite.wrap(source.getBuffer(RenderType.entityCutoutNoCull(sprite.atlasLocation())));
            }
        }
        @Override protected void vertex(Vector3f p,Vector3f n,float u,float v,int rgb) {
            if(rgb>=0 && (out==null || shell!=null)) {
                shell=null;
                out=source.getBuffer(RenderType.entityCutoutNoCull(WHITE));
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
        for(var s:actions.values()) if(s.opening()) return new ActionRig(s.duration,s.time(partial));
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
        if(bend>0 || p.isCrouching()) {
            float offset=p instanceof AbstractClientPlayer && p.isCrouching()?2:0;
            model.body.xRot=.5f+.34f*bend;
            model.body.y=5.2f+1.8f*bend-offset;
            model.jacket.copyFrom(model.body);
            model.head.y=6.2f+1.8f*bend-offset;
            model.head.z=-1.5f-2*bend;
            model.leftArm.y=model.rightArm.y=7.2f+2.6f*bend-offset;
            model.leftArm.z=model.rightArm.z=-1.4f-2.5f*bend;
            model.leftLeg.z=model.rightLeg.z=4;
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
        arm.yScale=Mth.clamp((float)Math.hypot(reach,dy)/10,.78f,1.36f);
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
