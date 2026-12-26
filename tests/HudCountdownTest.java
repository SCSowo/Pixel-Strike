package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;

public class HudCountdownTest {
    public static void main(String[] args) {
        var timer=new HudCountdown();
        double now=45_000_000.25;
        assert timer.fraction(now,.75f)==.75f;
        timer.sync(600,800,false,now);
        assert timer.left(now+.25)==599.75f;
        timer.sync(591,800,false,now+10);
        assert timer.left(now+10)==590;
        assert timer.left(now+11)<590 && timer.left(now+14)==587;
        assert timer.left(now+500)==577;
        timer.sync(300,300,false,now+501);
        assert timer.fraction(now+501,0)==1;
        timer.sync(2,300,false,now+510);
        assert timer.left(now+520)>0;
        timer.sync(0,300,false,now+521);
        assert timer.left(now+521)==0;

        var t=new MatchHeader.Timers();
        var info=new CompoundTag();
        info.putInt("timerTotal",800);
        info.putInt("timerTicks",400);
        info.putInt("pauseTicks",60);
        info.putInt("pauseTotal",60);
        t.sync(info,now);
        assert t.status(info,now+2.25).ticks()==57.75f;
        assert t.round.fraction(now+12,0)==.5f;
        info.remove("pauseTicks");
        t.sync(info,now+60);
        assert t.status(info,now+60)==null && t.round.left(now+60.5)==399.5f;

        int[] coverage=new int[10];
        HudBar.Fill fill=(x,y,r,b,c)->{
            assert 0<=x && x<r && r<=10 && y==0 && b==2;
            for(int i=x;i<r;i++) coverage[i]+=c>>>24;
        };
        HudBar.fill(fill,0,0,10,2,-1,0xffffffff);
        HudBar.centered(fill,5,0,5,2,.45f,0xffffffff);
        assert coverage[2]==64 && coverage[3]==255 && coverage[6]==255 && coverage[7]==64;
        for(int i=0;i<5;i++) assert coverage[i]==coverage[9-i];
        java.util.Arrays.fill(coverage,0);
        HudBar.fill(fill,0,0,10,2,1.2f,0xffffffff);
        for(int v:coverage) assert v==255;
    }
}
