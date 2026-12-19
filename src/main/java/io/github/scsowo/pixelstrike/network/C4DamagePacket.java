package io.github.scsowo.pixelstrike.network;

import io.github.scsowo.pixelstrike.client.ClientFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 → 客户端：C4 安放期间同步「当前站位会被炸掉多少血」。
 * 客户端把它画在血条上。
 */
public record C4DamagePacket(float damage) {

    public static void encode(C4DamagePacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.damage);
    }

    public static C4DamagePacket decode(FriendlyByteBuf buf) {
        return new C4DamagePacket(buf.readFloat());
    }

    public static void handle(C4DamagePacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientFx.setPendingDamage(msg.damage)));
        context.setPacketHandled(true);
    }
}
