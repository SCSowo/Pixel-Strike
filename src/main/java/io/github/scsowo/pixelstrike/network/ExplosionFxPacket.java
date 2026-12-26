package io.github.scsowo.pixelstrike.network;

import io.github.scsowo.pixelstrike.client.ClientFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 → 客户端：在某处播放一次扩散球壳。
 *
 * @param damageRadius 伤害半径，用于贴地环带
 * @param visualRadius 视觉球壳半径，可以远大于伤害半径
 */
public record ExplosionFxPacket(double x, double y, double z,
                                float damageRadius, float visualRadius, int lifeTicks, boolean sparks) {
    public ExplosionFxPacket(double x,double y,double z,float damageRadius,float visualRadius,int lifeTicks) {
        this(x,y,z,damageRadius,visualRadius,lifeTicks,false);
    }

    public static void encode(ExplosionFxPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(msg.damageRadius);
        buf.writeFloat(msg.visualRadius);
        buf.writeVarInt(msg.lifeTicks);
        if(msg.sparks) buf.writeBoolean(true);
    }

    public static ExplosionFxPacket decode(FriendlyByteBuf buf) {
        return new ExplosionFxPacket(
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat(), buf.readFloat(), buf.readVarInt(),buf.isReadable() && buf.readBoolean());
    }

    public static void handle(ExplosionFxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientFx.add(
                        msg.x, msg.y, msg.z, msg.damageRadius, msg.visualRadius, msg.lifeTicks, msg.sparks)));
        context.setPacketHandled(true);
    }
}
