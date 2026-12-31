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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class MovementGameTest {
    private static java.lang.reflect.Field field(String name) throws ReflectiveOperationException {
        var f=RoundDemo.State.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static final class Capture extends Connection {
        int token,syncs;
        boolean airStrafe;
        CompoundTag menu;
        Capture() {super(PacketFlow.SERVERBOUND);}
        @Override public void send(Packet<?> packet) {
            if(packet instanceof ClientboundCustomPayloadPacket payload
                    && payload.getIdentifier().getNamespace().equals("pixelstrike")) {
                var buf=payload.getData();
                try {
                    int id=buf.readVarInt();
                    if(id==8) menu=buf.readNbt();
                    if(id==9) {
                        var tag=buf.readNbt();
                        if("movement".equals(tag.getString("overlay"))) {
                            token=tag.getInt("token");
                            airStrafe=tag.getBoolean("airStrafe");
                            syncs++;
                        }
                    }
                } finally {buf.release();}
            }
        }
    }

    private static void personalMovement(GameTestHelper h,java.lang.reflect.Method handle,
                                         FakePlayer p,Capture connection,FakePlayer legacy,Capture peer)
            throws ReflectiveOperationException {
        int peerToken=peer.token;
        handle.invoke(null,p,new ArenaPackets.Request("compact1",31,""));
        h.assertTrue(MatchMovement.eligible(p),"current client should default to enabled");
        MatchMovement.begin(p);
        int initial=connection.token;
        h.assertTrue(initial>0 && connection.airStrafe,"current movement negotiation");
        var rules=MovementRules.CURRENT;
        double empty=MatchMovement.limit(p,rules);
        h.assertTrue(Math.abs(empty*20-7.26)<1e-8,"empty hand speed");
        p.getInventory().setItem(0,new ItemStack(Items.IRON_SWORD));
        h.assertTrue(MatchMovement.limit(p,rules)==empty,"knife and empty hand should match");
        p.getInventory().setItem(0,new ItemStack(Items.STICK));
        h.assertTrue(MatchMovement.limit(p,rules)==rules.run,"other held items should use run speed");
        p.getInventory().setItem(0,ItemStack.EMPTY);

        handle.invoke(null,p,new ArenaPackets.Request("csMovement",0,"false"));
        h.assertTrue(MatchMovement.eligible(p) && connection.syncs==1 && connection.menu==null,"invalid preference");
        // Even a slot naming another actor can only change the sender's settings.
        handle.invoke(null,p,new ArenaPackets.Request("csMovement",legacy.getId(),"0"));
        h.assertTrue(connection.syncs==2 && connection.token==0 && !MatchMovement.eligible(p),"stop movement");
        h.assertTrue(connection.menu!=null && connection.menu.contains("csMovement")
                && !connection.menu.getBoolean("csMovement"),"disabled menu state");
        h.assertTrue(MatchMovement.eligible(legacy) && peer.token==peerToken && peer.syncs==1,"disabled peer");
        // Forge transfers only this part of player data on respawn.
        var respawn=new FakePlayer(p.serverLevel(),p.getGameProfile());
        var saved=p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        respawn.getPersistentData().put(Player.PERSISTED_NBT_TAG,saved.copy());
        h.assertFalse(MatchMovement.enabled(respawn),"lost preference on respawn");
        handle.invoke(null,p,new ArenaPackets.Request("csMovement",0,"1"));
        h.assertTrue(connection.syncs==3 && connection.token>0 && connection.token!=initial
                && connection.airStrafe && MatchMovement.eligible(p),"restart movement with fresh token");
        h.assertTrue(connection.menu.getBoolean("csMovement"),"enabled menu state");
        handle.invoke(null,p,new ArenaPackets.Request("csMovement",0,"1"));
        h.assertTrue(connection.syncs==3,"duplicate preference restarted movement");
        h.assertTrue(peer.token==peerToken && peer.syncs==1 && !peer.airStrafe && peer.menu==null,"updated peer");

        MatchMovement.keys(p,new ArenaPackets.MotionKeys(initial,1,MovementGuard.MOVING));
        h.assertFalse(MatchMovement.reject(p,new ServerboundMovePlayerPacket.Pos(p.getX()+.9,p.getY(),p.getZ(),true)),
                "stale input armed the new session");
        MatchMovement.keys(p,new ArenaPackets.MotionKeys(connection.token,1,MovementGuard.MOVING));
        h.assertFalse(MatchMovement.reject(p,new ServerboundMovePlayerPacket.Pos(p.getX()+empty,p.getY(),p.getZ(),true)),
                "server rejected current empty hand speed");
    }

    @GameTest(template="rollback",timeoutTicks=40)
    public static void worldRifleSpray(GameTestHelper h) {
        var level=h.getLevel();
        var p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"Practice"));
        var other=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"Practice2"));
        // Capture exact aim before Projectile adds random spread.
        class Shot extends net.minecraft.world.entity.projectile.Snowball {
            float pitch,yaw;
            Shot(net.minecraft.server.level.ServerLevel world) {super(world,p);}
            @Override public void shootFromRotation(net.minecraft.world.entity.Entity shooter,float pitch,float yaw,
                                                     float roll,float speed,float spread) {
                this.pitch=pitch;
                this.yaw=yaw;
            }
        }
        var shot=new Shot(level);
        try {
            h.assertFalse(RoundDemo.participant(p),"practice must not require a match");
            for(String id:List.of(CompetitiveGuns.AK,CompetitiveGuns.M4,CompetitiveGuns.M4A4)) {
                var gun=new ItemStack(Items.STICK);
                gun.getOrCreateTag().putString("GunId",id);
                p.getInventory().setItem(0,gun);
                other.getInventory().setItem(0,gun.copy());
                var path=CompetitiveGuns.get(id).rules().spray();
                for(int i=0;i<path.size();i++) {
                    h.assertTrue(MatchMovement.shoot(p,gun,shot,20,0,2,3),id+" outside match");
                    var offset=path.get(i);
                    h.assertTrue(shot.pitch==2-offset.up() && shot.yaw==3+offset.right(),id+" shot "+(i+1));
                    if(i==3) {
                        MatchMovement.shoot(other,other.getMainHandItem(),shot,20,0,2,3);
                        h.assertTrue(shot.pitch==2 && shot.yaw==3,"shared player spray");
                    }
                    MatchMovement.tick(level.getServer());
                }
                p.getInventory().setItem(0,ItemStack.EMPTY);
                MatchMovement.tick(level.getServer());
                p.getInventory().setItem(0,gun);
                MatchMovement.shoot(p,gun,shot,20,0,2,3);
                h.assertTrue(shot.pitch==2 && shot.yaw==3,"holstered burst was retained");
            }
            for(String id:List.of("tacz:ak47","tacz:m4a1","cs2_wt:ak47","tacz:m4a4","cs2_wt:m4a4")) {
                var gun=new ItemStack(Items.STICK);
                gun.getOrCreateTag().putString("GunId",id);
                h.assertFalse(MatchMovement.shoot(p,gun,shot,20,0,0,0),"unexpected takeover "+id);
            }
        } finally {
            MatchMovement.disconnect(p);
            MatchMovement.disconnect(other);
        }
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    @SuppressWarnings("unchecked")
    public static void matchMovement(GameTestHelper h) throws ReflectiveOperationException {
        var level=h.getLevel();
        var p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"Movement"));
        var connection=new Capture();
        new ServerGamePacketListenerImpl(level.getServer(),connection,p);
        var current=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"Current"));
        var currentConnection=new Capture();
        new ServerGamePacketListenerImpl(level.getServer(),currentConnection,current);
        var pos=h.absolutePos(new BlockPos(3,3,3));
        level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
        p.setPos(Vec3.atBottomCenterOf(pos));
        current.setPos(p.position());
        var previous=new LinkedHashMap<java.lang.reflect.Field,Object>();
        for(String name:List.of("level","clock","arena","solo","pause")) {
            var f=field(name);
            previous.put(f,f.get(RoundDemo.state()));
        }
        var spawns=(Map<UUID,SpawnPoints.Spawn>)field("spawns").get(RoundDemo.state());
        var out=(Set<UUID>)field("out").get(RoundDemo.state());
        var handle=ArenaPackets.class.getDeclaredMethod("handle",net.minecraft.server.level.ServerPlayer.class,ArenaPackets.Request.class);
        handle.setAccessible(true);
        try {
            var clock=new RoundClock();
            var area=new CompoundTag();
            field("level").set(RoundDemo.state(),level);
            field("clock").set(RoundDemo.state(),clock);
            field("arena").set(RoundDemo.state(),area);
            field("solo").set(RoundDemo.state(),true);
            field("pause").set(RoundDemo.state(),new MatchPause());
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
            field("solo").set(RoundDemo.state(),false);
            clock.tScore=12;
            h.assertFalse(MatchMovement.eligible(p),"side change");
            clock.tScore=13;
            h.assertFalse(MatchMovement.eligible(p),"match end");
            clock.tScore=0;
            clock.phase=RoundClock.Phase.PLANTED;
            handle.invoke(null,p,new ArenaPackets.Request("compact1",7,""));
            h.assertFalse(MatchMovement.eligible(p),"legacy client");
            handle.invoke(null,p,new ArenaPackets.Request("csMovement",0,"0"));
            h.assertTrue(MatchMovement.enabled(p) && connection.menu==null,"unnegotiated preference");
            handle.invoke(null,p,new ArenaPackets.Request("compact1",15,""));
            h.assertTrue(MatchMovement.eligible(p),"live participant");
            var rules=MovementRules.LEGACY;
            h.assertTrue(MatchMovement.limit(p,rules)==rules.run,"legacy empty hand speed");
            var knife=new ItemStack(Items.STICK);
            knife.getOrCreateTag().putBoolean("pixelstrike:knife",true);
            p.getInventory().setItem(0,knife);
            h.assertTrue(MatchMovement.limit(p,rules)==rules.knife,"custom knife speed");
            p.setShiftKeyDown(true);
            h.assertTrue(MatchMovement.limit(p,rules)==rules.walk,"walk speed");
            p.setShiftKeyDown(false);
            MatchMovement.begin(p);
            int token=connection.token;
            h.assertTrue(token>0 && !connection.airStrafe,"legacy movement session");
            spawns.put(current.getUUID(),new SpawnPoints.Spawn(current.position(),0,0));
            personalMovement(h,handle,current,currentConnection,p,connection);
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
            MatchMovement.disconnect(current);
            ArenaPackets.forget(current);
            spawns.remove(current.getUUID());
            out.remove(p.getUUID());
            for(var entry:previous.entrySet()) entry.getKey().set(RoundDemo.state(),entry.getValue());
        }
        h.succeed();
    }
}
