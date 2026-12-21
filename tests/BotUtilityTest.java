package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.Vec3;
import java.util.EnumSet;
import static io.github.scsowo.pixelstrike.demo.UtilityItem.Kind.*;

public class BotUtilityTest {
    public static void main(String[] args) {
        var cash=new Wallet();
        var bag=EnumSet.noneOf(UtilityItem.Kind.class);
        cash.cash=199;
        BotUtility.buy(cash,bag,2);
        assert cash.cash==199 && bag.isEmpty();
        cash.cash=1199;
        BotUtility.buy(cash,bag,0);
        assert cash.cash==399 && bag.equals(EnumSet.of(HE,SMOKE,FLASH));
        cash.credit(1);
        BotUtility.buy(cash,bag,0);
        assert cash.cash==0 && bag.size()==4;
        cash.credit(1600);
        BotUtility.buy(cash,bag,1);
        assert cash.cash==1600;
        bag.remove(HE);
        BotUtility.buy(cash,bag,1);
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
        System.out.println("AI utility purchases, range and teammate clearance tests passed");
    }
}
