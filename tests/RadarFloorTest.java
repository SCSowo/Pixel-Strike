package io.github.scsowo.pixelstrike.client;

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
        System.out.println("Radar floor tests passed");
    }
}
