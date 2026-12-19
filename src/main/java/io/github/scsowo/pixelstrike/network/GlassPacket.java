package io.github.scsowo.pixelstrike.network;

import io.github.scsowo.pixelstrike.client.GlassFx;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Server-only origin. Empty batch clears the previous round. */
public record GlassPacket(List<BlockPos> positions, List<Integer> states) {
    static void encode(GlassPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.positions.size());
        for (int i=0; i<msg.positions.size(); i++) {
            buf.writeBlockPos(msg.positions.get(i));
            buf.writeVarInt(msg.states.get(i));
        }
    }

    static GlassPacket decode(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > 256) throw new IllegalArgumentException("glass batch");
        List<BlockPos> positions = new ArrayList<>(count);
        List<Integer> states = new ArrayList<>(count);
        for (int i=0; i<count; i++) {
            positions.add(buf.readBlockPos());
            states.add(buf.readVarInt());
        }
        return new GlassPacket(positions, states);
    }

    static void handle(GlassPacket msg, Supplier<NetworkEvent.Context> ctx) {
        var context = ctx.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> GlassFx.receive(msg)));
        context.setPacketHandled(true);
    }
}
