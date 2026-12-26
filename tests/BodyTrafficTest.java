package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

public final class BodyTrafficTest {
    private static CompoundTag body(int i,int tick) {
        var tag=new CompoundTag();
        tag.putUUID("id",new UUID(0,i));
        tag.putBoolean("attack",i%2==0);
        tag.putBoolean("bot",false);
        tag.putFloat("yaw",42);
        RoundBodies.write(tag,new Ragdoll(new Vec3(i,64,tick/20d),42,Vec3.ZERO).pose());
        return tag;
    }

    // Encode the same Radar payload as ArenaPackets, before compression and channel framing.
    private static int apply(ArenaPackets.Radar packet,Map<UUID,CompoundTag> state) {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeNbt(packet.data());
            int bytes=buf.readableBytes();
            var data=buf.readNbt();
            assert data!=null && data.getString("overlay").equals("corpses");
            if(!data.getBoolean("delta")) state.clear();
            var list=data.getList("bodies",Tag.TAG_COMPOUND);
            for(int i=0;i<list.size();i++) {
                var tag=list.getCompound(i);
                state.put(tag.getUUID("id"),tag);
            }
            return bytes;
        } finally {buf.release();}
    }

    public static void main(String[] args) {
        for(int count:new int[]{1,9,19}) simulate(count);
    }

    private static void simulate(int count) {
        var stream=new BodyFrames();
        var hidden=new BodyFrames();
        var received=new HashMap<UUID,CompoundTag>();
        var legacy=new HashMap<UUID,CompoundTag>();
        var current=new LinkedHashMap<UUID,CompoundTag>();
        for(int i=0;i<count;i++) current.put(new UUID(0,i),body(i,0));
        int bytes=0,old=0,full=0;
        for(int t=0;t<200;t+=2) {
            current=new LinkedHashMap<>(current);
            current.put(new UUID(0,0),body(0,t));
            stream.prepare(current);
            hidden.prepare(Map.of());
            assert hidden.next(false,true,t%20==0)==null;
            var packet=stream.next(t==0,true,t%20==0);
            if(!packet.data().getBoolean("delta")) full++;
            bytes+=apply(packet,received);
            old+=apply(stream.next(t==0,false,t%20==0),legacy);
            assert current.equals(received) && current.equals(legacy);
            if(t==14) {
                var joining=new HashMap<UUID,CompoundTag>();
                apply(stream.next(true,true,false),joining);
                assert joining.equals(current);
            }
        }
        System.out.printf("Body 200 ticks count=%d packets=100 full=%d payload=%d B baseline=%d B%n",
                count,full,bytes,old);
        assert count==1?bytes==old:full==10 && bytes*4<old;
        stream.prepare(current);
        assert stream.next(false,true,false)==null && stream.next(false,false,false)==null;
        assert stream.next(false,true,true)!=null;
        stream.prepare(Map.of());
        apply(stream.next(false,true,false),received);
        assert received.isEmpty();
        stream.prepare(Map.of());
        assert stream.next(false,true,true)==null;
        stream.clear();
    }
}
