package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.phys.Vec3;

/** Round decisions use public outcomes and friendly equipment only. */
final class BotTactics {
    enum Buy { PISTOL, ECO, HALF, FULL, FORCE }

    static Buy buy(int members,int ready,int average,boolean pistol,boolean decisive) {
        if(pistol) return Buy.PISTOL;
        if(decisive) return Buy.FORCE;
        if(members==0 || ready*2>=members) return Buy.FULL;
        return average<2600?Buy.ECO:Buy.HALF;
    }

    static int budget(Buy plan,int cash,int losses,boolean attacker) {
        if(plan!=Buy.ECO && plan!=Buy.HALF) return cash;
        int reserve=Math.max(0,(attacker?3900:4400)-(1400+500*losses));
        return Math.min(plan==Buy.ECO?500:1900,Math.max(0,cash-reserve));
    }

    // One first contact per opponent per round, shared by observers on the same side.
    static final class Contacts {
        private final java.util.Set<java.util.UUID> seen=new java.util.HashSet<>();
        private int balance;
        private double trend;
        private int fastRounds;
        private boolean rushed;
        void earlyContact() { rushed=true; }
        boolean expectRush() {return fastRounds>=2;}
        void see(java.util.UUID opponent,boolean b) {
            if(seen.add(opponent)) balance+=b?1:-1;
        }
        void round(boolean reset) {
            trend=reset?0:trend*.65+Integer.signum(balance);
            fastRounds=reset?0:Math.max(0,Math.min(3,fastRounds+(rushed?1:-1)));
            rushed=false;
            seen.clear();
            balance=0;
        }
        boolean chooseB(boolean attacking,int roll) {
            int bias=(int)Math.round(Math.min(30,Math.abs(trend)*12)*Math.signum(trend));
            return roll<50+(attacking?-bias:bias);
        }
    }

    static boolean fake(int ticks,int duration,int ct,int t,boolean recent,int roll) {
        return ct>=1 && ct<=2 && t>=1 && t<=2 && ticks>duration+70
                && roll<(recent?65:25);
    }

    static boolean waitAfterTap(int ticks,int duration,int enemies,int remainingWait) {
        return enemies>0 && remainingWait>0 && ticks>duration+remainingWait+20;
    }

    enum Side { NONE,A,B }
    enum Route { DIRECT,SPLIT,FAKE,LURK,DEFAULT }
    enum Style { FAST,CONTROL,BALANCED }
    static int wing(Route plan,int index) {
        int rank=plan==Route.DEFAULT?index/2:index;
        return rank%2==0?1:-1;
    }
    static Route select(Style style,int count,boolean both,int roll) {
        if(!both || count<3) return Route.DIRECT;
        // Bias the distribution without cutting off a route at either end of the roll.
        if(style==Style.FAST) return roll<30?Route.DIRECT:attack(count,true,(roll-30)*100/70);
        if(style==Style.CONTROL) return roll>=75?Route.DEFAULT:attack(count,true,roll*100/75);
        return attack(count,both,roll);
    }
    private Side last=Side.NONE,prior=Side.NONE;
    private boolean stacked;

    void reset() {last=prior=Side.NONE;stacked=false;}

    Side defend(int count,int light,boolean both,boolean matchPoint,int roll,boolean coinB) {
        boolean repeated=last!=Side.NONE && last==prior;
        boolean eco=light*2>count;
        int chance=eco?(repeated?70:40):(repeated?25:0);
        boolean bet=both && !stacked && !matchPoint && count>=4 && roll<chance;
        stacked=bet;
        Side chosen=repeated?last:(coinB?Side.B:Side.A);
        prior=last;
        last=Side.NONE;
        return bet?chosen:Side.NONE;
    }

    void plant(Side site) {last=site;}

    static int anchors(int count) {return Math.max(1,count/4);}

    static Route attack(int count,boolean both,int roll) {
        if(count<3 || !both) return Route.DIRECT;
        if(roll<25) return Route.SPLIT;
        if(roll<45 && count>=4) return Route.FAKE;
        if(roll<60 && count>=4) return Route.LURK;
        if(roll<80) return Route.DEFAULT;
        return Route.DIRECT;
    }

    static int deadline(Route route) {
        return switch(route) {
            case DIRECT -> 0;
            case DEFAULT -> 240;
            case FAKE -> 340;
            case SPLIT -> 400;
            case LURK -> 520;
        };
    }

    static boolean canAssist(double distance,int progress,boolean busy,boolean carrier,boolean support) {
        return distance<=12*12 && progress==0 && !busy && !carrier && !support;
    }

    static Vec3 shoulder(Vec3 from,Vec3 target,int side) {
        var ahead=target.subtract(from).multiply(1,0,1).normalize();
        return from.add(ahead.scale(2)).add(-ahead.z*side*2,0,ahead.x*side*2);
    }

    static final double DEFUSE_REACH=4.5;

    static int reaction(int skill,int previous,int hidden,double facing) {
        int base=24-8*skill;
        double retained=Math.min(previous,base-3)*Math.max(0,1-hidden/90.0);
        return base-(int)Math.round(retained)+(int)Math.round(5*(1-facing));
    }

    static double defuseCost(double distance,boolean kit,boolean stalled,boolean inReach,boolean exposed) {
        return distance+(kit?0:12)+(stalled && !inReach?24:0)+(exposed?40:0);
    }

    static double threat(double distanceSq,double facing,boolean locked) {
        return Math.sqrt(distanceSq)*(locked?.72:1)+5*(1-facing);
    }

    static boolean canFinish(int ticks,boolean kit,int progress,double distance) {
        int needed=(kit?HoldClock.KIT_DURATION:HoldClock.DURATION)-progress;
        // The C4 clock decrements before testing completion. Give a nearby CT the full window.
        return ticks>needed+Math.max(0,distance-DEFUSE_REACH)*2;
    }

    static boolean save(int ticks,boolean kit,double distance,int allies,int enemies,int value) {
        int use=kit?HoldClock.KIT_DURATION:HoldClock.DURATION;
        return ticks<=use || (value>=2000 && enemies>=allies+2 && ticks<use+distance*3+50);
    }

    /** Hidden per-bot temperament. Only breaks ties between otherwise legal choices. */
    enum Personality { CONSERVATIVE, BALANCED, AGGRESSIVE }
    /** Hidden per-bot job. Preference, never a fixed weapon. */
    enum Role { RIFLE, ENTRY, SNIPER, LURKER }

    static Personality personality(int hash) { return Personality.values()[Math.floorMod(hash,3)]; }

    /** At most one sniper and one lurker per team; smaller teams stay rifle/entry. */
    static Role roleFor(int rank,int size) {
        if(size>=3 && rank==0) return Role.SNIPER;
        if(size>=4 && rank==1) return Role.LURKER;
        return rank%2==0?Role.ENTRY:Role.RIFLE;
    }

    /** Conservative bots leave earlier; aggressive ones cut the margin. */
    static int escapeLead(Personality personality) {
        return switch(personality) {
            case CONSERVATIVE -> 180;
            case BALANCED -> 140;
            case AGGRESSIVE -> 120;
        };
    }

    /** The caller supplies ticks available for work, excluding the detonation tick. */
    static boolean defuseSafe(double threat,int available,int need,int progress,boolean covered) {
        if(available<need) return false;
        if(threat==Double.POSITIVE_INFINITY) return true;
        if(threat<=6 || !covered) return false;
        return available-need<=20 || progress>0 && need<=12;
    }

    /** What kind of gun the enemy was last heard firing. */
    enum GunKind { SNIPER, RIFLE, SMG, SHOTGUN, PISTOL, OTHER }
    /** How to leave cover for the next fight. */
    enum Maneuver { NONE, SHOULDER, JUMP, WIDE }

    static Maneuver maneuver(GunKind gun,float aggression,int roll) {
        int shoulder,jump,wide;
        switch(gun) {
            case SNIPER -> {shoulder=55;jump=5;wide=10;}
            case RIFLE -> {shoulder=35;jump=25;wide=20;}
            case SMG -> {shoulder=30;jump=15;wide=10;}
            case SHOTGUN -> {shoulder=25;jump=10;wide=5;}
            case PISTOL -> {shoulder=25;jump=20;wide=20;}
            default -> {shoulder=30;jump=20;wide=15;}
        }
        int a=Math.round(Math.max(-1f,Math.min(1f,aggression))*10f);
        jump=Math.max(0,jump+Math.max(-5,Math.min(10,a)));
        wide=Math.max(0,wide+Math.max(-5,Math.min(15,a)));
        int total=shoulder+jump+wide;
        if(roll<0) roll=0;
        if(roll>=total) return Maneuver.NONE;
        if(roll<shoulder) return Maneuver.SHOULDER;
        if(roll<shoulder+jump) return Maneuver.JUMP;
        return Maneuver.WIDE;
    }
}
