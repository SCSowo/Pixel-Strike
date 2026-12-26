package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.RadarView;
import io.github.scsowo.pixelstrike.demo.UtilityItem;
import io.github.scsowo.pixelstrike.demo.RoundLoot;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

@Mixin(value=net.minecraft.client.renderer.entity.ItemEntityRenderer.class,remap=false)
abstract class GroundGunMixin {
    @Inject(method={"render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            "m_7392_(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
            at=@At("HEAD"),cancellable=true,require=1)
    private void pixelstrike$gun(ItemEntity item,float yaw,float partial,PoseStack pose,
                                  MultiBufferSource buffers,int light,CallbackInfo ci) {
        if(!RadarView.groundEquipment(item)) return;
        pose.pushPose();
        boolean gun=RoundLoot.gun(item.getItem());
        boolean bomb=RoundLoot.temporary(item.getItem());
        float scale=gun?.8f:bomb?.46f:.58f;
        // Lying on the side, the model's positive Z extent becomes its floor offset.
        double offset=gun?.085:bomb?.23:.02;
        if(item.getItem().getItem() instanceof UtilityItem utility)
            offset=scale*(utility.kind==UtilityItem.Kind.HE?4.1:3.1)/16;
        pose.translate(0,item.onGround()?offset:Math.max(.18,offset),0);
        pose.mulPose(Axis.YP.rotationDegrees(item.getId()*137f%360));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        if(!item.onGround()) pose.mulPose(Axis.ZP.rotationDegrees((item.tickCount+partial)*14));
        pose.scale(scale,scale,scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(item.getItem(),gun?ItemDisplayContext.FIXED:ItemDisplayContext.NONE,
                light,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,pose,buffers,item.level(),item.getId());
        pose.popPose();
        ci.cancel();
    }
}
