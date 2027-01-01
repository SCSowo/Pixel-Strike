package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import static io.github.scsowo.pixelstrike.demo.RoomFlow.Phase.*;

public class RoomFlowTest {
    public static void main(String[] args) {
        var a=UUID.randomUUID();var b=UUID.randomUUID();var bot=UUID.randomUUID();
        var mode=DefusalMode.INSTANCE;
        var rules=new RoomFlow.Rules(mode.id(),"competitive",5,5,mode.options(Map.of(0,a,1,bot,5,b)));
        var lineup=new RoomFlow.Roster(Map.of(0,a,1,bot,5,b),Set.of(a,b),rules);
        var f=new RoomFlow();
        f.sync(lineup);
        assert !f.setReady(bot,true);
        assert f.setReady(a,true);
        assert !f.begin(1,"competitive");
        assert f.setReady(b,true);
        f.tick(100000);
        assert f.phase()==SELECTING && !f.locked() && f.selected()==0;
        assert !f.begin(0,"casual") && !f.begin(33,"unknown");
        assert f.begin(7,"casual") && f.selected()==7 && "casual".equals(f.preset());
        assert !f.begin(1,"competitive") && !f.setReady(a,true);
        f.copied(80);
        f.tick(179);
        assert f.phase()==COUNTDOWN;
        assert f.setReady(b,false) && f.phase()==WAITING && f.selected()==0;
        assert !f.begin(3,"competitive");
        f.setReady(b,true);
        f.sync(new RoomFlow.Roster(Map.of(0,b,5,a),Set.of(a,b),rules));
        assert f.phase()==WAITING && !f.ready(a);
        f.setReady(a,true);f.setReady(b,true);
        assert f.begin(5,"competitive");
        f.copied(710);
        f.tick(810);
        assert f.phase()==PLAYING && !f.setReady(b,false);
        var seats=new HashMap<Integer,UUID>();
        for(int i:new int[]{0,1,2,3,4,5,10}) seats.put(i,UUID.randomUUID());
        f.reset();
        f.sync(new RoomFlow.Roster(seats,Set.of(seats.get(0)),new RoomFlow.Rules(mode.id(),"casual",10,10,mode.options(seats))));
        assert f.setReady(seats.get(0),true);
        assert !f.begin(1,"competitive") && f.begin(1,"casual");
        // A single participant, no sides, a different preset and a high map ID.
        f.reset();
        f.sync(new RoomFlow.Roster(Map.of(91,a),Set.of(a),new RoomFlow.Rules("test:solo","trial",1,0,Set.of("trial"))));
        assert f.setReady(a,true) && !f.begin(1,"competitive") && f.begin(9001,"trial");
        assert f.setReady(a,false) && f.preset()==null;
        assert mode.options(Map.of(0,a)).isEmpty();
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
