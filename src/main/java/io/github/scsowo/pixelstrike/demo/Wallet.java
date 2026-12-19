package io.github.scsowo.pixelstrike.demo;

import static io.github.scsowo.pixelstrike.demo.RoundClock.Outcome.*;

final class Wallet {
    int cash=800;
    private int losses=1;
    void credit(int amount) { cash=Math.max(0,Math.min(16000,cash+amount)); }
    static int reward(String key) {
        return switch(key) {
            case "knife" -> 1500;
            case "tacz:ump45","tacz:hk_mp5a5" -> 600;
            case "tacz:ai_awp","tacz:cz75" -> 100;
            default -> 300;
        };
    }
    void finish(boolean win,RoundClock.Outcome result,boolean t,boolean alive,int ctKills) {
        int amount=win ? (result==DEFUSED || result==EXPLODED ? 3500 : 3250) : 1400+500*losses;
        if(!win && t && result==TIME && alive) amount=0;
        if(!win && t && result==DEFUSED) amount+=600;
        if(!t) amount+=50*ctKills;
        credit(amount);
        losses=win ? Math.max(0,losses-1) : Math.min(4,losses+1);
    }
    static int window(RoundClock clock) {
        return switch(clock.phase) {
            case READY -> clock.remaining+400;
            case LIVE -> Math.max(0,clock.remaining-RoundClock.PLAY+400);
            default -> 0;
        };
    }
}