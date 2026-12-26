package io.github.scsowo.pixelstrike.network;

import io.github.scsowo.pixelstrike.client.MatchView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import java.util.*;
import static io.github.scsowo.pixelstrike.demo.RoundClock.MAX_ROUNDS;

public record MatchBoard(int ct,int t,int seconds,boolean result,boolean planted,boolean solo,String history,List<Row> rows,
                         int surrenderedBy,boolean switched) {
    public MatchBoard(int ct,int t,int seconds,boolean result,boolean planted,boolean solo,String history,List<Row> rows) {
        this(ct,t,seconds,result,planted,solo,history,rows,0,false);
    }
    public record Row(UUID id,String name,boolean attacker,boolean alive,int kills,int deaths,int assists,
                      int damage,int awards) {}
    public static final MatchBoard EMPTY=new MatchBoard(0,0,0,false,false,false,"",List.of());

    public void send(ServerPlayer p) {
        PixelStrikeNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),this);
    }

    void write(FriendlyByteBuf b) {
        b.writeVarInt(ct); b.writeVarInt(t); b.writeVarInt(seconds);
        b.writeBoolean(result); b.writeBoolean(planted); b.writeBoolean(solo); b.writeUtf(history,MAX_ROUNDS);
        b.writeCollection(rows,(buf,r) -> {
            buf.writeUUID(r.id); buf.writeUtf(r.name); buf.writeBoolean(r.attacker); buf.writeBoolean(r.alive);
            buf.writeVarInt(r.kills); buf.writeVarInt(r.deaths); buf.writeVarInt(r.assists);
            buf.writeVarInt(r.damage); buf.writeVarInt(r.awards);
        });
        if(surrenderedBy!=0) {
            b.writeByte(surrenderedBy);
            b.writeBoolean(switched);
        }
    }

    static MatchBoard read(FriendlyByteBuf b) {
        return new MatchBoard(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readBoolean(),b.readBoolean(),
                b.readUtf(MAX_ROUNDS),b.readList(buf -> new Row(buf.readUUID(),buf.readUtf(),buf.readBoolean(),
                buf.readBoolean(),buf.readVarInt(),buf.readVarInt(),buf.readVarInt(),buf.readVarInt(),buf.readVarInt())),
                b.isReadable()?b.readUnsignedByte():0,b.isReadable() && b.readBoolean());
    }

    public static void register() {
        PixelStrikeNetwork.CHANNEL.registerMessage(6,MatchBoard.class,MatchBoard::write,MatchBoard::read,
                (board,provider) -> {
                    var ctx=provider.get();
                    ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> MatchView.accept(board)));
                    ctx.setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
}
