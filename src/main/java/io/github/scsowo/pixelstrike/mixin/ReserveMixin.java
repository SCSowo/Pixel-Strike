package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.MatchSupply;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="com.tacz.guns.entity.shooter.LivingEntityAmmoCheck",remap=false)
abstract class ReserveMixin {
    @Shadow @Final private LivingEntity shooter;
    @Inject(method={"needCheckAmmo","consumesAmmoOrNot"},at=@At("HEAD"),cancellable=true,require=0)
    private void pixelstrike$finite(CallbackInfoReturnable<Boolean> cb) {
        if(MatchSupply.tracked(shooter.getMainHandItem())) cb.setReturnValue(true);
    }
}
