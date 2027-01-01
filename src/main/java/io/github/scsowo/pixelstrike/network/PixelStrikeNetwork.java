package io.github.scsowo.pixelstrike.network;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * 自定义网络通道。目前只有一个「爆炸视觉」包。
 */
public final class PixelStrikeNetwork {

    private static final String VERSION = "16";

    public static final SimpleChannel CHANNEL = NetworkRegistry.ChannelBuilder
            .named(ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID, "main"))
            .networkProtocolVersion(() -> VERSION)
            .clientAcceptedVersions(VERSION::equals)
            .serverAcceptedVersions(VERSION::equals)
            .simpleChannel();

    private PixelStrikeNetwork() {
    }

    public record Pickup(int entity) {}

    public record Impact(int id,float x,float z,float power) {}
    public static void impact(ServerPlayer p,Vec3 direction,double strength) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->p),
                new Impact(p.getId(),(float)direction.x,(float)direction.z,(float)strength));
    }
    public static void register() {
        CHANNEL.registerMessage(14,Impact.class,(m,b)->b.writeVarInt(m.id).writeFloat(m.x).writeFloat(m.z).writeFloat(m.power),
                b->new Impact(b.readVarInt(),b.readFloat(),b.readFloat(),b.readFloat()),(m,s)->{
                    var ctx=s.get();
                    ctx.enqueueWork(()->net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                            ()->()->io.github.scsowo.pixelstrike.client.ClientFx.impact(m)));
                    ctx.setPacketHandled(true);
                },java.util.Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(10,Pickup.class,(m,b)->b.writeVarInt(m.entity),
                b->new Pickup(b.readVarInt()),(m,s)->{
                    var ctx=s.get();
                    var p=ctx.getSender();
                    if (p!=null) ctx.enqueueWork(()->io.github.scsowo.pixelstrike.demo.Rooms.run(p,()->io.github.scsowo.pixelstrike.demo.RoundLoot.pickup(p,m.entity)));
                    ctx.setPacketHandled(true);
                },java.util.Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER));
        ObjectivePackets.register();
        MatchBoard.register();
        ArenaPackets.register();
        CHANNEL.registerMessage(0, ExplosionFxPacket.class,
                ExplosionFxPacket::encode, ExplosionFxPacket::decode, ExplosionFxPacket::handle);
        CHANNEL.registerMessage(2, GlassPacket.class, GlassPacket::encode, GlassPacket::decode,
                GlassPacket::handle, java.util.Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(1, C4DamagePacket.class,
                C4DamagePacket::encode, C4DamagePacket::decode, C4DamagePacket::handle);
    }

    /** 给单个玩家同步「当前站位会被炸掉多少血」。 */
    public static void sendDamage(ServerPlayer player, float damage) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new C4DamagePacket(damage));
    }

    public static void sendGlass(ServerLevel level, java.util.List<net.minecraft.core.BlockPos> positions,
                                 java.util.List<Integer> states) {
        var packet = new GlassPacket(positions, states);
        CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), packet);
    }

    public static void replayGlass(ServerPlayer player, Vec3 pos) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new ExplosionFxPacket(pos.x, pos.y, pos.z, 0, 220, 0));
    }

    public static float visualRadius(ServerLevel level, Vec3 pos) {
        double farthest = 0;
        for (ServerPlayer player : level.players()) {
            farthest = Math.max(farthest, player.distanceToSqr(pos));
        }
        return (float) Math.max(220.0, Math.sqrt(farthest) * 1.5);
    }

    public static void sendExplosion(ServerLevel level, Vec3 pos, float ringRadius) {
        float visualRadius = visualRadius(level, pos);
        int life=io.github.scsowo.pixelstrike.demo.GlassRules.duration(visualRadius);
        var legacy=new ExplosionFxPacket(pos.x,pos.y,pos.z,ringRadius,visualRadius,life);
        var local=new ExplosionFxPacket(pos.x,pos.y,pos.z,ringRadius,visualRadius,life,true);
        for (ServerPlayer player : level.players()) {
            boolean sparks=ArenaPackets.localSparks(player);
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),sparks?local:legacy);
            if(!sparks) {
                // Keep the vanilla flash and spark bursts off the locally rendered beam.
                level.sendParticles(player,ParticleTypes.FLASH,false,
                        pos.x,pos.y+.5,pos.z,12,.6,.6,.6,0);
                level.sendParticles(player,ParticleTypes.GLOW,false,
                        pos.x,pos.y+.5,pos.z,40,1.2,1.2,1.2,.05);
                level.sendParticles(player,ParticleTypes.END_ROD,false,
                        pos.x,pos.y,pos.z,40,1,1,1,.02);
                level.sendParticles(player,ParticleTypes.ELECTRIC_SPARK,false,
                        pos.x,pos.y,pos.z,20,1,1,1,.1);
            }
        }
    }
}
