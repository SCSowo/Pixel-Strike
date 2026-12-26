package io.github.scsowo.pixelstrike.demo;

/** A single chance on initial contact, never a reroll on each combat tick. */
final class BotKnife {
    private BotKnife() {}

    static boolean attempt(int seen,int roll) {return seen==1 && roll==0;}

    static boolean approach(double dx,double dy,double dz,float bodyYaw,float headYaw,double facing) {
        return dx*dx+dy*dy+dz*dz<=16 && Math.abs(dy)<=1 && facing>=.8
                && KnifeRules.behind(dx,dz,bodyYaw) && KnifeRules.behind(dx,dz,headYaw);
    }

    static int drawTicks(int reaction) {return Math.max(6,reaction);}
}
