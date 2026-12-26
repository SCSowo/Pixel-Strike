package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;

public class BotRulesTest {
    private static void resultLoot() {
        var rifle=BotTactics.GunKind.RIFLE;
        var sniper=BotTactics.GunKind.SNIPER;
        var job=BotTactics.Role.RIFLE;
        int full=BotRules.keepValue(2700,job,rifle,30);
        int low=BotRules.keepValue(2700,job,rifle,2);
        assert BotRules.keepValue(4750,job,sniper,0)==0;
        assert BotRules.keepValue(2700,job,rifle,90)==full;
        assert BotRules.keepValue(2700,job,sniper,10)<full;
        assert BotRules.keepValue(2700,BotTactics.Role.SNIPER,sniper,10)>full;
        assert BotRules.keepValue(1800,BotTactics.Role.ENTRY,BotTactics.GunKind.SMG,16)>1800;
        assert BotRules.resultUpgrade(low,full,false,18,160)>0;
        assert BotRules.resultUpgrade(full,low,false,0,160)==0;
        assert BotRules.resultUpgrade(full,full,false,1,160)==0;
        assert BotRules.resultUpgrade(0,full,false,25,160)==0;
        assert BotRules.resultUpgrade(0,full,false,18,20)==0;
        assert BotRules.resultUpgrade(0,full,false,1,1)>0;
        assert BotRules.resultUpgrade(0,full,false,1,0)==0;
        assert BotRules.resultUpgrade(0,full,false,8,160)>BotRules.resultUpgrade(0,full,false,16,160);
        assert BotRules.resultUpgrade(0,full,false,8,160)>BotRules.resultUpgrade(0,full,true,8,160);
        assert BotRules.resultUpgrade(200,700,true,6,160)>0;
    }

    private static void support() {
        int[] a={-2,2,70,72,-2,2},b={23,27,70,72,-2,2},upper={-2,2,75,76,-2,2};
        var post=new BlockPos(-6,70,1);
        var enemySite=new BlockPos(24,70,7);
        var random=RandomSource.create(7);
        var expected=RandomSource.create(7);
        assert !BotRules.reinforce(a,b,post,new BlockPos(1,70,1),random);
        assert !BotRules.reinforce(a,b,post,new BlockPos(12,70,1),random);
        assert !BotRules.reinforce(a,b,new BlockPos(12,70,1),enemySite,random);
        assert !BotRules.reinforce(a,b,post,enemySite.above(10),random);
        assert BotRules.guarding(upper,a,post.above(5));
        assert !BotRules.guarding(a,upper,post.above(5));
        boolean[] rolls=new boolean[4];
        for(int i=0;i<64;i++) {
            int roll=expected.nextInt(4);
            rolls[roll]=true;
            assert BotRules.reinforce(a,b,post,enemySite,random)==(roll<3);
        }
        for(boolean seen:rolls) assert seen;
    }
    public static void main(String[] args) {
        support();
        resultLoot();
        var plan=new BotRules.AttackPlan();
        assert !plan.choose(true,false);
        assert !plan.choose(false,false);
        assert plan.choose(false,false);
        assert plan.choose(false,true);
        assert !plan.choose(false,true);
        assert plan.choose(true,true);
        assert BotRules.postScore(true,2,6,9,true)>BotRules.postScore(true,0,8,8,true);
        assert BotRules.postScore(true,0,6,9,true)>BotRules.postScore(false,2,8,8,true);
        assert BotRules.postScore(true,0,8,6,false)>BotRules.postScore(true,2,1,5,false);
        assert BotRules.recoveryCost(10,7,false)>BotRules.recoveryCost(17,0,false);
        assert BotRules.recoveryCost(3,0,true)>BotRules.recoveryCost(90,0,false);
        assert BotRules.recoveryCost(8,0,false)<BotRules.recoveryCost(10,0,false);
        assert !BotRules.inView(-1,true);
        assert !BotRules.inView(.25,false) && BotRules.inView(.25,true);
        assert BotRules.inView(.55,false) && !BotRules.linedUp(.55);
        assert BotRules.linedUp(1);
        assert BotRules.memory(20,52,0)==120;
        assert BotRules.memory(22,13,50)==0;
        assert BotRules.memory(51,13,50)==96;
        assert BotRules.upgrade(1500,2700,false,true,8)>0;
        assert BotRules.upgrade(2700,2700,false,true,1)==0;
        assert BotRules.upgrade(2700,0,false,true,1)==0;
        assert BotRules.upgrade(200,700,true,true,1)==0;
        assert BotRules.upgrade(200,700,true,false,2)>0;
        assert BotRules.upgrade(0,4750,false,false,13)==0;
        System.out.println("Bot decision tests passed");
    }
}
