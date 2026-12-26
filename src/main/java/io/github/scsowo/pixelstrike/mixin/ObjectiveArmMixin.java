package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.ObjectiveHands;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=PlayerModel.class,remap=false,priority=800)
abstract class ObjectiveArmMixin {
    @Inject(method={"setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            "m_6973_(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V"},at=@At("TAIL"),require=1)
    private void pixelstrike$arms(LivingEntity p,float swing,float weight,float age,float yaw,float pitch,CallbackInfo ci) {
        ObjectiveHands.pose((PlayerModel<?>)(Object)this,p);
    }
}
