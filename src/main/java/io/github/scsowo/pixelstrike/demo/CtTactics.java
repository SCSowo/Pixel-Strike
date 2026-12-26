package io.github.scsowo.pixelstrike.demo;

import static io.github.scsowo.pixelstrike.demo.BotTactics.Role;

/** Decisions depend on friendly equipment, timers and reported contacts, never hidden opponents. */
final class CtTactics {
    private CtTactics() {}

    static int rotations(int home,int alive,boolean sound) {
        if(home<1 || alive<1) return 0;
        if(sound) return home>1?1:0;
        // The final surviving defender can still rotate after a confirmed death.
        return alive==1?1:home-1;
    }

    static double rotateCost(Role role,double distance) {
        return distance+switch(role) {
            case ENTRY -> -5;
            case LURKER -> -3;
            case RIFLE -> 0;
            case SNIPER -> 9;
        };
    }

    static double cost(Role role,boolean current,double distance,boolean kit,boolean delayed,
                       boolean reachable,boolean engaged) {
        // Prefer to leave a sniper covering an approach and the entry player clearing it.
        int job=switch(role) {
            case RIFLE -> 0;
            case LURKER -> 1;
            case ENTRY -> 3;
            case SNIPER -> 6;
        };
        return BotTactics.defuseCost(distance,kit,delayed,reachable,engaged)
                +job-(reachable?6:0)-(current?4:0);
    }

    static boolean smoke(int left,int duration,int fuse,double distance) {
        // Throw while moving in. Never spend the last available ticks waiting for the cloud.
        return distance>=4 && distance<=20 && left>fuse+10
                && left>duration+12+Math.max(0,distance-4)*3 && left<=duration+140;
    }

    static boolean group(int left,int duration,double distance,double backup,boolean contact) {
        return contact && distance>=5 && distance<=12 && backup>distance+2 && backup<=distance+7
                && left>duration+distance*3+70;
    }
}
