package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import static io.github.scsowo.pixelstrike.demo.RoomFlow.Phase.*;

public class StartVoteTest {
    public static void main(String[] args) {
        var a=UUID.randomUUID();var b=UUID.randomUUID();var bot=UUID.randomUUID();
        var rules=new RoomFlow.Rules(RoomFlow.Mode.DEFUSAL,false,5,5);
        var lineup=new RoomFlow.Roster(Map.of(0,a,1,bot,5,b),Set.of(a,b),rules);
        var f=new RoomFlow();
        var rng=new Random(23);
        var maps=List.of(2,5,7);
        f.sync(lineup);
        assert !f.setReady(bot,true);
        assert f.setReady(a,true);
        f.tick(1,maps,rng);
        assert f.phase()==WAITING && !f.vote(a,2);
        assert f.setReady(b,true);
        f.tick(2,maps,rng);
        assert f.phase()==VOTING && f.seconds(2)==20;
        assert !f.vote(bot,2) && !f.vote(a,1);
        assert f.vote(a,2) && f.vote(a,7) && f.count(2)==0 && f.count(7)==1;
        assert f.vote(b,7);
        f.tick(3,List.of(),rng);
        assert f.phase()==COPYING && f.selected()==7;
        f.copied(80);
        f.tick(179,List.of(),rng);
        assert f.phase()==COUNTDOWN;
        assert f.setReady(b,false) && f.phase()==WAITING && f.mine(a)==0;
        f.setReady(b,true);
        f.tick(200,maps,rng);
        f.tick(600,List.of(),rng);
        assert f.phase()==COPYING && maps.contains(f.selected());
        f.sync(new RoomFlow.Roster(Map.of(0,b,5,a),Set.of(a,b),rules));
        assert f.phase()==WAITING && !f.ready(a);
        f.setReady(a,true);f.setReady(b,true);
        f.tick(700,List.of(5),rng);
        assert f.phase()==COPYING && f.selected()==5;
        f.copied(710);
        f.tick(810,List.of(),rng);
        assert f.phase()==PLAYING && !f.setReady(b,false);
        var local=new RoomScope.Local<>(ArrayList<String>::new);
        var old=RoomScope.enter(new RoomScope());
        try {
            local.get().add("first");
            var first=RoomScope.enter(new RoomScope());
            assert local.get().isEmpty();
            local.get().add("second");
            RoomScope.enter(first);
            assert local.get().equals(List.of("first"));
        } finally {RoomScope.enter(old);}
    }
}
