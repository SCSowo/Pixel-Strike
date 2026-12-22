package io.github.scsowo.pixelstrike.demo;

final class BotRules {
    /** One call per round, shared by all attackers. Never commit to the same site three times. */
    static final class AttackPlan {
        private boolean b;
        private int streak;
        boolean choose(boolean newHalf,boolean rollB) {
            if(newHalf) streak=0;
            boolean next=streak>=2 ? !b : rollB;
            streak=next==b ? streak+1 : 1;
            return b=next;
        }
    }

    static double postScore(boolean visible,int walls,double spacing,double range,boolean planted) {
        double cover=walls>=2 ? 14 : walls==1 ? 6 : 0;
        return (visible ? 60 : 0)+cover+Math.min(8,spacing)*2
                -Math.max(0,4-spacing)*10-Math.abs(range-(planted?8:5));
    }

    static boolean inView(double forward,boolean tracking) {
        return forward>=(tracking?.17:.5);
    }
    static boolean linedUp(double forward) {return forward>=.985;}
    static double recoveryCost(double distance,double height,boolean stalled) {
        return distance+Math.abs(height)*2+(stalled?1000:0);
    }
    static int memory(int now,double radius,int loudUntil) {
        if(radius<20 && now<loudUntil) return 0;
        return now+(radius>=20?100:45);
    }
    static double upgrade(int current,int candidate,boolean pistol,boolean armed,double distance) {
        if(candidate<=current || distance>12 || pistol && armed) return 0;
        return (candidate-current)/(1+distance);
    }
}
