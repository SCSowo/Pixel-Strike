package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.RoundClock;
import net.minecraft.nbt.CompoundTag;

/** Part 0 = match, 1/2 = regulation halves, 3 = overtime. Round numbers are one-based. */
final class ReviewStats {
    static final int OT=3;
    // Team A starts on attack. The archive stores the final side of each
    // player and the scores after RoundClock.switchSides exchanged the totals.
    enum Team {
        A,B;
        String label() {return "Team "+name();}

        boolean attacking(CompoundTag game,int number) {
            boolean swapped=!game.getBoolean("solo") && RoundClock.swappedForRound(number);
            return (this==A)^swapped;
        }
    }

    private static int length(CompoundTag game) {
        String history=game.getString("history");
        return history.isEmpty()?game.getInt("ct")+game.getInt("t"):history.length();
    }

    private static boolean finalAttack(CompoundTag game,Team team) {
        // A surrender during a side switch can share the previous round's score.
        if(game.contains("swapped")) return (team==Team.A)!=game.getBoolean("swapped");
        return team.attacking(game,length(game));
    }
    static boolean overtime(CompoundTag game) {
        // Unmarked 13:12 archives used round 25 as the regulation decider.
        return !game.getBoolean("solo") && (game.getBoolean("overtime") || length(game)>RoundClock.REGULATION+1);
    }
    static boolean draw(CompoundTag game) {
        return !game.getBoolean("solo") && game.getInt("surrenderedBy")==0
                && RoundClock.draw(game.getInt("t"),game.getInt("ct"));
    }
    static Team team(CompoundTag game,CompoundTag row) {
        return row.getBoolean("attack")==finalAttack(game,Team.A)?Team.A:Team.B;
    }

    static boolean won(CompoundTag game,CompoundTag row) {
        Team team=team(game,row);
        int loser=game.getInt("surrenderedBy");
        if(loser!=0) return team!=(loser==1?Team.A:Team.B);
        return score(game,team,0,0)>score(game,team==Team.A?Team.B:Team.A,0,0);
    }

    static int stat(CompoundTag game,CompoundTag row,int part,int round,int index) {
        if(round==0 && part>=2 && overtime(game)) {
            var values=row.getIntArray("rounds");
            int offset=5*(RoundClock.REGULATION-1)+index;
            if(offset>=values.length) return 0;
            int regulation=values[offset];
            return part==OT?stat(row,0,0,index)-regulation:regulation-stat(row,1,0,index);
        }
        return stat(row,part,round,index);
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

    static int score(CompoundTag game,Team team,int part,int round) {
        if(round==0 && part==0) return game.getInt(finalAttack(game,team)?"t":"ct");
        var history=game.getString("history");
        if(history.isEmpty()) return -1;
        int from=round>0?0:part==OT?RoundClock.REGULATION:part==2?RoundClock.HALF:0;
        int end=round>0?round:part==1?RoundClock.HALF:history.length();
        if(round==0 && part==2 && overtime(game)) end=Math.min(end,RoundClock.REGULATION);
        int wins=0;
        for(int i=from;i<Math.min(end,history.length());i++)
            if(attackWon(history.charAt(i))==team.attacking(game,i+1)) wins++;
        return wins;
    }

    // Pixel Strike rating, in hundredths. At equal kills and deaths, 75 damage,
    // 0.2 assists and 0.1 MVP per round give 1.00. Round only after aggregating.
    static int rating(CompoundTag game,CompoundTag row,int part,int round) {
        int count=length(game);
        if(round>0) {
            if(round>count || row.getIntArray("rounds").length<5*round) return -1;
            count=1;
        } else {
            if(row.getIntArray("total").length!=5 || part!=0 && row.getIntArray("half").length!=5) return -1;
            if(part==1) count=Math.min(count,RoundClock.HALF);
            if(part>=2 && overtime(game)) {
                if(row.getIntArray("rounds").length<5*RoundClock.REGULATION) return -1;
                count=part==OT?count-RoundClock.REGULATION:RoundClock.HALF;
            } else if(part==2) count-=RoundClock.HALF;
            else if(part==OT) return -1;
        }
        if(count<=0) return -1;
        int kills=stat(game,row,part,round,0),deaths=stat(game,row,part,round,1);
        int assists=stat(game,row,part,round,2),damage=stat(game,row,part,round,3),mvp=stat(game,row,part,round,4);
        double points=50.0*(kills-deaths)+30.0*assists+.4*damage+40.0*mvp;
        return (int)Math.max(0,Math.round(60+points/count));
    }

    static String displayRating(int value) {
        return value<0?"-":value/100+"."+(value%100<10?"0":"")+value%100;
    }
}
