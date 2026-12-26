package io.github.scsowo.pixelstrike.demo;

public class BotKnifeTest {
    public static void main(String[] args) {
        int choices=0;
        for(int seen=1;seen<=60;seen++) for(int roll=0;roll<10;roll++)
            if(BotKnife.attempt(seen,roll)) choices++;
        assert choices==1 && BotKnife.attempt(1,0);
        assert BotKnife.approach(0,0,4,0,0,1);
        assert BotKnife.approach(-2,0,0,90,90,1);
        assert !BotKnife.approach(0,0,4.01,0,0,1);
        assert !BotKnife.approach(0,1.1,2,0,0,1);
        assert !BotKnife.approach(0,0,2,0,180,1);
        assert !BotKnife.approach(0,0,2,180,0,1);
        assert !BotKnife.approach(2,0,0,0,0,1);
        assert !BotKnife.approach(0,0,2,0,0,.5);
        assert BotKnife.drawTicks(0)==6 && BotKnife.drawTicks(17)==17;
    }
}
