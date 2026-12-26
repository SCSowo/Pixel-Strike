package io.github.scsowo.pixelstrike.demo;

import java.util.*;

public class SurrenderVoteTest {
    public static void main(String[] args) {
        int[] thresholds={1,2,3,4,4,5,6,7,8,8};
        for(int i=0;i<thresholds.length;i++) assert SurrenderVote.required(i+1)==thresholds[i];
        var people=new ArrayList<UUID>();
        for(int i=0;i<10;i++) people.add(UUID.randomUUID());
        var roster=new HashSet<>(people.subList(0,5));
        var ballot=new SurrenderVote();
        var other=new SurrenderVote();
        int start=ballot.revision();
        assert !ballot.cast(people.get(9),roster,10,start,"start");
        assert !ballot.cast(people.get(0),roster,10,start,"yes");
        assert ballot.cast(people.get(0),roster,10,start,"start");
        int id=ballot.revision();
        assert !ballot.cast(people.get(1),roster,11,start,"yes");
        assert !ballot.cast(people.get(1),roster,11,id,"start");
        assert !ballot.cast(people.get(0),roster,11,id,"yes");
        assert ballot.yes()==1 && !other.active();
        assert ballot.cast(people.get(4),roster,12,id,"no");
        assert !ballot.cast(people.get(4),roster,13,id,"yes");
        for(int i=1;i<=3;i++) {
            assert ballot.cast(people.get(i),roster,14+i,id,"yes");
            assert ballot.update(roster,14+i)==(i==3);
        }
        roster.remove(people.get(1));
        assert !ballot.update(roster,20) && ballot.yes()==3;
        roster.remove(people.get(4));
        assert ballot.update(roster,21);
        assert !ballot.update(roster,10+SurrenderVote.DURATION);
        assert !ballot.active() && !ballot.cast(people.get(2),roster,620,id,"yes");
        assert ballot.cast(people.get(0),roster,621,ballot.revision(),"start");
        assert !ballot.update(Set.of(),622) && !ballot.active();
        assert ballot.cast(people.get(0),Set.of(people.get(0)),623,ballot.revision(),"start");
        assert ballot.update(Set.of(people.get(0)),623);
        for(var phase:RoundClock.Phase.values()) {
            var clock=new RoundClock();
            clock.phase=phase;
            clock.tScore=9;clock.ctScore=3;
            if(phase==RoundClock.Phase.OFF) {assert !clock.surrender(true);continue;}
            assert clock.surrender(true) && clock.surrenderedBy()==1;
            assert clock.finished() && !clock.halftime(false) && clock.remaining==RoundClock.END;
            assert clock.won(false,false) && !clock.won(false,true) && !clock.surrender(false);
            assert clock.tScore==9 && clock.ctScore==3 && !clock.combat(false);
            for(int i=0;i<RoundClock.END;i++) clock.tick(false,0,0);
            assert clock.remaining==0 && !clock.switchSides();
        }
        var swapped=new RoundClock();
        swapped.tScore=8;swapped.ctScore=4;swapped.phase=RoundClock.Phase.RESULT;
        assert swapped.switchSides();
        swapped.begin();
        assert swapped.surrender(true) && swapped.surrenderedBy()==2;
        assert !swapped.won(false,true) && swapped.won(false,false);
        System.out.println("Surrender quorum, roster changes, timeout and side swap passed");
    }
}
