package io.github.scsowo.pixelstrike.demo;

import static io.github.scsowo.pixelstrike.demo.RoundClock.Outcome.*;

final class Wallet {
    record Receipt(String key,int paid,java.util.UUID token,int previousArmor,boolean previousHelmet,
                   int points,boolean helmet) {
        boolean equipment() {return token!=null;}
        boolean intact(KitRules.Armor armor) {
            return !equipment() && armor!=null && armor.points==points && armor.helmet==helmet;
        }
    }
    boolean lostWeapons;
    final java.util.Deque<Receipt> purchases=new java.util.ArrayDeque<>();
    void purchased(String key,int price,java.util.UUID token,int before,boolean helmet,KitRules.Armor armor) {
        purchases.addFirst(new Receipt(key,price,token,before,helmet,armor.points,armor.helmet));
        cash-=price;
    }
    boolean refund(Receipt receipt,KitRules.Armor armor) {
        if(!receipt.equipment() && (!receipt.intact(armor) ||
                purchases.stream().filter(x->!x.equipment()).findFirst().orElse(null)!=receipt)) return false;
        if(!purchases.remove(receipt)) return false;
        if(!receipt.equipment()) {
            armor.points=receipt.previousArmor;
            armor.helmet=receipt.previousHelmet;
        }
        credit(receipt.paid);
        return true;
    }
    int cash;
    private int losses=1;
    Wallet() {this(false);}
    Wallet(boolean overtime) {cash=overtime?10_000:800;}
    int lossLevel() {return losses;}
    void credit(int amount) { cash=Math.max(0,Math.min(16000,cash+amount)); }
    static int reward(String key) {
        return switch(key) {
            case CompetitiveGuns.AK,CompetitiveGuns.M4 -> CompetitiveGuns.get(key).rules().reward();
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
    private static final int LIVE_BUY=400;
    static final int BUY_TICKS=RoundClock.PREP+LIVE_BUY;
    static int window(RoundClock clock) {
        return switch(clock.phase) {
            case READY -> clock.remaining+LIVE_BUY;
            case LIVE -> Math.max(0,clock.remaining-RoundClock.PLAY+LIVE_BUY);
            default -> 0;
        };
    }
}
