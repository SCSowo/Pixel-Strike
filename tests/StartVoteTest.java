package io.github.scsowo.pixelstrike.demo;

import java.util.*;

public class StartVoteTest {
    public static void main(String[] args) {
        UUID a=UUID.randomUUID(), b=UUID.randomUUID(), c=UUID.randomUUID(), d=UUID.randomUUID();
        var room=new StartVote.Room(Map.of(0,a,1,b,2,c,3,d),Set.of(a,b,c,d));
        var ballot=new StartVote(null,room,100);
        assert room.required()==3;
        assert !ballot.vote(UUID.randomUUID(),1);
        assert !ballot.vote(a,0) && !ballot.vote(a,9);
        assert !ballot.vote(a,1) && !ballot.vote(a,1);
        assert ballot.count(1)==1;
        assert !ballot.vote(b,1) && !ballot.vote(c,2) && !ballot.vote(d,2);
        assert ballot.vote(d,1);
        assert ballot.count(2)==1 && ballot.count(1)==3;
        assert !ballot.expired(999) && ballot.expired(1000);
        assert new StartVote.Room(room.seats(),Set.of(a,b,c)).required()==2;
        assert new StartVote.Room(room.seats(),Set.of(a)).required()==1;
    }
}
