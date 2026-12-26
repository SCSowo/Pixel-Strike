package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.BodyCollision;
import io.github.scsowo.pixelstrike.demo.RoundDemo;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** TaCZ processes entity hits in distance order, then calls onHitBlock even for a miss.
 * Check each unobstructed segment before its target is damaged or a block is broken. */
@Pseudo
@Mixin(targets="com.tacz.guns.entity.EntityKineticBullet",remap=false)
abstract class BodyHitMixin {
    @Shadow private int pierce;
    @Shadow private boolean explosion;
    @Unique private Set<UUID> pixelstrike$passed;
    @Unique private float pixelstrike$energy=1;

    @Inject(method="onHitEntity",at=@At("HEAD"),cancellable=true,require=0)
    private void pixelstrike$beforeEntity(@Coerce Object hit,Vec3 start,Vec3 end,CallbackInfo ci) {
        if(!(hit instanceof EntityHitResult entity) || explosion || !RoundDemo.running()) return;
        pixelstrike$intercept(start,entity.getLocation(),ci);
        // Killing a player may create a body inside this very hit callback.
        if(!ci.isCancelled() && pierce>1) {
            if(pixelstrike$passed==null) pixelstrike$passed=new HashSet<>();
            pixelstrike$passed.add(entity.getEntity().getUUID());
        }
    }

    @Inject(method="onHitBlock",at=@At("HEAD"),cancellable=true,require=0)
    private void pixelstrike$beforeBlock(BlockHitResult hit,Vec3 start,Vec3 end,CallbackInfo ci) {
        pixelstrike$intercept(start,hit.getType()==HitResult.Type.MISS?end:hit.getLocation(),ci);
    }

    @Unique private void pixelstrike$intercept(Vec3 start,Vec3 end,CallbackInfo ci) {
        if(explosion) return;
        var shot=(Projectile)(Object)this;
        if(shot.isRemoved()) return;
        while(true) {
            var hit=BodyCollision.strike(shot,pixelstrike$passed,start,end,pixelstrike$energy);
            if(hit==null) return;
            if(pierce<=1) {
                shot.setPos(hit.point());
                shot.discard();
                ci.cancel();
                return;
            }
            // A multi-tick crossing of one body only spends one penetration.
            if(pixelstrike$passed==null) pixelstrike$passed=new HashSet<>();
            pixelstrike$passed.add(hit.id());
            pierce--;
            pixelstrike$energy*=hit.retention();
        }
    }

    @Inject(method="getDamage",at=@At("RETURN"),cancellable=true,require=0)
    private void pixelstrike$remainingDamage(Vec3 pos,CallbackInfoReturnable<Float> cir) {
        if(pixelstrike$energy<1) cir.setReturnValue(cir.getReturnValueF()*pixelstrike$energy);
    }
}
