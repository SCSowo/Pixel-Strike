package io.github.scsowo.pixelstrike.demo;

import java.util.Arrays;
import java.util.UUID;

/** Each page keeps the same five T and five CT slot IDs, even during a mode change. */
public final class MatchSeats {
    private MatchSeats() {}
    public static final int COMPETITIVE=5, CASUAL=10;
    public static final int PAGE=COMPETITIVE*2;

    public static boolean attacker(int slot) {return slot%PAGE<COMPETITIVE;}
    public static int number(int slot) {return slot/PAGE*COMPETITIVE+slot%COMPETITIVE+1;}

    static UUID[] resize(UUID[] seats,int size) {
        if(size!=COMPETITIVE && size!=CASUAL) return null;
        var next=Arrays.copyOf(seats,size*2);
        // Keep occupied first-page seats stable. Move overflow into holes on its own side.
        for(int i=next.length;i<seats.length;i++) {
            if(seats[i]==null) continue;
            int slot=0;
            while(slot<next.length && (attacker(slot)!=attacker(i) || next[slot]!=null)) slot++;
            if(slot==next.length) return null;
            next[slot]=seats[i];
        }
        return next;
    }

    static void swap(UUID[] seats) {
        for(int i=0;i<seats.length;i++) if(attacker(i)) {
            var old=seats[i];
            seats[i]=seats[i+COMPETITIVE];
            seats[i+COMPETITIVE]=old;
        }
    }
}
