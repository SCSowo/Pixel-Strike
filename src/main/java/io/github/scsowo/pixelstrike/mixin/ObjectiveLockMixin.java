package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.ObjectiveAction;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ServerGamePacketListenerImpl.class,remap=false)
abstract class ObjectiveLockMixin {
    // Vanilla invokes the handler again on the server thread. Never inspect use state on Netty.
    @Inject(method={"handleSetCarriedItem","m_7798_","handleContainerClick","m_5914_",
            "handleSetCreativeModeSlot","m_5964_","handlePickItem","m_7965_"},
            at=@At("HEAD"),cancellable=true,require=4)
    private void pixelstrike$slot(CallbackInfo ci) {
        pixelstrike$reject(ci,true);
    }

    @Inject(method={"handlePlayerAction","m_7502_"},at=@At("HEAD"),cancellable=true,require=1)
    private void pixelstrike$swap(ServerboundPlayerActionPacket packet,CallbackInfo ci) {
        switch(packet.getAction()) {
            case SWAP_ITEM_WITH_OFFHAND,DROP_ITEM,DROP_ALL_ITEMS -> pixelstrike$reject(ci,true);
            case START_DESTROY_BLOCK,STOP_DESTROY_BLOCK -> pixelstrike$reject(ci,false);
            default -> {} // RELEASE_USE_ITEM must always pass.
        }
    }

    private void pixelstrike$reject(CallbackInfo ci,boolean inventory) {
        ServerPlayer p=((ServerGamePacketListenerImpl)(Object)this).player;
        var server=p.getServer();
        if(server==null || !server.isSameThread() || !ObjectiveAction.busy(p)) return;
        ci.cancel();
        if(inventory) {
            p.connection.send(new ClientboundSetCarriedItemPacket(p.getInventory().selected));
            p.containerMenu.sendAllDataToRemote();
        }
    }
}
