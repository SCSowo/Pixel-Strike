package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.MatchBoard;
import java.util.*;

public class FfaRulesTest {
    public static void main(String[] args) {
        var a=UUID.randomUUID();
        var b=UUID.randomUUID();
        var c=UUID.randomUUID();
        var mode=FfaMode.INSTANCE;
        assert mode.options(Map.of(0,a)).isEmpty();
        assert mode.options(Map.of(0,a,1,b)).contains("ffa");
        assert mode.options(Map.of(10,a,19,b)).contains("ffa");
        assert !mode.options(Map.of(0,a,20,b)).contains("ffa");
        var f=new FfaRules(1200,4);
        var stats=new MatchStats();
        f.spawn(b);
        assert f.generation(b)==1 && f.shieldLength(b)==40;
        assert f.shield(b)==40;
        f.fire(b);
        assert f.shield(b)==0;
        float low=f.gun(a,b,.01f,20);
        float high=f.gun(c,b,5000,20);
        assert low>=4 && low<5 && high>7 && high<=8;
        assert Math.abs(low+f.gun(a,b,5000,20)-8.4)<.001;
        assert f.gun(a,b,1,20)==0;
        assert f.gun(a,c,1,20)>0;
        assert f.gun(b,a,Float.NaN,20)==0;
        for(int i=0;i<4;i++) f.advance();
        assert f.gun(a,b,2,20)>0;
        assert !f.death(stats,b,a);
        assert f.revenge(b,a) && f.streak(a)==1;
        f.spawn(b);
        assert f.generation(b)==2 && f.shieldLength(b)==50;
        assert f.shield(b)==50;
        assert !f.death(stats,b,a);
        assert f.death(stats,b,a);
        assert f.streak(a)==3 && !f.revenge(a,b);
        assert !f.death(stats,a,a);
        assert stats.row(a).kills==3 && stats.row(a).deaths==1;
        assert !f.death(stats,b,a) && f.finished();
        assert !f.death(stats,b,a) && stats.row(a).kills==4;
        assert stats.row(b).deaths==4;
        var assists=new MatchStats();
        assists.hit(b,a,50);
        assists.recovered(a);
        assists.death(a,c);
        assert assists.row(b).assists==0 && assists.row(b).damage==50;

        var timer=new FfaRules(2*FfaRules.ROTATE,30);
        timer.spawn(a);
        for(int i=1;i<=2*FfaRules.ROTATE;i++) {
            assert !timer.finished();
            assert timer.advance()==(i==FfaRules.ROTATE);
            if(i==40) assert timer.shield(a)==0 && !timer.recover(a);
            if(i==100) {assert timer.recover(a);timer.hit(a);assert !timer.recover(a);}
        }
        assert timer.finished() && timer.remaining()==0;
        var top=new MatchBoard.Row(a,"A",false,true,4,1,0,200,0);
        var order=MatchBoard.FFA_ORDER;
        assert order.compare(top,new MatchBoard.Row(b,"B",false,true,3,0,1,999,0))<0;
        assert order.compare(top,new MatchBoard.Row(b,"B",true,true,4,2,1,999,0))<0;
        assert order.compare(top,new MatchBoard.Row(b,"B",true,true,4,1,1,199,0))<0;
        assert order.compare(top,new MatchBoard.Row(b,"B",true,true,4,1,1,200,0))==0;
    }
}
