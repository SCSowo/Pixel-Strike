package io.github.scsowo.pixelstrike.network;

import io.github.scsowo.pixelstrike.demo.Soundtrack;
import io.github.scsowo.pixelstrike.network.ObjectivePackets.Mvp;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import java.util.UUID;

public class MvpNoticeTest {
    public static void main(String[] args) {
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try {
            var id=UUID.randomUUID();
            var feat=Component.literal("MVP");
            for(var kit:Soundtrack.ALL) {
                var m=new Mvp(id,"Player",feat,kit,4_000_000_000L);
                b.writeNullable(m,Mvp::write);
                assert m.equals(b.readNullable(Mvp::read));
                assert !b.isReadable();

                b.writeUUID(id).writeUtf("Player").writeComponent(feat).writeByte(kit.code);
                var old=Mvp.read(b);
                assert old.total()==0 && old.kit()==kit && old.id().equals(id);
                assert !b.isReadable();
            }
            System.out.println("MVP award packet and legacy fallback passed");
        } finally {
            b.release();
        }
    }
}
