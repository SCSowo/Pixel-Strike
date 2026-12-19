package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.ShopScreen;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Pseudo
@Mixin(targets={"journeymap.client.event.forge.ForgeHudOverlayEvents",
        "journeymap.client.event.forge.ForgeRenderLevelLastEvent"},remap=false)
abstract class JourneyHudMixin {
    @Inject(method={"preOverlayLow","preOverlay","postOverlay","onRenderWorldLastEvent"},
            at=@At("HEAD"),cancellable=true,require=0)
    private void pixelstrike$hide(CallbackInfo ci) {
        if(ShopScreen.enrolled()) ci.cancel();
    }
}
