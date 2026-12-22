package io.github.scsowo.pixelstrike.demo;

final class BotRules {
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
