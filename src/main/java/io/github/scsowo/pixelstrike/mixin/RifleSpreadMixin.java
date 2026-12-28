package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.MatchMovement;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.tacz.guns.item.ModernKineticGunItem",remap=false)
abstract class RifleSpreadMixin {
    // Both built-in rifles use TaCZ's single projectile, non-scripted shootFromRotation path.
    @Inject(method="doBulletSpread",at=@At("HEAD"),cancellable=true,require=0)
    private void pixelstrike$spread(@Coerce Object holder,ItemStack gun,LivingEntity shooter,Projectile bullet,
                                    int pellet,float speed,float spread,float pitch,float yaw,CallbackInfo ci) {
        if(pellet==0 && shooter instanceof ServerPlayer player
                && MatchMovement.shoot(player,gun,bullet,speed,spread,pitch,yaw)) ci.cancel();
    }
}
