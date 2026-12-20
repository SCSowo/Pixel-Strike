package io.github.scsowo.pixelstrike.demo;

public class KnifeRulesTest {
    public static void main(String[] args) {
        // Minecraft yaw 0 faces south, positive 90 faces west.
        assert KnifeRules.behind(0,2,0);
        assert KnifeRules.behind(-2,0,90);
        assert KnifeRules.behind(2,0,-90);
        assert KnifeRules.behind(0,-2,180);
        assert KnifeRules.behind(1.7,1,360);
        assert !KnifeRules.behind(2,1,0);
        assert !KnifeRules.behind(-1,0,0);
        assert !KnifeRules.behind(0,-2,0);
        assert !KnifeRules.behind(0,0,0);

        for(boolean combo:new boolean[]{false,true}) {
            check(false,false,combo,combo?25:40,combo?21:34);
            check(true,false,combo,65,55);
            check(false,true,combo,90,76);
            check(true,true,combo,180,153);
        }
        var broken=KnifeRules.hit(true,true,false,2);
        assert broken.points()==176 && broken.wear()==2;
        var vest=new KitRules.Armor();
        vest.equip(true);
        vest.wear(KnifeRules.hit(false,true,false,vest.points).wear());
        assert vest.points==93 && vest.helmet;
        vest.wear(93);
        assert vest.points==0 && !vest.helmet;
        var slash=new KnifeRules.Swing(50,false);
        assert !slash.ready(59) && slash.ready(60) && slash.combo(60);
        assert slash.combo(70) && !slash.combo(71);
        var stab=new KnifeRules.Swing(50,true);
        assert !stab.ready(69) && stab.ready(70) && !stab.combo(70);
        System.out.println("Knife timing, direction and armor tests passed");
    }
    private static void check(boolean stab,boolean back,boolean combo,int raw,int armored) {
        var full=KnifeRules.hit(stab,back,combo,100);
        var unarmored=KnifeRules.hit(stab,back,combo,0);
        assert full.points()==armored && full.wear()==(raw-armored+1)/2;
        assert unarmored.points()==raw && unarmored.wear()==0;
        assert Math.abs(full.health(20)*5-armored)<.001;
        assert full.health(40)==2*full.health(20);
    }
}
