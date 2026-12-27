package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.CompetitiveGuns;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets="com.tacz.guns.entity.shooter.LivingEntityAim",remap=false)
abstract class RifleAimMixin {
    @Shadow @Final private LivingEntity shooter;

    // Also enforce the rule for a direct server-side aim request.
    @ModifyVariable(method="aim(Z)V",at=@At("HEAD"),argsOnly=true,ordinal=0,require=0)
    private boolean pixelstrike$hipFire(boolean aiming) {
        return aiming && !CompetitiveGuns.hipFireOnly(shooter.getMainHandItem());
    }
}
