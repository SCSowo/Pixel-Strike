package io.github.scsowo.pixelstrike.demo;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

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
    }
}
