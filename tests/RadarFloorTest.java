package io.github.scsowo.pixelstrike.demo;

public class RadarFloorTest {
    public static void main(String[] args) {
        var f=new RadarFloor(12);
        for(int i=0;i<144;i++) f.grass[i]=f.floors[i]=1;
        for(int x=1;x<11;x++) f.floors[60+x]|=1<<7;
        f.floors[67]|=1<<12;
        f.floors[79]|=1<<8;
        f.floors[91]|=1<<10;
        f.reset();
        f.seed(2,5,7);
        f.seed(0,0,0);
        f.solve();
        assert f.paths[0]==0 && f.paths[67]==1<<7;
        assert f.paths[79]==1<<8 && f.paths[91]==0;
        assert f.color(0)!=f.color(65);
        f.reset();
        f.seed(0,0,0);
        f.solve();
        assert f.paths[143]==1 && f.paths[67]==1;
        f.reset();
        f.seed(7,5,12);
        f.solve();
        assert f.paths[67]==1<<12 && f.paths[66]==0;
        var map=new net.minecraft.nbt.CompoundTag();
        map.putIntArray("t",new int[]{-30,-28,-44,-40,6,10});
        map.putIntArray("ct",new int[]{-10,-8,-43,-39,-10,-6});
        map.putIntArray("a",new int[]{-42,-40,-44,-40,5,7});
        map.putIntArray("b",new int[]{3,5,-44,-40,4,6});
        var player=net.minecraft.core.BlockPos.ZERO;
        var auto=RadarFloor.area(map,player);
        assert auto.equals(new RadarFloor.Area(-78,-59,120,-43));
        assert auto.equals(RadarFloor.area(map,player.offset(2000,50,-500)));
        map.putIntArray("bounds",new int[]{-50,9,-48,-32,-16,15});
        assert RadarFloor.area(map,player).equals(new RadarFloor.Area(-50,-30,60,-43));
        assert RadarFloor.area(new net.minecraft.nbt.CompoundTag(),player).equals(new RadarFloor.Area(-60,-60,121,0));
        assert RadarFloor.rgba((byte)0)==0xff211711;
        assert RadarFloor.rgba((byte)1)==0xffeacba8;
        assert RadarFloor.rgba((byte)8)==0xff7d6850;
        System.out.println("Radar floor tests passed");
    }
}
