package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class MovementGameTest {
    private static java.lang.reflect.Field field(String name) throws ReflectiveOperationException {
        var f=RoundDemo.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static final class Capture extends Connection {
        int token;
        Capture() {super(PacketFlow.SERVERBOUND);}
        @Override public void send(Packet<?> packet) {
            if(packet instanceof ClientboundCustomPayloadPacket payload
                    && payload.getIdentifier().getNamespace().equals("pixelstrike")) {
                var buf=payload.getData();
                try {
                    if(buf.readVarInt()!=9) return;
                    var tag=buf.readNbt();
                    if("movement".equals(tag.getString("overlay"))) token=tag.getInt("token");
                } finally {buf.release();}
            }
        }
    }

    @GameTest(template="rollback",timeoutTicks=60)
    @SuppressWarnings("unchecked")
    public static void matchMovement(GameTestHelper h) throws ReflectiveOperationException {
        var level=h.getLevel();
        var p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"Movement"));
        var connection=new Capture();
        new ServerGamePacketListenerImpl(level.getServer(),connection,p);
        var pos=h.absolutePos(new BlockPos(3,3,3));
        level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
        p.setPos(Vec3.atBottomCenterOf(pos));
        var previous=new LinkedHashMap<java.lang.reflect.Field,Object>();
        for(String name:List.of("level","clock","arena","solo","pause")) {
            var f=field(name);
            previous.put(f,f.get(null));
        }
        var spawns=(Map<UUID,SpawnPoints.Spawn>)field("spawns").get(null);
        var out=(Set<UUID>)field("out").get(null);
        var handle=ArenaPackets.class.getDeclaredMethod("handle",net.minecraft.server.level.ServerPlayer.class,ArenaPackets.Request.class);
        handle.setAccessible(true);
        try {
            var clock=new RoundClock();
            var area=new CompoundTag();
            field("level").set(null,level);
            field("clock").set(null,clock);
            field("arena").set(null,area);
            field("solo").set(null,true);
            field("pause").set(null,new MatchPause());
            clock.phase=RoundClock.Phase.LIVE;
            handle.invoke(null,p,new ArenaPackets.Request("compact1",15,""));
            h.assertFalse(MatchMovement.eligible(p),"bystander");
            spawns.put(p.getUUID(),new SpawnPoints.Spawn(p.position(),0,0));
            h.assertTrue(MatchMovement.eligible(p),"solo on a map without bounds");
            area.putIntArray("bounds",Arena.zone(pos.offset(5,-2,5),pos.offset(8,2,8)));
            h.assertFalse(MatchMovement.eligible(p),"outside area");
            area.putIntArray("bounds",Arena.zone(pos.offset(-3,-2,-3),pos.offset(3,2,3)));
            out.add(p.getUUID());
            h.assertFalse(MatchMovement.eligible(p),"dead player");
            out.remove(p.getUUID());
            clock.phase=RoundClock.Phase.READY;
            h.assertFalse(MatchMovement.eligible(p),"frozen player");
            clock.phase=RoundClock.Phase.RESULT;
            clock.remaining=40;
            h.assertTrue(MatchMovement.eligible(p),"ordinary result");
            field("solo").set(null,false);
            clock.tScore=12;
            h.assertFalse(MatchMovement.eligible(p),"side change");
            clock.tScore=13;
            h.assertFalse(MatchMovement.eligible(p),"match end");
            clock.tScore=0;
            clock.phase=RoundClock.Phase.PLANTED;
            handle.invoke(null,p,new ArenaPackets.Request("compact1",7,""));
            h.assertFalse(MatchMovement.eligible(p),"legacy client");
            handle.invoke(null,p,new ArenaPackets.Request("compact1",15,""));
            h.assertTrue(MatchMovement.eligible(p),"live participant");
            var knife=new ItemStack(Items.STICK);
            knife.getOrCreateTag().putBoolean("pixelstrike:knife",true);
            p.getInventory().setItem(0,knife);
            h.assertTrue(MatchMovement.limit(p)==MovementRules.KNIFE,"custom knife speed");
            p.setShiftKeyDown(true);
            h.assertTrue(MatchMovement.limit(p)==MovementRules.WALK,"walk speed");
            p.setShiftKeyDown(false);
            MatchMovement.begin(p);
            int token=connection.token;
            h.assertTrue(token>0,"movement session not sent");
            MatchMovement.keys(p,new ArenaPackets.MotionKeys(token,1,MovementGuard.MOVING));
            var before=p.position();
            var packet=new ServerboundMovePlayerPacket.Pos(before.x+.25,before.y,before.z,true);
            h.assertFalse(MatchMovement.reject(p,packet),"normal move");
            p.setPos(before.add(.25,0,0));
            MatchMovement.moved(p);
            h.assertTrue(MatchMovement.displacement(p,Vec3.ZERO).x==.25,"throw velocity");
            p.setShiftKeyDown(true);
            h.assertFalse(MatchMovement.quietForBots(p),"still sliding");
            p.setPos(before);
            p.setShiftKeyDown(false);
            var up=new ServerboundMovePlayerPacket.Pos(before.x,before.y+.42,before.z,false);
            MatchMovement.keys(p,new ArenaPackets.MotionKeys(token,2,MovementGuard.JUMP));
            h.assertFalse(MatchMovement.reject(p,up),"jump with press");
            h.assertTrue(MatchMovement.reject(p,up),"jump without release");
            h.assertTrue(connection.token!=token,"correction must expire old inputs");
            MatchMovement.keys(p,new ArenaPackets.MotionKeys(connection.token,1,MovementGuard.MOVING));
            var fast=new ServerboundMovePlayerPacket.Pos(before.x+.9,before.y,before.z,true);
            h.assertTrue(MatchMovement.reject(p,fast),"overspeed");
            p.connection.send(new ClientboundSetEntityMotionPacket(p.getId(),new Vec3(.9,.2,0)));
            MatchMovement.keys(p,new ArenaPackets.MotionKeys(connection.token,1,MovementGuard.MOVING));
            h.assertFalse(MatchMovement.reject(p,fast),"explosion");
        } finally {
            MatchMovement.disconnect(p);
            ArenaPackets.forget(p);
            spawns.remove(p.getUUID());
            out.remove(p.getUUID());
            for(var entry:previous.entrySet()) entry.getKey().set(null,entry.getValue());
        }
        h.succeed();
    }
}
