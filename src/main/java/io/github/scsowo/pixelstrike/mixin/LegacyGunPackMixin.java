package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.LegacyGunPack;
import java.nio.file.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="com.tacz.guns.resource.GunPackLoader",remap=false)
abstract class LegacyGunPackMixin {
    @Inject(method="fromDirPath",at=@At("HEAD"),cancellable=true,require=0)
    private static void pixelstrike$skipLegacyPack(Path dir,CallbackInfoReturnable<?> cir) {
        if(LegacyGunPack.skip(dir)) cir.setReturnValue(null);
    }
}
