package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.ClientMovement;
import io.github.scsowo.pixelstrike.demo.MatchMovement;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=LocalPlayer.class,remap=false)
abstract class LocalMovementMixin {
    @Inject(method={"serverAiStep","m_6140_"},at=@At("RETURN"),require=1)
    private void pixelstrike$input(CallbackInfo ci) {
        ClientMovement.input((LocalPlayer)(Object)this);
    }

    @Inject(method={"canStartSprinting","m_264082_","isAutoJumpEnabled","m_108638_"},
            at=@At("HEAD"),cancellable=true,require=2)
    private void pixelstrike$manual(CallbackInfoReturnable<Boolean> ci) {
        var p=(LocalPlayer)(Object)this;
        if(ClientMovement.active(p) && MatchMovement.walking(p)) ci.setReturnValue(false);
    }
}
