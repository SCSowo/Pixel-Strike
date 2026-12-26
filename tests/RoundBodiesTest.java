package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public final class RoundBodiesTest {
    public static void main(String[] args) {
        var tag=new CompoundTag();
        assert RoundBodies.points(tag).length==0;
        var feet=new Vec3(-29_999_997.375,-39,29_999_991.125);
        var doll=new Ragdoll(feet,52.75f,new Vec3(.1,0,-.1));
        for(int frame=0;frame<16;frame++) {
            RoundBodies.write(tag,doll.pose());
            var decoded=RoundBodies.points(tag);
            assert decoded.length==Ragdoll.COUNT;
            for(int i=0;i<decoded.length;i++) assert decoded[i].distanceTo(doll.point(i))<.001;
            doll.tick(java.util.List.of());
        }
        tag.putDouble("x",Double.NaN);
        assert RoundBodies.points(tag).length==0;
        tag.putDouble("x",0);
        tag.putIntArray("pose",new int[]{0,0,1});
        assert RoundBodies.points(tag).length==0;
    }
}
