package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.MatchSupply;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="com.tacz.guns.util.AttachmentDataUtils",remap=false)
abstract class CapacityMixin {
    @Inject(method="getAmmoCountWithAttachment",at=@At("HEAD"),cancellable=true,require=0)
    private static void pixelstrike$capacity(ItemStack s,@Coerce Object data,CallbackInfoReturnable<Integer> cb) {
        int max=MatchSupply.capacity(s);
        if(max>0) cb.setReturnValue(max);
    }
}
