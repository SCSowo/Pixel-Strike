package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.Vec3;
import java.util.EnumSet;
import static io.github.scsowo.pixelstrike.demo.UtilityItem.Kind.*;

public class BotUtilityTest {
    public static void main(String[] args) {
        var cash=new Wallet();
        var bag=EnumSet.noneOf(UtilityItem.Kind.class);
        cash.cash=199;
        BotUtility.buy(cash,bag,EnumSet.of(FLASH));
        assert cash.cash==199 && bag.isEmpty();
        cash.cash=1199;
        BotUtility.buy(cash,bag,EnumSet.of(HE,SMOKE,FLASH));
        assert cash.cash==399 && bag.equals(EnumSet.of(HE,SMOKE,FLASH));
        cash.credit(1);
        BotUtility.buy(cash,bag,EnumSet.of(FIRE));
        assert cash.cash==0 && bag.size()==4;
        cash.credit(1600);
        BotUtility.buy(cash,bag,EnumSet.allOf(UtilityItem.Kind.class));
        assert cash.cash==1600;
        bag.remove(HE);
        BotUtility.buy(cash,bag,EnumSet.of(HE));
        assert cash.cash==1300 && bag.size()==4;
        assert BotUtility.attack(bag,0,4)==null && BotUtility.attack(bag,0,35)==null;
        assert BotUtility.attack(bag,0,7)==FIRE && BotUtility.attack(bag,0,10)==HE;
        assert BotUtility.attack(bag,2,23)==FLASH;
        assert BotUtility.attack(EnumSet.of(SMOKE,FLASH),0,14)==null;
        var target=Vec3.ZERO;
        var nearby=new Vec3(9,0,0);
        assert !BotUtility.unsafe(HE,target,nearby,Vec3.ZERO);
        assert BotUtility.unsafe(HE,target,nearby,new Vec3(-.2,0,0));
        assert !BotUtility.unsafe(HE,target,nearby,new Vec3(.2,0,0));
        assert BotUtility.unsafe(FLASH,target,nearby,Vec3.ZERO);
        assert !BotUtility.unsafe(FIRE,target,nearby,Vec3.ZERO);
        assert BotUtility.unsafe(FIRE,target,new Vec3(3,0,0),Vec3.ZERO);
        // Denial never wastes fire on a smoke, or throws HE inside its own safety radius.
        assert BotUtility.denial(bag,false,12*12)==FIRE;
        assert BotUtility.denial(bag,true,12*12)==HE;
        assert BotUtility.denial(EnumSet.of(FIRE),true,12*12)==null;
        assert BotUtility.denial(bag,true,7*7)==null;
        assert BotUtility.denial(bag,false,35*35)==null;
        // An exposed approach gets a smoke on the far side, never directly at the planter.
        assert BotUtility.screen(target,new Vec3(2,0,1))==null;
        assert BotUtility.screen(target,new Vec3(18,2,0)).equals(new Vec3(9,1,0));
        assert BotUtility.screen(target,new Vec3(6,0,0)).equals(new Vec3(6,0,0));
        // Aim the HE along the last known line, not at a hidden entity or beyond the contact.
        assert BotUtility.onLine(target,nearby,new Vec3(5,2,4)).distanceTo(new Vec3(5,0,0))<1e-6;
        assert BotUtility.onLine(target,nearby,new Vec3(15,2,4)).equals(nearby);
        assert BotUtility.onLine(target,nearby,new Vec3(-2,0,1)).equals(target);
        assert BotUtility.onLine(target,target,nearby).equals(target);
        assert BotUtility.flashScore(16,true,false)>BotUtility.flashScore(0,false,true);
        assert BotUtility.flashScore(1,false,false)>BotUtility.flashScore(8,false,true);
        System.out.println("AI utility purchases, range and teammate clearance tests passed");
    }
}
