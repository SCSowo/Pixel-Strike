package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.network.ExplosionFxPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

public class ExplosionTrafficTest {
    private static int encode(ExplosionFxPacket packet) {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            ExplosionFxPacket.encode(packet,buf);
            int size=buf.readableBytes();
            assert packet.equals(ExplosionFxPacket.decode(buf)) && !buf.isReadable();
            return size;
        } finally {buf.release();}
    }

    public static void main(String[] args) {
        int legacy=encode(new ExplosionFxPacket(8,64,8,8,220,147));
        int local=encode(new ExplosionFxPacket(8,64,8,8,220,147,true));
        assert legacy==34 && local==legacy+1;
        assert encode(new ExplosionFxPacket(8,64,8,0,220,0))==33;
        var origin=new Vec3(-50,70,1);
        var ball=new BlastParticles(origin,8);
        var distant=new BlastParticles(origin,8);
        int total=0,peak=0;
        for(int t=0;t<=16;t++) {
            double r=t==0?1.5:t/2d;
            int[] counts={0,0};
            BlastParticles.Sink out=(spark,x,y,z,vx,vy,vz)->{
                assert Math.abs(origin.distanceTo(new Vec3(x,y,z))-r)<1e-8;
                assert Double.isFinite(vx+vy+vz);
                counts[spark?1:0]++;
            };
            ball.tick(t,origin,out);
            ball.tick(t,origin,out);
            distant.tick(t,origin.add(50,0,0),out);
            assert counts[0]==Math.max(40,(int)(r*r*3)) && counts[1]==Math.max(20,counts[0]/4);
            total+=counts[0]+counts[1];
            peak=Math.max(peak,counts[0]+counts[1]);
        }
        ball.tick(17,origin,(spark,x,y,z,vx,vy,vz)->{throw new AssertionError("extra shell");});
        assert total==1760 && peak==240;
        System.out.printf("C4 shell samples=%d peak=%d/tick explosion payload=%d B legacy=%d B%n",total,peak,local,legacy);
    }
}
