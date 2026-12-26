package io.github.scsowo.pixelstrike.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.scsowo.pixelstrike.client.ObjectiveHands;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ItemInHandLayer.class,remap=false,priority=1200)
abstract class ObjectiveItemMixin {
    @Inject(method={"render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            "m_6494_(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V"},
            at=@At("HEAD"),cancellable=true,require=1)
    private void pixelstrike$device(PoseStack pose,MultiBufferSource buffers,int light,LivingEntity p,float swing,
                                   float amount,float partial,float age,float yaw,float pitch,CallbackInfo ci) {
        if(ObjectiveHands.prop(p,partial,pose,buffers,light)) ci.cancel();
    }
}
