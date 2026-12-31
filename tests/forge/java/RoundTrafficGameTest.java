package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.github.scsowo.pixelstrike.network.RadarFrames;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class RoundTrafficGameTest {
    private static final class Capture extends Connection {
        final ServerPlayer player;
        CompoundTag map;
        final List<CompoundTag> reference=new ArrayList<>();
        boolean record,compare;
        int radar,boards,store,corrections,bytes,atTick,peak,patches;
        Capture(ServerPlayer p) {
            super(PacketFlow.SERVERBOUND);
            player=p;
            new ServerGamePacketListenerImpl(p.serverLevel().getServer(),this,p);
        }
        @Override public void send(Packet<?> packet) {
            if(!(packet instanceof ClientboundCustomPayloadPacket payload)
                    || !payload.getIdentifier().getNamespace().equals("pixelstrike")) return;
            var buf=payload.getData();
            try {
                bytes+=buf.readableBytes();
                peak=Math.max(peak,++atTick);
                switch(buf.readVarInt()) {
                    case 6 -> boards++;
                    case 9 -> {
                        var tag=buf.readNbt();
                        if(tag.contains("overlay") || tag.getBoolean("broadcast"))
                            throw new AssertionError("unexpected participant overlay");
                        if(tag.contains("base")) patches++;
                        map=RadarFrames.restore(map,tag);
                        if(map==null || map.getBoolean("attack")!=RoundDemo.attacker(player)
                                || map.getIntArray("bounds").length!=6 || map.getList("dots",11).isEmpty())
                            throw new AssertionError("missing or wrong-team radar");
                        if(HudClock.read(map)!=null) corrections++;
                        if(record) reference.add(map);
                        if(compare) {
                            var restored=map.copy();
                            restored.remove("frame");
                            restored.remove("clock");
                            if(!restored.equals(reference.get(radar))) throw new AssertionError("radar divergence at "+radar);
                        }
                        radar++;
                    }
                    case 11 -> {
                        var tag=buf.readNbt();
                        var cash=tag.getCompound("board").getCompound("cash");
                        for(String id:cash.getAllKeys()) if(!RoundDemo.team(player).equals(
                                teams().get(UUID.fromString(id))?"T":"CT")) throw new AssertionError("enemy cash");
                        store++;
                    }
                    default -> throw new AssertionError("unexpected channel message");
                }
            } finally {buf.release();}
        }
        void reset() {map=null;radar=boards=store=corrections=bytes=atTick=peak=patches=0;}
    }

    private static java.lang.reflect.Field field(Class<?> type,String name) throws ReflectiveOperationException {
        var f=(type==Shop.class?Shop.State.class:RoundDemo.State.class).getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID,Boolean> teams() {
        try {return (Map<UUID,Boolean>)field(RoundDemo.class,"teams").get(RoundDemo.state());}
        catch(ReflectiveOperationException e) {throw new AssertionError(e);}
    }

    private static java.lang.reflect.Method method(String name) throws ReflectiveOperationException {
        var m=RoundDemo.class.getDeclaredMethod(name);
        m.setAccessible(true);
        return m;
    }

    // Run only the three regular competitive HUD paths. The fake recipients and clock
    // live for one synchronous call on the isolated test server, never across a tick.
    @GameTest(template="rollback",timeoutTicks=60)
    @SuppressWarnings("unchecked")
    public static void hudVolume(GameTestHelper h) throws ReflectiveOperationException {
        var level=h.getLevel();
        var data=level.getServer().getWorldData().overworldData();
        long saved=data.getGameTime();
        var demo=RoundDemo.class;
        var prev=new LinkedHashMap<java.lang.reflect.Field,Object>();
        for(String key:List.of("level","clock","stats","pause","solo","arena","changed","bar")) {
            var f=field(demo,key);
            prev.put(f,f.get(RoundDemo.state()));
        }
        var spawns=(Map<UUID,SpawnPoints.Spawn>)field(demo,"spawns").get(RoundDemo.state());
        var names=(Map<UUID,String>)field(demo,"names").get(RoundDemo.state());
        var accounts=(Map<UUID,Wallet>)field(Shop.class,"accounts").get(Shop.state());
        var armor=(Map<UUID,?>)field(Shop.class,"armor").get(Shop.state());
        var handle=ArenaPackets.class.getDeclaredMethod("handle",ServerPlayer.class,ArenaPackets.Request.class);
        handle.setAccessible(true);
        var board=method("syncBoard");
        var radar=method("syncRadar");
        var paused=method("pauseTick");
        var clients=new ArrayList<Capture>();
        var clock=new RoundClock();
        var pause=new MatchPause();
        try {
            field(demo,"level").set(RoundDemo.state(),level);
            field(demo,"clock").set(RoundDemo.state(),clock);
            field(demo,"stats").set(RoundDemo.state(),new MatchStats());
            field(demo,"pause").set(RoundDemo.state(),pause);
            field(demo,"solo").set(RoundDemo.state(),false);
            field(demo,"bar").set(RoundDemo.state(),null);
            var map=new CompoundTag();
            map.putString("name","Probe");
            for(String zone:List.of("bounds","a","b","ct","t"))
                map.putIntArray(zone,new int[]{0,1,1,2,0,1});
            field(demo,"arena").set(RoundDemo.state(),map);
            for(int i=0;i<9;i++) {
                var id=UUID.randomUUID();
                var p=new FakePlayer(level,new GameProfile(id,"Probe"+i));
                p.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(2+i%3,3,2+i/3))));
                clients.add(new Capture(p));
                level.players().add(p);
                names.put(id,"Probe"+i);
                spawns.put(id,new SpawnPoints.Spawn(p.position(),0,0));
                teams().put(id,i<4);
                accounts.put(id,new Wallet());
            }
            int baseline=0;
            for(String mode:List.of("legacy","compact","delta","legacyMoving","moving","pause")) {
                boolean delta=mode.equals("delta") || mode.equals("moving") || mode.equals("pause");
                boolean moving=mode.equals("moving") || mode.equals("legacyMoving");
                boolean freeze=mode.equals("pause"),compact=!mode.startsWith("legacy");
                clock.phase=freeze?RoundClock.Phase.READY:RoundClock.Phase.LIVE;
                if(freeze) pause.disconnect(UUID.randomUUID(),true,false,clock.phase);
                field(demo,"changed").set(RoundDemo.state(),true);
                for(var c:clients) {
                    TeamRadar.forget(c.player);
                    ArenaPackets.forget(c.player);
                    boolean utility=delta && moving && teams().get(c.player.getUUID());
                    if(compact) handle.invoke(null,c.player,new ArenaPackets.Request("compact1",utility?7:delta?3:1,""));
                    h.assertTrue(ArenaPackets.utilityDeltas(c.player)==utility,"utility capability leaked");
                    Shop.forget(c.player);
                    c.reset();
                    c.record=!compact;
                    c.compare=compact && !freeze;
                    if(c.record) c.reference.clear();
                }
                for(int i=0;i<200;i++) {
                    data.setGameTime(2000+i);
                    for(var c:clients) {
                        c.atTick=0;
                        if(moving) c.player.setPos(spawns.get(c.player.getUUID()).pos().add(i%8*.1,0,0));
                    }
                    clock.remaining=freeze?300:1600-i;
                    if(freeze) paused.invoke(null);
                    else {
                        if(i%10==0) Shop.syncAll(level);
                        board.invoke(null);
                        if(i%4==0) radar.invoke(null);
                    }
                }
                int total=0,bytes=0;
                for(var c:clients) {
                    total+=c.radar+c.boards+c.store;
                    bytes+=c.bytes;
                    h.assertTrue(c.patches==(delta?40:0),"radar patches "+mode+" "+c.patches);
                    h.assertTrue(c.radar==50 && c.corrections==(compact?25:0),"bad radar clock "+mode);
                    h.assertTrue(c.peak<=3 && c.boards==(freeze?6:10),"score spam "+mode+" "+c.boards);
                    h.assertTrue(c.store<=(compact?6:20) && c.store>=5,"HUD volume "+mode+" "+c.store);
                }
                if(!compact) baseline=bytes;
                if(mode.equals("delta")) h.assertTrue(bytes*2<baseline,"unchanged radar too large");
                if(mode.equals("moving")) h.assertTrue(bytes<baseline,"moving radar too large");
                PixelStrike.LOGGER.info("Round HUD 9 receivers 200 ticks mode={} packets={} bytes={}",mode,total,bytes);
            }
        } finally {
            data.setGameTime(saved);
            for(var c:clients) {
                var id=c.player.getUUID();
                level.players().remove(c.player);
                TeamRadar.forget(c.player);
                ArenaPackets.forget(c.player);
                Shop.forget(c.player);
                spawns.remove(id);
                teams().remove(id);
                names.remove(id);
                accounts.remove(id);
                armor.remove(id);
            }
            for(var entry:prev.entrySet()) entry.getKey().set(RoundDemo.state(),entry.getValue());
        }
        h.succeed();
    }
}
