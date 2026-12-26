package io.github.scsowo.pixelstrike.demo;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import java.util.ArrayList;
import java.util.List;

public class UtilityTrafficTest {
    public static void main(String[] args) {
        var frames=new UtilityFrames<Object>();
        Object modern=new Object(),legacy=new Object(),outside=new Object();
        var cloud=SmokeCloud.spread(BlockPos.ZERO,p->true);
        SmokeCloud remote=null;
        int packets=0,old=0,bytes=0,baseline=0;
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            for(int t=0;t<200;t++) {
                if(t%4==0) {
                    buf.clear();
                    buf.writeNbt(cloud.save());
                    var size=buf.readableBytes();
                    assert frames.due(legacy,t,false,true,false,false,0);
                    old++;baseline+=size;
                    if(frames.due(modern,t,true,true,false,false,0)) {
                        packets++;bytes+=size;
                        remote=SmokeCloud.load(buf.readNbt(),remote);
                    }
                }
                assert remote!=null && remote.age()==cloud.age();
                assert remote.density(.5,1,.5)==cloud.density(.5,1,.5);
                cloud.tick();
                remote.tick();
            }
        } finally {buf.release();}
        assert packets==25 && old==50 && bytes*2==baseline;
        System.out.printf("Smoke 200 ticks packets=%d/%d cloud=%d B baseline=%d B%n",packets,old,bytes,baseline);
        assert frames.due(modern,201,true,true,false,true,0); // Shot through smoke
        assert !frames.due(modern,204,true,true,false,false,0);
        assert frames.due(modern,208,true,true,false,false,0); // No drift after the shot
        for(int t=210;t<230;t+=2) assert frames.due(modern,t,true,true,true,false,0);
        assert frames.due(modern,230,true,false,false,true,42);
        for(int t=232;t<272;t+=4) {
            assert !frames.due(outside,t,true,false,false,false,0);
            assert frames.due(modern,t,true,false,false,false,272-t)==(t%20==0);
        }
        assert frames.due(modern,272,true,false,false,false,0);
        assert !frames.due(modern,276,true,false,false,false,0);
        assert frames.due(modern,280,true,true,false,false,0);
        assert frames.due(modern,284,true,true,false,false,18); // Changed camera
        assert frames.due(modern,286,true,true,false,false,0);
        frames.forget(modern);
        assert frames.due(modern,287,true,true,false,false,0);
        frames.clear();
        assert !frames.due(legacy,288,false,false,false,false,0);
        recovery();
        traffic(false);
        traffic(true);
    }

    private static CompoundTag snapshot(List<SmokeCloud> smoke) {
        var n=new CompoundTag();
        n.putString("overlay","utility");
        var clouds=new ListTag();
        for(var cloud:smoke) clouds.add(cloud.save());
        n.put("clouds",clouds);
        n.putLongArray("fire",new long[0]);
        n.putByteArray("fireY",new byte[0]);
        n.put("throws",new ListTag());
        return n;
    }

    private static void equal(CompoundTag actual,CompoundTag expected) {
        assert actual!=null;
        var copy=actual.copy();
        copy.remove("frame");
        assert copy.equals(expected):"Utility reconstruction differs";
    }

    private static void recovery() {
        var stream=new UtilityFrames<Object>();
        var tx=stream.deltas;
        var rx=new UtilityDelta.Receiver();
        var client=new Object();
        var late=new Object();
        var first=SmokeCloud.spread(BlockPos.ZERO,p->true);
        var second=SmokeCloud.spread(BlockPos.ZERO,p->true);
        first.blast(first.center);
        var full=snapshot(List.of(first,second));
        full.putLongArray("fire",new long[]{1234});
        full.putByteArray("fireY",new byte[]{17});
        var flights=new ListTag();
        flights.add(new CompoundTag());
        full.put("throws",flights);
        var p=tx.next(client,full,0,true);
        equal(rx.apply(UtilityDelta.withFlash(p,24)),UtilityDelta.withFlash(full,24));
        assert !p.contains("flash") && !full.contains("frame");
        second.tick();
        var next=snapshot(List.of(second,SmokeCloud.spread(new BlockPos(2,3,4),q->true)));
        var patch=tx.next(client,next,1,true);
        assert patch.contains("base");
        equal(rx.apply(patch),next); // Disappearing flash, flame, flight, first of two colocated clouds
        assert !tx.next(late,next,1,true).contains("base");
        assert tx.next(new Object(),next,1,false)==next;
        rx.clear();
        assert rx.apply(patch)==null;
        equal(rx.apply(p),full);
        second.tick();
        var newer=snapshot(List.of(second));
        var missed=tx.next(client,newer,2,true);
        assert rx.apply(missed)==null; // Missing frame 1
        var restored=tx.next(client,newer,20,true);
        assert !restored.contains("base");
        equal(rx.apply(restored),newer);
        stream.forget(client);
        assert !tx.next(client,newer,21,true).contains("base");
        assert tx.next(client,newer,22,false)==newer;
        assert !tx.next(client,newer,23,true).contains("base");
        stream.clear();
        assert !tx.next(client,newer,24,true).contains("base");
        var clear=snapshot(List.of());
        equal(rx.apply(tx.next(client,clear,25,false)),clear);
        assert rx.apply(patch)==null;
    }

    // Nine connections and nine simultaneous clouds, compared with the existing compact cadence.
    private static void traffic(boolean shooting) {
        var smoke=new ArrayList<SmokeCloud>();
        var frames=new UtilityFrames<Object>();
        var clients=new UtilityDelta.Receiver[9];
        for(int i=0;i<clients.length;i++) {
            clients[i]=new UtilityDelta.Receiver();
            smoke.add(SmokeCloud.spread(new BlockPos(i*4,0,0),p->true));
        }
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        int before=0,after=0,packets=0,full=0;
        try {
            for(int t=0;t<200;t++) {
                boolean dirty=shooting && t<160;
                for(var cloud:smoke) {
                    cloud.tick();
                    if(!dirty) continue;
                    var c=cloud.center;
                    cloud.pierce(c.add(-10,0,0),c.add(10,0,0));
                    cloud.pierce(c.add(0,0,-10),c.add(0,0,10));
                    if(t%37==0) cloud.blast(c);
                }
                if(!dirty && t%4!=0) continue;
                var data=snapshot(smoke);
                CompoundTag shared=null;
                for(var client:clients) {
                    if(!frames.due(client,t,true,true,false,dirty,0)) continue;
                    var packet=frames.deltas.next(client,data,t,true);
                    if(shared==null) shared=packet;
                    assert packet==shared;
                    if(!packet.contains("base")) full++;
                    packets++;
                    buf.clear();buf.writeNbt(data);before+=buf.readableBytes();
                    buf.clear();buf.writeNbt(packet);after+=buf.readableBytes();
                    equal(client.apply(buf.readNbt()),data);
                }
            }
        } finally {buf.release();}
        assert full==90 && packets==(shooting?165:25)*9;
        assert after*(shooting?5:2)<before;
        System.out.printf("Utility 200 ticks 9 receivers shots=%s packets=%d full=%d bytes=%d -> %d%n",
                shooting,packets,full,before,after);
    }
}
