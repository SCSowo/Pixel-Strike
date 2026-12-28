package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.CompetitiveGuns;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.tacz.guns.client.gameplay.LocalPlayerAim",remap=false)
abstract class LocalRifleAimMixin {
    @Shadow @Final private LocalPlayer player;

    // Cancel before TaCZ starts the transition or sends an aim packet. Always allow release.
    @Inject(method="aim(Z)V",at=@At("HEAD"),cancellable=true,require=0)
    private void pixelstrike$hipFire(boolean aiming,CallbackInfo ci) {
        if(aiming && CompetitiveGuns.hipFireOnly(player.getMainHandItem())) ci.cancel();
    }
}
