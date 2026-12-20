package io.github.scsowo.pixelstrike.demo;

/** Damage uses the same 100-point scale as the combat report. */
final class KnifeRules {
    private KnifeRules() {}

    record Swing(long tick,boolean stab) {
        boolean ready(long now) {return now-tick>=(stab?20:10);}
        boolean combo(long now) {return !stab && now-tick<=20;}
    }

    // Direction from attacker to victim, projected onto the victim's horizontal forward axis.
    static boolean behind(double dx,double dz,float yaw) {
        double length=Math.hypot(dx,dz);
        if(length<.01) return false;
        double angle=Math.toRadians(yaw);
        return (dz*Math.cos(angle)-dx*Math.sin(angle))>.475*length;
    }

    record Hit(int points,int wear) {
        float health(float maxHealth) {return points*maxHealth/100f;}
    }

    static Hit hit(boolean stab,boolean back,boolean combo,int armor) {
        int raw=stab?(back?180:65):back?90:combo?25:40;
        int protectedDamage=stab?(back?153:55):back?76:combo?21:34;
        int saved=Math.min(raw-protectedDamage,Math.max(0,armor)*2);
        return new Hit(raw-saved,(saved+1)/2);
    }
}
