package io.github.scsowo.pixelstrike.demo;

public class RadarFloorTest {
    private static void boundsOnly() {
        var map=new net.minecraft.nbt.CompoundTag();
        map.putIntArray("bounds",new int[]{8,15,-40,-40,0,23});
        var area=RadarFloor.area(map,net.minecraft.core.BlockPos.ZERO);
        assert area.equals(new RadarFloor.Area(0,0,24,-40));
        var floor=new RadarFloor(area.size());
        floor.rebuild(map,area,null);
        assert java.util.Arrays.stream(floor.paths).allMatch(bits->bits==0);
        // Two separate courtyards under a common roof. The middle is inaccessible,
        // and the square preview also samples unrelated terrain outside the bounds.
        for(int z=0;z<24;z++) for(int x=0;x<24;x++) {
            int i=z*24+x;
            if(x<6) floor.floors[i]=1<<6;
            if(x<8 || x>15) continue;
            floor.floors[i]=1<<18;
            if(z<6 || z>=18) floor.floors[i]|=1<<6;
        }
        floor.floors[6*24+10]|=1<<7;
        floor.rebuild(map,area,null);
        assert floor.paths[0]==0 && floor.paths[12*24+12]==0;
        assert floor.paths[10]==1<<6 && floor.paths[22*24+10]==1<<6;
        assert floor.paths[6*24+10]==1<<7;
        floor.rebuild(map,area,new net.minecraft.core.BlockPos(12,100,12));
        assert floor.paths[10]==1<<6;
        var lawn=new RadarFloor(area.size());
        for(int i=0;i<lawn.paths.length;i++) lawn.grass[i]=lawn.floors[i]=1<<6;
        lawn.rebuild(map,area,null);
        assert lawn.paths[7]==0 && lawn.paths[8]==1<<6 && lawn.paths[15]==1<<6 && lawn.paths[16]==0;

        // Preserve seeded defusal behaviour, including disconnected, unmarked rooms.
        for(String key:java.util.List.of("t","ct","a","b"))
            map.putIntArray(key,new int[]{9,11,-40,-40,1,3});
        floor.rebuild(map,area,null);
        assert floor.paths[10]==1<<6 && floor.paths[22*24+10]==0;
    }

    public static void main(String[] args) {
        boundsOnly();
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
