package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import static io.github.scsowo.pixelstrike.demo.RoundClock.Outcome.*;

public class RoundFactsTest {
    static boolean has(List<RoundFacts.Fact> list,String key,int value) {
        return list.stream().anyMatch(f->f.key().equals(key) && f.value()==value);
    }
    public static void main(String[] args) {
        UUID a=UUID.randomUUID(),b=UUID.randomUUID(),c=UUID.randomUUID(),d=UUID.randomUUID(),e=UUID.randomUUID();
        var teams=Map.of(a,true,b,true,c,false,d,false,e,false);
        var f=new RoundFacts();
        f.begin(500);
        f.death(c,a,501,false,teams);
        f.death(b,d,510,false,teams);
        f.death(d,a,530,true,teams);
        f.death(e,a,540,false,teams);
        var result=f.finish(540,CT_OUT,teams,Set.of(b,c,d,e),Map.of(a,3,d,1));
        assert has(result,"kill_defuser",0);
        assert has(result,"won_as_last_member",2);
        assert has(result,"first_kill",1);
        assert has(result,"ter_win_time",2);
        assert !has(result,"t_win_no_casualties",0);
        var first=result.stream().filter(x->x.key().equals("first_kill")).findFirst().orElseThrow();
        assert Arrays.equals(first.args(Map.of(a,"Alex")),new Object[]{1,"Alex"});
        f.begin(600);
        f.defuseAttempt(c); f.defuseAttempt(c);
        f.hit(c,a,6); f.hit(c,a,7); f.hit(d,a,1); f.hit(e,a,1);
        f.fall(a,6);
        for(int i=0;i<10;i++) f.jump(b);
        result=f.finish(1500,EXPLODED,teams,Set.of(),Map.of());
        assert !has(result,"ticking_time",2);
        assert has(result,"damage_no_kills",13);
        assert has(result,"survived_multiple_attackers",3);
        assert has(result,"fall_damage",6) && has(result,"num_times_jumped",10);
        assert has(result,"t_win_no_kills",0);
        assert !has(result,"kill_defuser",0);
        f.begin(1700);
        f.defuseAttempt(c); f.defuseAttempt(d); f.defuseAttempt(c);
        result=f.finish(2800,EXPLODED,teams,Set.of(),Map.of());
        assert has(result,"ticking_time",2) && has(result,"rounds_without_dying",3);
        assert !has(result,"fall_damage",6);
        f.begin(3000);
        result=f.finish(3010,T_OUT,teams,Set.of(a,b),Map.of());
        assert !has(result,"ct_win_time",1) && !has(result,"ct_win_no_casualties",0);
        f.begin(3500);
        f.hit(c,a,4); f.hit(c,b,5); f.hit(d,a,4); f.hit(e,a,4);
        f.death(a,e,3600,false,teams);
        result=f.finish(3700,TIME,teams,Set.of(a),Map.of(e,1));
        assert has(result,"died_from_multiple_attackers",3);
        assert has(result,"ct_win_no_casualties",0);
        assert !has(result,"survived_multiple_attackers",3);
        System.out.println("Round facts tests passed");
    }
}
