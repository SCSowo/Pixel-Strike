package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.WatchScope;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="com.tacz.guns.client.gameplay.LocalPlayerAim",remap=false)
abstract class WatchAimMixin {
    // Both the gun transform and the scope's ocular stencil ask the local client for this value.
    @Inject(method="getClientAimingProgress(F)F",at=@At("HEAD"),cancellable=true,require=0)
    private void pixelstrike$watchAim(float partial,CallbackInfoReturnable<Float> cb) {
        float progress=WatchScope.renderAim();
        if(progress>=0) cb.setReturnValue(progress);
    }
}
