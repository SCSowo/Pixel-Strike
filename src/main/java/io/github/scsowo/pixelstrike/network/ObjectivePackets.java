package io.github.scsowo.pixelstrike.network;

import io.github.scsowo.pixelstrike.client.ObjectiveView;
import io.github.scsowo.pixelstrike.demo.Defuse;
import io.github.scsowo.pixelstrike.demo.Soundtrack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import java.util.Optional;
import java.util.function.Supplier;

public final class ObjectivePackets {
    public static final int RELEASE = 0, PRESS = 1, HOLD = 2;
    public record State(int generation, Vec3 center, int ticks, int owner, int progress, int duration, boolean eligible, boolean defused) {}
    public enum Kind { PHASE, OBJECTIVE, WIN, LOSS, SOLO }
    public enum Team { T, CT, NONE }
    public record Mvp(java.util.UUID id, String name, Component feat,Soundtrack kit,long total) {
        static void write(FriendlyByteBuf buf,Mvp m) {
            buf.writeUUID(m.id); buf.writeUtf(m.name); buf.writeComponent(m.feat); buf.writeByte(m.kit.code);
            buf.writeVarLong(m.total);
        }

        static Mvp read(FriendlyByteBuf buf) {
            var id=buf.readUUID();
            var name=buf.readUtf();
            var feat=buf.readComponent();
            var kit=Soundtrack.decode(buf.readUnsignedByte());
            // Older protocol-15 notices end immediately after the kit.
            return new Mvp(id,name,feat,kit,buf.isReadable()?buf.readVarLong():0);
        }
    }
    public record Notice(Component title, Component detail, int duration, Kind kind, Team team, Mvp mvp, char reason) {
        public Notice(Component title,Component detail,int duration,Kind kind,Team team,Mvp mvp) {
            this(title,detail,duration,kind,team,mvp,'-');
        }
        public Notice(Component title, Component detail, int duration) {
            this(title,detail,duration,Kind.PHASE,Team.NONE,null);
        }
        public void send(ServerPlayer player) {
            PixelStrikeNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this);
        }
    }
    public record Input(int generation, int action) {}

    public static void register() {
        var channel = PixelStrikeNetwork.CHANNEL;
        channel.registerMessage(5, Notice.class, (s,b) -> {
            b.writeComponent(s.title); b.writeComponent(s.detail); b.writeVarInt(s.duration);
            b.writeChar(s.reason);
            b.writeEnum(s.kind); b.writeEnum(s.team);
            b.writeNullable(s.mvp,Mvp::write);
        }, b -> {
            var title=b.readComponent(); var detail=b.readComponent();
            int duration=b.readVarInt(); char reason=b.readChar();
            return new Notice(title,detail,duration,b.readEnum(Kind.class),
                b.readEnum(Team.class),b.readNullable(Mvp::read),reason); },
                (notice,provider) -> {
                    var ctx = provider.get();
                    ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> ObjectiveView.show(notice)));
                    ctx.setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        channel.registerMessage(3, State.class, (s,b) -> {
            b.writeInt(s.generation);
            b.writeDouble(s.center.x); b.writeDouble(s.center.y); b.writeDouble(s.center.z);
            b.writeVarInt(s.ticks); b.writeInt(s.owner); b.writeVarInt(s.progress); b.writeVarInt(s.duration);
            b.writeBoolean(s.eligible); b.writeBoolean(s.defused);
        }, b -> new State(b.readInt(), new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),
                b.readVarInt(),b.readInt(),b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readBoolean()), ObjectivePackets::receive,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        channel.registerMessage(4, Input.class, (s,b) -> {
            b.writeInt(s.generation); b.writeByte(s.action);
        }, b -> new Input(b.readInt(),b.readUnsignedByte()), ObjectivePackets::input,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private static void receive(State state, Supplier<NetworkEvent.Context> provider) {
        var ctx = provider.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ObjectiveView.accept(state)));
        ctx.setPacketHandled(true);
    }

    private static void input(Input input, Supplier<NetworkEvent.Context> provider) {
        var ctx = provider.get();
        var player = ctx.getSender();
        if (player != null) ctx.enqueueWork(() -> io.github.scsowo.pixelstrike.demo.Rooms.run(player,()->Defuse.input(player,input)));
        ctx.setPacketHandled(true);
    }

    public static void send(int generation, int action) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new Input(generation,action));
    }
}
