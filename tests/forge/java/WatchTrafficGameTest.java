package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.*;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class WatchTrafficGameTest {
    private static FakePlayer player(GameTestHelper h,GameProfile profile) {
        var p=new FakePlayer(h.getLevel(),profile);
        new ServerGamePacketListenerImpl(h.getLevel().getServer(),new Connection(PacketFlow.SERVERBOUND),p);
        return p;
    }

    // ArenaPackets message 13 payload, before Forge framing and connection compression.
    private static int bytes(ArenaPackets.Watch packet) {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeInt(packet.target());
            if(packet.frame()!=null) buf.writeNbt(packet.frame());
            return buf.readableBytes();
        } finally {buf.release();}
    }

    private static boolean full(ArenaPackets.Watch packet) {
        return packet!=null && packet.frame().contains("bar");
    }

    private static void simulate(GameTestHelper h,FakePlayer viewer,FakePlayer target,boolean holding) {
        var frames=new WatchFrame();
        int sent=0,bars=0,total=0,baseline=0;
        var bar=WatchFrame.bar(target);
        for(int t=0;t<200;t++) {
            var motion=holding?new ObjectiveAction(200,t):null;
            var packet=frames.next(viewer,target,false,false,t,motion,false);
            h.assertTrue((packet!=null)==(t%(holding?4:10)==0),"unexpected watch cadence at "+t);
            if(packet==null) continue;
            if(full(packet)) bars++;
            total+=bytes(packet);
            sent++;
            // The previous encoder repeated the bar on each idle heartbeat, but
            // already sent progress alone between the start and end of a hold.
            var old=packet.frame().copy();
            if(!holding || t==0) old.put("bar",bar);
            else old.remove("bar");
            baseline+=bytes(new ArenaPackets.Watch(packet.target(),old));
            if(holding) h.assertTrue(packet.frame().getInt("duration")==200
                    && packet.frame().getInt("elapsed")==t,"incorrect action sample");
        }
        PixelStrike.LOGGER.info("Watch 200 ticks holding={} packets={} bars={} payload={} B baseline={} B",
                holding,sent,bars,total,baseline);
        h.assertTrue(holding?sent==50 && bars==1 && total==baseline:sent==20 && bars==2 && total*4<baseline,
                "unexpected watch payload volume");
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void spectatorTraffic(GameTestHelper h) {
        var profile=new GameProfile(UUID.randomUUID(),"TestViewer");
        var viewer=player(h,profile);
        var target=player(h,new GameProfile(UUID.randomUUID(),"TestTarget"));
        var gun=new ItemStack(Items.CROSSBOW);
        gun.getOrCreateTag().putString("GunId","test:rifle");
        gun.getOrCreateTag().putInt("GunCurrentAmmoCount",30);
        target.getInventory().setItem(0,gun);
        target.getInventory().setItem(1,new ItemStack(Items.BOW));
        target.getInventory().setItem(3,new ItemStack(Items.SHEARS));
        simulate(h,viewer,target,false);
        simulate(h,viewer,target,true);

        var frames=new WatchFrame();
        var other=player(h,new GameProfile(UUID.randomUUID(),"TestOther"));
        var a=frames.next(viewer,target,false,false,0,null,false);
        var b=frames.next(other,target,true,false,0,null,false);
        h.assertTrue(full(a) && full(b) && a.frame().get("bar")==b.frame().get("bar")
                && a.target()==target.getId() && b.target()==-2 && b.frame().getInt("camera")==a.target(),
                "same-tick viewers did not share the snapshot or lost their camera mode");
        var motion=new ObjectiveAction(100,20);
        var start=frames.next(viewer,target,false,false,1,motion,false);
        h.assertTrue(start!=null && !full(start) && start.frame().getInt("duration")==100,"late start");
        h.assertTrue(frames.next(viewer,target,false,false,2,motion,true).frame().getBoolean("paused"),"late pause");
        h.assertTrue(frames.next(viewer,target,false,false,6,motion,true)==null,"redundant frozen sample");
        h.assertTrue(!frames.next(viewer,target,false,false,7,motion,false).frame().getBoolean("paused"),"late resume");
        var retry=frames.next(viewer,target,false,false,8,new ObjectiveAction(100,0),false);
        h.assertTrue(retry!=null && retry.frame().contains("elapsed") && retry.frame().getInt("elapsed")==0,"late restart");
        var end=frames.next(viewer,target,false,false,9,null,false);
        h.assertTrue(end!=null && !end.frame().contains("duration"),"late release");
        gun.getOrCreateTag().putInt("GunCurrentAmmoCount",29);
        h.assertTrue(full(frames.next(viewer,target,false,false,12,null,false)),"lost ammo change");
        h.assertTrue(full(frames.next(viewer,target,false,true,13,null,false)),"forced refresh");
        h.assertTrue(full(frames.next(viewer,target,true,false,14,null,false)),"camera mode switch");
        h.assertTrue(full(frames.next(viewer,other,true,false,15,null,false)),"target switch");
        var reconnect=player(h,profile);
        h.assertTrue(full(frames.next(reconnect,other,true,false,16,null,false)),"reconnect");
        h.assertTrue(full(frames.next(reconnect,other,true,false,32,null,false)),"expired spectator HUD");
        h.assertTrue(full(frames.next(reconnect,other,true,false,1,null,false)),"time rollback");
        h.succeed();
    }
}
