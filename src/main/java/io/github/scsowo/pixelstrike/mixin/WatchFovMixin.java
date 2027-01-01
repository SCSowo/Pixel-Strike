package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.WatchScope;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;

// TaCZ already samples the camera entity's aim for both projections, but uses the local held item.
@Pseudo
@Mixin(targets="com.tacz.guns.client.event.CameraSetupEvent",remap=false)
abstract class WatchFovMixin {
    @ModifyVariable(method={"applyScopeMagnification","applyGunModelFovModifying"},
            at=@At(value="STORE",ordinal=0),ordinal=0,require=0)
    private static ItemStack pixelstrike$watchItem(ItemStack local) {
        return WatchScope.fovItem(local);
    }
}
