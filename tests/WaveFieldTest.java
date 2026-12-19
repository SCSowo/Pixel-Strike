package io.github.scsowo.pixelstrike.demo;

public class WaveFieldTest {
    static WaveField build(WaveField.Blocked blocked) {
        WaveField w = new WaveField(16, 40);
        w.advance(2, blocked);
        assert w.loss(0,0,0,20) == 20;
        w.advance(Integer.MAX_VALUE, blocked);
        w.advance(1, blocked);
        return w;
    }
    public static void main(String[] args) {
        WaveField open = build((x,y,z) -> false);
        assert open.loss(0,0,0,7) == 7;
        assert open.loss(8,0,0,100) == 23;
        assert open.loss(-8,0,0,100) == 23;
        assert open.loss(16,0,0,100) == 0;
        assert build((x,y,z) -> x == 2).loss(6,0,0,100) == 0;
        assert build((x,y,z) -> y == 1).loss(0,2,0,100) == 0;
        WaveField door = build((x,y,z) -> x == 2 && z != 2);
        assert door.loss(6,0,0,100) == 22; // 8.2 blocks through the doorway
        assert open.loss(5,0,5,100) == open.loss(7,0,0,100);
        assert open.loss(5,5,0,100) == open.loss(0,7,0,100);
        assert build((x,y,z) -> x+z == 1).loss(1,0,1,20) == 0;
        WaveField split = new WaveField(40,40);
        for (int k=0;k<500;k++) split.advance(1000,(x,y,z)->false);
        assert split.loss(24,1,-16,20) == 7;
        assert split.loss(21,0,0,20) == 20;
        assert split.loss(22,0,0,20) == 19;
        assert door.loss(6,0,0,100) < open.loss(6,0,0,100);
        for (int r : new int[]{1,48,80}) {
            WaveField w = new WaveField(r,40);
            w.advance(Integer.MAX_VALUE,(x,y,z) -> false);
            assert w.loss(0,0,0,100) == 40;
        }
        System.out.println("WaveField tests passed");
    }
}
