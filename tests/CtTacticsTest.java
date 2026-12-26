package io.github.scsowo.pixelstrike.demo;

import static io.github.scsowo.pixelstrike.demo.BotTactics.Role.*;
import static io.github.scsowo.pixelstrike.demo.CtTactics.*;

public class CtTacticsTest {
    public static void main(String[] args) {
        // BotRulesTest verifies the 3/4 roll. Do not vacate a site after a noisy fake.
        assert rotations(1,1,true)==0;
        assert rotations(3,5,true)==1;
        assert rotations(3,5,false)==2;
        assert rotations(1,3,false)==0;
        assert rotations(1,1,false)==1;
        assert rotateCost(ENTRY,15)<rotateCost(SNIPER,8);
        assert rotateCost(SNIPER,8)<rotateCost(ENTRY,24);

        double kit=cost(RIFLE,false,10,true,false,false,false);
        assert kit<cost(RIFLE,false,5,false,false,false,false);
        assert kit<cost(RIFLE,true,4,true,false,true,true);
        assert kit<cost(RIFLE,true,5,true,true,false,false);
        assert kit<cost(SNIPER,false,10,true,false,false,false);
        assert kit>cost(RIFLE,true,12,true,false,false,false);
        assert kit>cost(RIFLE,false,3,false,false,true,false);

        // A nearby trailing CT can catch up once, without using the last safe defuse window.
        assert group(210,100,8,11,true);
        assert !group(210,100,8,11,false);
        assert !group(210,100,8,21,true);
        assert !group(210,100,8,5,true);
        assert !group(193,100,8,11,true);
        assert smoke(170,100,85,9);
        assert !smoke(112,100,85,9);
        assert !smoke(170,100,165,9);
        assert !smoke(170,100,85,23);
        assert !smoke(360,100,85,9);
    }
}
