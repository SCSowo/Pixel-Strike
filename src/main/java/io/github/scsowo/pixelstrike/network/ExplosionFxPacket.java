package io.github.scsowo.pixelstrike.network;

import io.github.scsowo.pixelstrike.client.ClientFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 → 客户端：在某处播放一次爆炸冲击波。
 *
 * @param damageRadius 沿用旧字段名，C4 传入方块破坏半径，用于爆心特效
 * @param visualRadius 冲击波的最大传播半径，与玻璃破碎计时一致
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
