package io.github.scsowo.pixelstrike.network;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;

public class RadarTrafficTest {
    private static CompoundTag wire(CompoundTag tag) {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeNbt(tag);
            return buf.readNbt();
        } finally {buf.release();}
    }

    public static void main(String[] args) {
        var frames=new RadarFrames();
        var source=new CompoundTag();
        source.putLong("matchId",44);
        source.putInt("replayRound",1);
        source.putInt("pickupC4",14);
        source.putIntArray("bounds",new int[]{1,2,3,4,5,6});
        source.putIntArray("loot",new int[]{23,24});
        CompoundTag received=null;
        for(int i=0;i<28;i++) {
            if(i==2) source.putIntArray("loot",new int[0]);
            if(i==3) source.remove("pickupC4");
            if(i==4) source.putBoolean("attack",true);
            if(i==6) source.putBoolean("broadcast",true);
            if(i==7) source.putInt("replayRound",2);
            if(i==8) source.putLong("matchId",45);
            var data=source.copy();
            var dots=new ListTag();
            if(i%3!=1) dots.add(new IntArrayTag(new int[]{4,i,5,1,8}));
            data.put("dots",dots);
            if(i%2==0) data.putIntArray("clock",new int[]{300-i,300,0,0,700-i});
            var diff=frames.advance(data,1+i,4L*i);
            if(i==0 || i==3 || i==4 || i==6 || i==7 || i==8 || i==13) assert diff==null;
            if(i==1 || i==2) assert diff!=null && !diff.contains("bounds");
            if(diff!=null) {
                assert RadarFrames.restore(null,diff)==null;
                assert RadarFrames.restore(data,diff)==null;
            }
            received=RadarFrames.restore(received,wire(diff==null?data:diff));
            assert data.equals(received);
            assert received.getList("dots",Tag.TAG_INT_ARRAY).isEmpty()==(i%3==1);
        }
        assert frames.advance(source.copy(),29,-10)==null;
        frames.clear();
        assert frames.advance(source.copy(),30,-9)==null;
    }
}
