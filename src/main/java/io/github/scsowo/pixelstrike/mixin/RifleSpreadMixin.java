package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.MatchMovement;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;

@Pseudo
@Mixin(targets="com.tacz.guns.item.ModernKineticGunItem",remap=false)
abstract class RifleSpreadMixin {
    // TaCZ's arguments after the pellet index are speed, inaccuracy, pitch and yaw.
    @ModifyVariable(method="doBulletSpread",at=@At("HEAD"),argsOnly=true,ordinal=1,require=0)
    private float pixelstrike$spread(float spread,@Coerce Object holder,ItemStack gun,LivingEntity shooter) {
        return shooter instanceof ServerPlayer player?MatchMovement.spread(player,gun,spread):spread;
    }
}
