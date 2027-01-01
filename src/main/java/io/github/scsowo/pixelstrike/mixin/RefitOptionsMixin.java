package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.Rooms;
import io.github.scsowo.pixelstrike.demo.RoundDemo;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** TaCZ 1.2 routes these refits through separate server handlers. Absent on 1.1.x. */
@Pseudo
@Mixin(targets={"com.tacz.guns.network.message.ClientMessageSetSlotAdapter",
        "com.tacz.guns.network.message.ClientMessageSetAttachmentVariant"},remap=false)
abstract class RefitOptionsMixin {
    @Inject(method="handleServer",at=@At("HEAD"),cancellable=true,require=0)
    private static void pixelstrike$refitOption(@Coerce Object message,ServerPlayer player,CallbackInfo ci) {
        if(player==null) return;
        try(var binding=Rooms.bind(player)) {
            if(RoundDemo.participant(player)) ci.cancel();
        }
    }
}
