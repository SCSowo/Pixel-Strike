package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.MatchSupply;
import io.github.scsowo.pixelstrike.demo.Rooms;
import io.github.scsowo.pixelstrike.demo.RoundDemo;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** TaCZ 1.2 manual unloading credits dummy reserve. Match reserve cannot increase,
 * so reject before it removes the rounds. Normal reloads do not use this packet. */
@Pseudo
@Mixin(targets="com.tacz.guns.network.message.ClientMessagePlayerUnloadGun",remap=false)
abstract class UnloadGunMixin {
    @Inject(method="lambda$handle$0",at=@At("HEAD"),cancellable=true,require=0)
    private static void pixelstrike$unload(NetworkEvent.Context context,@Coerce Object packet,CallbackInfo ci) {
        var p=context.getSender();
        if(p==null || !MatchSupply.tracked(p.getMainHandItem())) return;
        try(var binding=Rooms.bind(p)) {
            if(RoundDemo.participant(p)) ci.cancel();
        }
    }
}
