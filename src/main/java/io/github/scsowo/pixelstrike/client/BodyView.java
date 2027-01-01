package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

/** Draw only the server's snapshots. No client-side entities, AI, loot or name tags. */
@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class BodyView {
    private static final Map<UUID,Body> bodies=new HashMap<>();
    private static ClientLevel world;
    private static PlayerModel<AbstractClientPlayer> normal,slim;
    private static double received;

    private record Body(UUID id,boolean bot,byte skin,Vec3[] from,Vec3[] to,double at) {
        Vec3[] sample(double age) {
            if(age>=2 || from==to) return to;
            var pose=new Vec3[Ragdoll.COUNT];
            for(int i=0;i<pose.length;i++) pose[i]=from[i].lerp(to[i],Math.max(0,age*.5));
            return pose;
        }
    }

    static void accept(CompoundTag tag) {
        var level=Minecraft.getInstance().level;
        if(world!=level) clear();
        if(level==null) return;
        world=level;
        double now=MatchHeader.now();
        if(now-received>45) bodies.clear();
        boolean delta=tag.getBoolean("delta");
        var next=delta?null:new HashSet<UUID>();
        var list=tag.getList("bodies",Tag.TAG_COMPOUND);
        for(int i=0;i<list.size();i++) {
            var entry=list.getCompound(i);
            if(!entry.hasUUID("id")) continue;
            var id=entry.getUUID("id");
            var pose=RoundBodies.points(entry);
            if(pose.length!=Ragdoll.COUNT) continue;
            if(!delta) next.add(id);
            var old=bodies.get(id);
            var before=old==null?pose:old.sample(now-old.at);
            bodies.put(id,new Body(id,entry.getBoolean("bot"),entry.getByte("botSkin"),before,pose,now));
        }
        if(!delta) bodies.keySet().retainAll(next);
        received=now;
    }

    private static void clear() {
        bodies.clear();
        world=null;
        normal=slim=null;
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {clear();}

    @SubscribeEvent public static void hideDeath(RenderLivingEvent.Pre<?,?> event) {
        var entity=event.getEntity();
        if(entity.level()==world && entity.isDeadOrDying() && bodies.containsKey(entity.getUUID()))
            event.setCanceled(true);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES || bodies.isEmpty()) return;
        var mc=Minecraft.getInstance();
        double now=MatchHeader.now(),age=now-received;
        if(mc.level!=world || age>45 || mc.getConnection()==null) {clear();return;}
        var camera=event.getCamera().getPosition();
        var pose=event.getPoseStack();
        var buffers=mc.renderBuffers().bufferSource();
        for(var body:bodies.values()) {
            var center=body.to[Ragdoll.PELVIS];
            if(camera.distanceToSqr(center)>128*128 || !event.getFrustum().isVisible(AABB.ofSize(center,3,3,3))) continue;
            var info=body.bot?null:mc.getConnection().getPlayerInfo(body.id);
            var skin=body.bot?BotRenderer.skin(body.skin,body.id):info==null?DefaultPlayerSkin.getDefaultSkin(body.id):info.getSkinLocation();
            boolean thin=body.bot || (info!=null && "slim".equals(info.getModelName()));
            if(thin && slim==null) slim=new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM),true);
            if(!thin && normal==null) normal=new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER),false);
            var model=thin?slim:normal;
            var player=body.bot?null:world.getPlayerByUUID(body.id);
            var type=RenderType.entityCutoutNoCull(skin);
            var out=buffers.getBuffer(type);
            int light=LevelRenderer.getLightColor(world,BlockPos.containing(center));
            for(var box:BodyPose.boxes(body.sample(now-body.at))) {
                var d=box.center().subtract(camera);
                var x=box.x();
                var y=box.y();
                var z=box.z();
                pose.pushPose();
                pose.translate(d.x,d.y,d.z);
                pose.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(
                        (float)x.x,(float)x.y,(float)x.z,(float)y.x,(float)y.y,(float)y.z,
                        (float)z.x,(float)z.y,(float)z.z)));
                var layer=switch(box.part()) {
                    case HEAD -> PlayerModelPart.HAT;
                    case TORSO -> PlayerModelPart.JACKET;
                    case LEFT_ARM -> PlayerModelPart.LEFT_SLEEVE;
                    case RIGHT_ARM -> PlayerModelPart.RIGHT_SLEEVE;
                    case LEFT_LEG -> PlayerModelPart.LEFT_PANTS_LEG;
                    case RIGHT_LEG -> PlayerModelPart.RIGHT_PANTS_LEG;
                };
                boolean outer=player==null || player.isModelPartShown(layer);
                float arm=thin?.5f:1f;
                switch(box.part()) {
                    case HEAD -> part(pose,out,light,model.head,model.hat,outer,0,-4);
                    case TORSO -> part(pose,out,light,model.body,model.jacket,outer,0,6);
                    case LEFT_ARM -> part(pose,out,light,model.leftArm,model.leftSleeve,outer,arm,4);
                    case RIGHT_ARM -> part(pose,out,light,model.rightArm,model.rightSleeve,outer,-arm,4);
                    case LEFT_LEG -> part(pose,out,light,model.leftLeg,model.leftPants,outer,0,6);
                    case RIGHT_LEG -> part(pose,out,light,model.rightLeg,model.rightPants,outer,0,6);
                }
                pose.popPose();
            }
            buffers.endBatch(type);
        }
    }

    private static void part(PoseStack pose,VertexConsumer out,int light,ModelPart base,ModelPart wear,
                             boolean outer,float centerX,float centerY) {
        // Dedicated models: replace vanilla pivots without touching the live player's renderer.
        base.setPos(-centerX,-centerY,0);
        base.render(pose,out,light,OverlayTexture.NO_OVERLAY);
        if(outer) {
            wear.setPos(-centerX,-centerY,0);
            wear.render(pose,out,light,OverlayTexture.NO_OVERLAY);
        }
    }
}
