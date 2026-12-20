package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.TeamStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=ServerGamePacketListenerImpl.class,remap=false)
abstract class StackSupportMixin {
    // Stationary movement packets have zero Y delta. Vanilla's block-only support
    // probe cannot see a player platform, so verify the contact on the server.
    @Inject(method={"noBlocksAround","m_9793_"},at=@At("RETURN"),cancellable=true,require=1)
    private void pixelstrike$supported(Entity entity,CallbackInfoReturnable<Boolean> ci) {
        if(ci.getReturnValueZ() && entity instanceof ServerPlayer p && TeamStack.onHead(p))
            ci.setReturnValue(false);
    }
}
