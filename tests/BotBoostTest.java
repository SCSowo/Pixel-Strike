package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.AABB;

public class BotBoostTest {
    public static void main(String[] args) {
        assert BotBoost.gainsSight(2,10,true);
        assert !BotBoost.gainsSight(2,10,false);
        assert !BotBoost.gainsSight(6,10,true);
        assert !BotBoost.gainsSight(2,3,true);
        assert !BotBoost.expired(37,false);
        assert BotBoost.expired(38,false);
        assert !BotBoost.expired(38,true);
        assert BotBoost.expired(110,true);
        var lower=new AABB(-.3,0,-.3,.3,1.5,.3);
        var jumper=new AABB(.6,0,-.3,1.2,1.8,.3);
        var lintel=new AABB(.35,2.5,-.3,.5,3,.3);
        assert BotBoost.launchSpace(jumper,lower,b->true);
        assert !BotBoost.launchSpace(jumper.move(0,-.5,0),lower,b->true);
        assert !BotBoost.launchSpace(jumper,lower,b->!b.intersects(lintel));
        var upper=new AABB(-.3,1.25,-.3,.3,3.05,.3);
        assert BotBoost.supportedY(upper,lower,.1)==.1;
        assert BotBoost.supportedY(upper,lower,-.08)==.25;
        assert BotBoost.supportedY(upper.move(0,-.1,0),lower,-.08)==-.08;
        assert BotBoost.supportedY(upper.move(.7,0,0),lower,-.08)==-.08;
        var above=upper.move(0,.25,0);
        assert BotBoost.supportedY(above,lower,-.08)==0;
        assert BotBoost.supportedY(above.move(.65,0,0),lower,-.08)==-.08;
        assert BotBoost.supportedY(above,lower,.32)==.32;
    }
}
