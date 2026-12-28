package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.RifleCamera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.tacz.guns.client.event.CameraSetupEvent",remap=false)
abstract class RifleCameraMixin {
    // After TaCZ has checked the logical side, local shooter and held gun. Its usual
    // spline writes random offsets into the next shot's actual player rotation.
    @Inject(method="initialCameraRecoil",at=@At(value="INVOKE",target=
            "Lcom/tacz/guns/api/entity/IGunOperator;fromLivingEntity(Lnet/minecraft/world/entity/LivingEntity;)Lcom/tacz/guns/api/entity/IGunOperator;"),
            cancellable=true,require=0)
    private static void pixelstrike$kick(CallbackInfo ci) {
        if(RifleCamera.fire()) ci.cancel();
    }
}
