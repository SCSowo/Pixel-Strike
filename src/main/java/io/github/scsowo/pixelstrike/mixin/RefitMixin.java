package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.RoundDemo;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Check on the queued server task, where the roster and inventory are safe to read.
@Pseudo
@Mixin(targets={"com.tacz.guns.network.message.ClientMessageRefitGun",
        "com.tacz.guns.network.message.ClientMessageInstallVirtualAttachment",
        "com.tacz.guns.network.message.ClientMessageUnloadAttachment"},remap=false)
abstract class RefitMixin {
    @Inject(method="lambda$handle$0",at=@At("HEAD"),cancellable=true,require=0)
    private static void pixelstrike$refit(NetworkEvent.Context context,@Coerce Object message,CallbackInfo ci) {
        var player=context.getSender();
        if(player!=null) try(var binding=io.github.scsowo.pixelstrike.demo.Rooms.bind(player)) {
            if(RoundDemo.participant(player)) ci.cancel();
        }
    }
}
