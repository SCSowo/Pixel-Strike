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
        recap(a,b,c);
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
        var tied=new MatchBoard.Row(b,"B",true,true,4,1,1,200,0);
        var next=new MatchBoard.Row(c,"C",true,true,4,1,2,199,0);
        var board=new MatchBoard(0,0,10,false,false,false,"",List.of(top,tied,next));
        assert board.ffaRank(top)==1 && board.ffaRank(tied)==1 && board.ffaRank(next)==3;
    }

    private static void recap(UUID a,UUID b,UUID c) {
        var f=new FfaRules(1200,10);
        var stats=new MatchStats();
        f.spawn(a);
        f.spawn(b);
        f.dealt(a,b,40);
        f.healed(b);
        f.dealt(b,a,26.6f);
        f.dealt(b,a,26.6f);
        f.dealt(c,a,12);
        f.dealt(a,b,100);
        f.death(stats,b,a);
        assert f.recap(b).equals(new FfaRules.Recap(a,53,100));
        assert f.recap(a)==null && f.recap(c)==null;
        f.spawn(b);
        assert f.recap(b)==null;
        f.dealt(b,a,5);
        f.death(stats,a,b);
        assert f.recap(a).equals(new FfaRules.Recap(b,0,5));
        f.spawn(a);
        f.death(stats,a,null);
        assert f.recap(a)==null;
    }
}
