package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.ClientMovement;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=LivingEntity.class,remap=false)
abstract class TravelMixin {
    @Unique private boolean pixelstrike$ownFriction;
    @Unique private boolean pixelstrike$startedGrounded;

    // Only replace horizontal acceleration. Vanilla still performs the move, collision
    // resolution, gravity, step-up, ledge protection, block effects and fall damage.
    @ModifyVariable(method={"handleRelativeFrictionAndCalculateMovement","m_21074_"},
            at=@At("HEAD"),argsOnly=true,require=1)
    private Vec3 pixelstrike$accelerate(Vec3 input) {
        pixelstrike$ownFriction=(Object)this instanceof LocalPlayer p && ClientMovement.accelerate(p,input);
        if(pixelstrike$ownFriction) pixelstrike$startedGrounded=((LocalPlayer)(Object)this).onGround();
        return pixelstrike$ownFriction?Vec3.ZERO:input;
    }

    // travel() multiplies the collision result by horizontal drag and applies a separate
    // 0.98 factor to Y. Cancelling all friction would raise the vanilla jump apex.
    @Inject(method={"handleRelativeFrictionAndCalculateMovement","m_21074_"},
            at=@At("RETURN"),cancellable=true,require=1)
    private void pixelstrike$drag(Vec3 input,float friction,CallbackInfoReturnable<Vec3> ci) {
        if(!pixelstrike$ownFriction || ((LivingEntity)(Object)this).shouldDiscardFriction()) return;
        float drag=pixelstrike$startedGrounded?friction*.91f:.91f;
        if(drag<=0) return;
        var v=ci.getReturnValue();
        ci.setReturnValue(new Vec3(v.x/drag,v.y,v.z/drag));
    }
}
