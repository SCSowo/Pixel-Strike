package io.github.scsowo.pixelstrike.client;

import static io.github.scsowo.pixelstrike.demo.ThrowPower.*;

public class ThrowInputTest {
    public static void main(String[] args) {
        var g=new ThrowInput.Gesture();
        for(boolean attack:new boolean[]{true,false}) {
            // Click and release entirely between client ticks.
            g.click(attack);
            assert g.tick(false,false)==(attack?HIGH:LOW);
            assert g.tick(false,false)==null;
            g.click(attack);
            g.click(!attack);
            assert g.tick(false,false)==MEDIUM;

            // Holding a grenade for longer than any fuse cannot cook it.
            g.click(attack);
            for(int i=0;i<120;i++) {
                if(i%4==0) g.click(attack);
                assert g.tick(attack,!attack)==null;
            }
            assert g.tick(false,false)==(attack?HIGH:LOW);

            for(int gap=0;gap<=5;gap++) {
                g.click(attack);
                assert g.tick(attack,!attack)==null;
                assert g.tick(true,true)==null;
                for(int i=0;i<gap;i++) {
                    g.click(attack);
                    assert g.tick(attack,!attack)==null;
                }
                assert g.tick(false,false)==(gap<=2?MEDIUM:attack?HIGH:LOW);
                assert g.tick(false,false)==null;
            }
        }
        // Grip can change several times without an intermediate release.
        g.click(true);
        assert g.tick(true,true)==null;
        for(int i=0;i<5;i++) assert g.tick(false,true)==null;
        assert g.tick(true,true)==null;
        assert g.tick(true,false)==null;
        assert g.tick(false,false)==MEDIUM;
        System.out.println("Grenade input tests passed");
    }
}
