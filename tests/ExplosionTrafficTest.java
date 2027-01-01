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
        var burst=new BlastParticles(origin,8);
        var distant=new BlastParticles(origin,8);
        int total=0,peak=0;
        for(int t=0;t<=BlastParticles.TICKS;t++) {
            int[] counts={0,0};
            BlastParticles.Sink out=(spark,x,y,z,vx,vy,vz)->{
                double dx=x-origin.x,dz=z-origin.z;
                assert Math.hypot(dx,dz)<=8 && y>=origin.y && y<=origin.y+(spark?1.25:.45);
                assert dx*vx+dz*vz>0 && vy>0 && Double.isFinite(vx+vy+vz);
                counts[spark?1:0]++;
            };
            burst.tick(t,origin,out);
            BlastParticles.Sink none=(spark,x,y,z,vx,vy,vz)->{throw new AssertionError("unexpected particles");};
            burst.tick(t,origin,none);
            distant.tick(t,origin.add(50,0,0),none);
            assert counts[0]>0 && (counts[1]>0)==(t<10);
            total+=counts[0]+counts[1];
            peak=Math.max(peak,counts[0]+counts[1]);
        }
        burst.tick(17,origin,(spark,x,y,z,vx,vy,vz)->{throw new AssertionError("extra burst");});
        assert total==239 && peak==80;
        System.out.printf("C4 burst samples=%d peak=%d/tick explosion payload=%d B legacy=%d B%n",total,peak,local,legacy);
    }
}
