package io.github.scsowo.pixelstrike.demo;

import static io.github.scsowo.pixelstrike.demo.BotTactics.*;
import static io.github.scsowo.pixelstrike.demo.BotTactics.Buy.*;

public class BotStrategyTest {
    public static void main(String[] args) {
        var intel=new Contacts();
        var one=new java.util.UUID(0,1);
        var two=new java.util.UUID(0,2);
        assert !intel.chooseB(false,50);
        intel.see(one,true);
        intel.see(one,true);
        intel.see(two,false);
        intel.round(false);
        assert !intel.chooseB(false,50); // same enemy reported twice, still tied
        for(int i=0;i<2;i++) {
            intel.earlyContact();
            intel.earlyContact();
            intel.see(one,true);
            intel.round(false);
            assert intel.expectRush()==(i==1);
        }
        assert intel.chooseB(false,65) && !intel.chooseB(true,35);
        intel.round(false);
        assert !intel.chooseB(false,65) && !intel.expectRush();
        intel.round(true);
        assert !intel.chooseB(false,50) && intel.chooseB(true,49);

        assert buy(5,0,800,true,false)==PISTOL;
        assert buy(5,0,1800,false,true)==FORCE;
        assert buy(5,2,2500,false,false)==ECO;
        assert buy(5,2,3200,false,false)==HALF;
        assert buy(5,3,3200,false,false)==FULL;
        assert budget(HALF,3200,1,false)==700;
        assert budget(HALF,3200,1,true)==1200;
        assert budget(ECO,2000,0,false)==0;
        for(var plan:Buy.values()) for(int cash=0;cash<=16000;cash+=50) {
            int spend=budget(plan,cash,4,true);
            assert spend>=0 && spend<=cash;
            if(plan==ECO) assert spend<=500;
            else if(plan==HALF) assert spend<=1900;
            else assert spend==cash;
        }

        assert fake(271,200,1,1,true,64);
        assert !fake(270,200,1,1,true,0);
        assert !fake(260,200,1,1,true,0); // Dust II B, no kit
        assert fake(260,100,2,2,false,24);
        assert !fake(260,100,2,2,false,25);
        assert !fake(500,100,1,0,true,0);
        assert !fake(500,100,3,1,true,0);
        assert waitAfterTap(250,200,1,16);
        assert !waitAfterTap(250,200,0,16);
        assert !waitAfterTap(236,200,1,16);
        assert !waitAfterTap(250,200,1,0);
    }
}
