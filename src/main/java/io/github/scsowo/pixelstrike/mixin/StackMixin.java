package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.TeamStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=Entity.class,remap=false)
abstract class StackMixin {
    // Vanilla uses the same entity boxes for landing, sneak-edge checks and server movement.
    @Inject(method={"canCollideWith","m_7337_"},at=@At("HEAD"),cancellable=true,require=1)
    private void pixelstrike$platform(Entity other,CallbackInfoReturnable<Boolean> ci) {
        if((Object)this instanceof Player upper && other instanceof Player base && TeamStack.collide(upper,base))
            ci.setReturnValue(true);
    }

    @ModifyVariable(method={"collide","m_20272_"},at=@At("HEAD"),argsOnly=true,require=1)
    private Vec3 pixelstrike$step(Vec3 motion) {
        return (Object)this instanceof Player p ? TeamStack.assist(p,motion) : motion;
    }

    @Inject(method={"push(Lnet/minecraft/world/entity/Entity;)V","m_7334_(Lnet/minecraft/world/entity/Entity;)V"},
            at=@At("HEAD"),cancellable=true,require=1)
    private void pixelstrike$push(Entity other,CallbackInfo ci) {
        if((Object)this instanceof Player a && other instanceof Player b && TeamStack.suppressPush(a,b))
            ci.cancel();
    }
}
