package io.github.scsowo.pixelstrike.network;

import com.mojang.authlib.GameProfile;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.ExplosionEngine;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class ExplosionTrafficGameTest {
    // Forge's PLAYER distributor calls Connection directly, vanilla goes through
    // ServerGamePacketListenerImpl. Capture both at the connection boundary.
    private static final class Capture extends Connection {
        final ServerPlayer player;
        int particles,waves;
        boolean local;
        Capture(ServerPlayer p) {
            super(PacketFlow.SERVERBOUND);
            player=p;
            new ServerGamePacketListenerImpl(p.serverLevel().getServer(),this,p);
        }
        @Override public void send(Packet<?> packet,net.minecraft.network.PacketSendListener listener) {
            send(packet);
        }
        @Override public void send(Packet<?> packet) {
            if(packet instanceof ClientboundLevelParticlesPacket) particles++;
            if(packet instanceof ClientboundCustomPayloadPacket payload
                    && payload.getIdentifier().getNamespace().equals("pixelstrike")) {
                var buf=payload.getData();
                try {
                    if(buf.readVarInt()!=0) return;
                    waves++;
                    local=ExplosionFxPacket.decode(buf).sparks();
                } finally {buf.release();}
            }
        }
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void explosionAudience(GameTestHelper h) throws ReflectiveOperationException {
        var level=h.getLevel();
        var center=Vec3.atCenterOf(h.absolutePos(new BlockPos(3,3,3)));
        var handle=ArenaPackets.class.getDeclaredMethod("handle",ServerPlayer.class,ArenaPackets.Request.class);
        handle.setAccessible(true);
        var clients=new ArrayList<Capture>();
        try {
            // Nine nearby receivers, including a legacy client and a client supporting
            // HUD deltas only. The stubs never join the player list outside this call.
            for(int i=0;i<9;i++) {
                var p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"Probe"+i));
                p.setPos(center);
                clients.add(new Capture(p));
                level.players().add(p);
                if(i>0) handle.invoke(null,p,new ArenaPackets.Request("compact1",i==1?0:1,""));
                h.assertTrue(ArenaPackets.compact(p)==(i>0),"connection capability leaked");
            }
            ExplosionEngine.spawnFlash(level,center);
            PixelStrikeNetwork.sendExplosion(level,center,ExplosionEngine.BREAK_RADIUS);
            int total=0;
            for(int i=0;i<clients.size();i++) {
                var client=clients.get(i);
                h.assertTrue(client.waves==1 && client.local==(i>=2),"wave count or capability "+i);
                h.assertTrue(client.particles==(i<2?4:2),"unexpected particle packets "+i+" count="+client.particles);
                total+=client.waves+client.particles;
            }
            PixelStrike.LOGGER.info("C4 effects 9 receivers, 7 local and 2 legacy, total packets={}",total);
        } finally {
            for(var client:clients) {
                level.players().remove(client.player);
                ArenaPackets.forget(client.player);
            }
        }
        h.succeed();
    }
}
