package io.github.scsowo.pixelstrike.demo;

public final class KitRules {
    public record Supply(int size,int reserve) {
        public int remaining(int before,int after) {
            return Math.max(0,Math.min(after,before));
        }
    }
    private static Supply magazines(int size,int spares) {
        return new Supply(size,size*spares);
    }
    public static Supply supply(String key) {
        return switch(key) {
            case CompetitiveGuns.AK,CompetitiveGuns.M4 -> CompetitiveGuns.get(key).supply();
            case "tacz:glock_17" -> magazines(20,3);
            case "tacz:m1911","tacz:cz75" -> magazines(12,2);
            case "tacz:deagle" -> magazines(7,3);
            case "tacz:ump45" -> magazines(25,3);
            case "tacz:hk_mp5a5","tacz:ak47","tacz:aug" -> magazines(30,3);
            case "tacz:p90" -> magazines(50,2);
            case "tacz:m4a1" -> magazines(30,4);
            case "tacz:ai_awp" -> magazines(5,2);
            default -> null;
        };
    }
    static final class Armor {
        int points;
        boolean helmet;
        int price(boolean full) {
            if (points==100) return full && !helmet ? 350 : 0;
            return full && !helmet ? 1000 : 650;
        }
        void equip(boolean full) { points=100; helmet|=full; }
        float absorb(float amount,boolean head) {
            if(points<=0 || amount<=0 || head && !helmet) return amount;
            float saved=Math.min(points/2.5f,amount*.35f);
            wear((int)Math.ceil(saved*2.5f));
            return amount-saved;
        }
        void wear(int amount) {
            points=Math.max(0,points-amount);
            if(points==0) helmet=false;
        }
    }
}
