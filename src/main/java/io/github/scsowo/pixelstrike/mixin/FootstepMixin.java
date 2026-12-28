package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.MatchMovement;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=Entity.class,remap=false)
abstract class FootstepMixin {
    @Inject(method={"walkingStepSound","m_280440_"},at=@At("HEAD"),cancellable=true,require=1)
    private void pixelstrike$quiet(CallbackInfo ci) {
        if((Object)this instanceof Player p && MatchMovement.silent(p)) ci.cancel();
    }
}
