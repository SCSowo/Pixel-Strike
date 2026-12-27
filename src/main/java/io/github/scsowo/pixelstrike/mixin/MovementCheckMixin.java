package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.MatchMovement;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ServerGamePacketListenerImpl.class,remap=false)
abstract class MovementCheckMixin {
    @Inject(method={"send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V",
            "m_243119_(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V"},
            at=@At("HEAD"),require=1)
    private void pixelstrike$impulse(Packet<?> packet,PacketSendListener listener,CallbackInfo ci) {
        if(!(packet instanceof ClientboundSetEntityMotionPacket velocity)) return;
        var p=((ServerGamePacketListenerImpl)(Object)this).player;
        if(velocity.getId()==p.getId() && p.serverLevel().getServer().isSameThread())
            MatchMovement.impulse(p,velocity);
    }

    @Inject(method={"handleMovePlayer","m_7185_"},at=@At("HEAD"),cancellable=true,require=1)
    private void pixelstrike$limit(ServerboundMovePlayerPacket packet,CallbackInfo ci) {
        var p=((ServerGamePacketListenerImpl)(Object)this).player;
        if(p.serverLevel().getServer().isSameThread() && MatchMovement.reject(p,packet)) ci.cancel();
    }

    @Inject(method={"handleMovePlayer","m_7185_"},at=@At("RETURN"),require=1)
    private void pixelstrike$accepted(ServerboundMovePlayerPacket packet,CallbackInfo ci) {
        MatchMovement.moved(((ServerGamePacketListenerImpl)(Object)this).player);
    }

    @Inject(method={"teleport(DDDFFLjava/util/Set;)V","m_9780_(DDDFFLjava/util/Set;)V"},
            at=@At("RETURN"),require=1)
    private void pixelstrike$teleport(CallbackInfo ci) {
        MatchMovement.teleport(((ServerGamePacketListenerImpl)(Object)this).player);
    }
}
