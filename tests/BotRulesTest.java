package io.github.scsowo.pixelstrike.demo;
public class BotRulesTest {
    public static void main(String[] args) {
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
