package io.github.scsowo.pixelstrike.demo;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

public class ArenaTest {
    public static void main(String[] args) {
        var facing=new net.minecraft.world.phys.Vec3(0,0,1);
        assert TeamRadar.inCone(facing.scale(12),facing);
        assert !TeamRadar.inCone(facing.scale(-12),facing);
        assert !TeamRadar.inCone(facing.scale(200),facing);
        assert !TeamRadar.inCone(new net.minecraft.world.phys.Vec3(10,0,0),facing);
        Arena maps=new Arena();
        maps.selected=2;
        var n=new CompoundTag();
        int[] zone=Arena.zone(new BlockPos(12,-52,9),new BlockPos(6,-56,3));
        assert Arena.valid(zone,false);
        assert Arena.inside(zone,new BlockPos(6,-52,3),false);
        assert !Arena.inside(zone,new BlockPos(6,12,3),false);
        assert Arena.inside(zone,new BlockPos(6,12,3),true);
        assert !Arena.ready(n);
        for (int i=0;i<4;i++) n.putIntArray(Arena.KEYS[i],zone);
        assert Arena.ready(n);
        n.putIntArray("bounds",new int[]{7,15,-64,-30,1,20});
        assert !Arena.ready(n);
        n.putIntArray("bounds",new int[]{1,15,-64,-30,1,20});
        assert Arena.ready(n);
        assert !Arena.valid(new int[]{0,512,0,1,0,1},true);
        maps.store(n);
        var copy=Arena.load(maps.save(new CompoundTag()));
        assert copy.selected==2 && Arena.ready(copy.current());
        copy.selected=1;
        assert copy.current().isEmpty();
        System.out.println("Arena bounds and NBT tests passed");
    }
}
