package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.RoundDemo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.simple.SimpleChannel;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="org.mods.gd656killicon.forge.network.ForgeNetworkTransport",remap=false)
abstract class KillIconMixin {
    @Shadow private static SimpleChannel INSTANCE;
    @Inject(method="sendToPlayer",at=@At("HEAD"),cancellable=true,require=0)
    private static void pixelstrike$checkChannel(Object packet,ServerPlayer player,CallbackInfo ci) {
        if(player==null || player.connection==null || INSTANCE==null) return;
        try(var binding=io.github.scsowo.pixelstrike.demo.Rooms.bind(player)) {
            if(!INSTANCE.isRemotePresent(player.connection.connection)
                || packet!=null && packet.getClass().getName().equals("org.mods.gd656killicon.network.packet.KillIconPacket")
                && RoundDemo.usesKillFeed(player))
                ci.cancel();
        }
    }
}
