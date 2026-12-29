package io.github.scsowo.pixelstrike.demo;

import java.util.Arrays;
import java.util.UUID;

/** Each page keeps the same five T and five CT slot IDs, even during a mode change. */
public final class MatchSeats {
    private MatchSeats() {}
    public static final int COMPETITIVE=5, CASUAL=10;
    public static final int PAGE=COMPETITIVE*2;

    /** Inverse of number() for zero-based rows in a single team column. */
    public static int index(int side,int row) {
        return row/COMPETITIVE*PAGE+side*COMPETITIVE+row%COMPETITIVE;
    }
    public static boolean attacker(int slot) {return slot%PAGE<COMPETITIVE;}
    public static int number(int slot) {return slot/PAGE*COMPETITIVE+slot%COMPETITIVE+1;}

    static UUID[] resize(UUID[] seats,int size) {
        if(size!=COMPETITIVE && size!=CASUAL) return null;
        return resize(seats,size,size);
    }

    static boolean allowed(int seat,int t,int ct) {
        return seat>=0 && seat<PAGE*2 && number(seat)<=(attacker(seat)?t:ct);
    }

    static UUID[] resize(UUID[] seats,int t,int ct) {
        if(t<1 || t>CASUAL || ct<1 || ct>CASUAL) return null;
        var next=Arrays.copyOf(seats,Math.max(t,ct)>COMPETITIVE ? PAGE*2 : PAGE);
        // Preserve seat IDs. Move overflow into holes on its own side, or reject the entire resize.
        for(int i=0;i<seats.length;i++) {
            if(seats[i]==null || allowed(i,t,ct)) continue;
            int slot=0;
            while(slot<next.length && (attacker(slot)!=attacker(i) || !allowed(slot,t,ct) || next[slot]!=null)) slot++;
            if(slot==next.length) return null;
            if(i<next.length) next[i]=null;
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
