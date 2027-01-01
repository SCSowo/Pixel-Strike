package io.github.scsowo.pixelstrike.network;

import io.github.scsowo.pixelstrike.client.MatchView;
import io.github.scsowo.pixelstrike.demo.RoundClock;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import java.util.*;
import static io.github.scsowo.pixelstrike.demo.RoundClock.MAX_ROUNDS;

public record MatchBoard(int ct,int t,int seconds,boolean result,boolean planted,boolean solo,String history,List<Row> rows,
                         int surrenderedBy,boolean switched,boolean overtime) {
    public static final Comparator<Row> FFA_ORDER=Comparator.comparingInt(Row::kills).reversed()
            .thenComparingInt(Row::deaths).thenComparing(Comparator.comparingInt(Row::damage).reversed());
    /** Shared places use exactly the same tiebreaks as the server's standings. */
    public int ffaRank(Row player) {
        int rank=1;
        for(var row:rows) if(FFA_ORDER.compare(row,player)<0) rank++;
        return rank;
    }
    private static final int LEGACY_ROUNDS=25;
    public MatchBoard(int ct,int t,int seconds,boolean result,boolean planted,boolean solo,String history,List<Row> rows,
                      int surrenderedBy,boolean switched) {
        this(ct,t,seconds,result,planted,solo,history,rows,surrenderedBy,switched,!solo && RoundClock.overtime(t,ct));
    }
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
        b.writeBoolean(result); b.writeBoolean(planted); b.writeBoolean(solo);
        int prefix=Math.min(LEGACY_ROUNDS,history.length());
        b.writeUtf(history.substring(0,prefix),LEGACY_ROUNDS);
        b.writeCollection(rows,(buf,r) -> {
            buf.writeUUID(r.id); buf.writeUtf(r.name); buf.writeBoolean(r.attacker); buf.writeBoolean(r.alive);
            buf.writeVarInt(r.kills); buf.writeVarInt(r.deaths); buf.writeVarInt(r.assists);
            buf.writeVarInt(r.damage); buf.writeVarInt(r.awards);
        });
        // Old decoders read at most 25 characters before the roster. The optional
        // suffix (even when empty at 12-12) distinguishes overtime from a legacy decider.
        boolean extended=overtime || history.length()>prefix;
        if(surrenderedBy!=0 || extended) {
            b.writeByte(surrenderedBy);
            b.writeBoolean(switched);
            if(extended) b.writeUtf(history.substring(prefix),MAX_ROUNDS-LEGACY_ROUNDS);
        }
    }

    static MatchBoard read(FriendlyByteBuf b) {
        int ct=b.readVarInt(),t=b.readVarInt(),seconds=b.readVarInt();
        boolean result=b.readBoolean(),planted=b.readBoolean(),solo=b.readBoolean();
        String history=b.readUtf(LEGACY_ROUNDS);
        var rows=b.readList(buf -> new Row(buf.readUUID(),buf.readUtf(),buf.readBoolean(),
                buf.readBoolean(),buf.readVarInt(),buf.readVarInt(),buf.readVarInt(),buf.readVarInt(),buf.readVarInt()));
        int surrenderedBy=b.isReadable()?b.readUnsignedByte():0;
        boolean switched=b.isReadable() && b.readBoolean();
        boolean extended=b.isReadable();
        if(extended) history+=b.readUtf(MAX_ROUNDS-LEGACY_ROUNDS);
        return new MatchBoard(ct,t,seconds,result,planted,solo,history,rows,surrenderedBy,switched,extended && !solo);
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
