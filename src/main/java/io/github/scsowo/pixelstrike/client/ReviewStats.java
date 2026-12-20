package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.RoundClock;
import net.minecraft.nbt.CompoundTag;

/** Part 0 = match, 1/2 = halves. Round numbers are one-based, zero means no filter. */
final class ReviewStats {
    static boolean attack(CompoundTag row,int part,int round) {
        return row.getBoolean("attack") ^ (round>0 ? round<=RoundClock.HALF : part==1);
    }
    static int stat(CompoundTag row,int part,int round,int index) {
        if(round>0) {
            var values=row.getIntArray("rounds");
            int offset=5*(round-1)+index;
            if(offset>=values.length) return 0;
            return values[offset]-(round==1?0:values[offset-5]);
        }
        var total=row.getIntArray("total");
        var half=row.getIntArray("half");
        if(total.length!=5) return 0;
        if(part==0 || half.length!=5) return total[index];
        return part==1?half[index]:total[index]-half[index];
    }
    static boolean attackWon(char reason) {return reason=='T' || reason=='B';}

    static int score(CompoundTag game,boolean attack,int part,int round) {
        var history=game.getString("history");
        if(round==0 && part==0) return game.getInt(attack?"t":"ct");
        if(history.isEmpty()) return -1;
        int from=round==0 && part==2?RoundClock.HALF:0;
        int end=round>0?round:part==1?RoundClock.HALF:history.length();
        int wins=0;
        for(int i=from;i<Math.min(end,history.length());i++) {
            boolean swapped=round>RoundClock.HALF && i<RoundClock.HALF;
            if((attackWon(history.charAt(i))^swapped)==attack) wins++;
        }
        return wins;
    }
}
