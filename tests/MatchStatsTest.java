package io.github.scsowo.pixelstrike.demo;

import java.util.UUID;

public final class MatchStatsTest {
    public static void main(String[] args) {
        var a=UUID.randomUUID();
        var b=UUID.randomUUID();
        var c=UUID.randomUUID();
        var stats=new MatchStats();
        stats.hit(a,c,20);
        stats.hit(a,c,6);
        stats.hit(a,c,Float.NaN);
        stats.hit(b,c,10);
        stats.death(c,b);
        stats.finish('D',a);
        assert stats.row(a).assists==1 && stats.row(a).damage==26 && stats.row(a).awards==1;
        assert stats.row(b).kills==1 && stats.row(b).assists==0 && stats.row(c).deaths==1;
        stats.begin();
        stats.hit(a,c,2);
        stats.begin();
        stats.death(c,b);
        assert stats.row(a).assists==1 && stats.row(a).damage==28;
        stats.hit(a,c,3);
        stats.death(c,null);
        assert stats.row(a).assists==1 && stats.row(c).deaths==3;
        for(int i=0;i<24;i++) stats.finish(i%2==0?'T':'C',null);
        assert stats.history().equals("D"+"TC".repeat(12));
        stats.finish('B',null);
        assert stats.history().equals("D"+"TC".repeat(12)+"B");
        for(char reason:"CDTH".toCharArray()) stats.finish(reason,null);
        assert stats.history().equals("D"+"TC".repeat(12)+"BCDTH");
        stats.finish('B',null);
        assert stats.history().equals("TC".repeat(12)+"BCDTHB");
        assert new MatchStats().history().isEmpty();
        var win=java.util.Set.of(a,b);
        var kills=java.util.Map.of(a,4,b,1);
        assert stats.mvp(kills,win,b,true).equals(b);
        assert stats.mvp(java.util.Map.of(a,3),win,b,true).equals(a);
        assert stats.mvp(java.util.Map.of(a,3),win,b,false).equals(b);
        assert stats.mvp(java.util.Map.of(a,5),win,b,false).equals(a);
        assert stats.mvp(java.util.Map.of(),win,b,true).equals(b);
        assert stats.mvp(java.util.Map.of(c,5),win,null,false)==null;
        stats.begin();
        stats.hit(b,c,12);
        assert stats.mvp(java.util.Map.of(a,1,b,1),win,null,false).equals(b);
        assert MatchStats.badge(1,true,false,true).equals("mvp_clutch");
        assert MatchStats.badge(3,true,false,false).equals("mvp_defuse");
        assert MatchStats.badge(2,true,true,false).equals("mvp_plant");
        assert MatchStats.badge(3,false,false,false).equals("mvp_three");
        assert MatchStats.badge(4,false,false,false).equals("mvp_four");
        assert MatchStats.badge(5,true,false,true).equals("ace");
        var micro=new MatchStats();
        var d=UUID.randomUUID();
        micro.hit(a,c,.01f);
        micro.hit(d,c,25);
        micro.death(c,b);
        assert micro.row(a).assists==0 && micro.row(d).assists==0;
        micro.hit(a,c,26);
        micro.hit(d,c,30);
        micro.hit(b,c,44);
        micro.death(c,b);
        assert micro.row(a).assists==0 && micro.row(d).assists==1;
        System.out.println("Match stats tests passed");
    }
}
