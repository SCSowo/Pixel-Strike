package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import static io.github.scsowo.pixelstrike.demo.BotTactics.Route;

/** Per-round team information. Observations expire and contain no live enemy references. */
final class BotCommand {
    private record Report(boolean b,int time) {}
    private final Map<UUID,Report> contacts=new HashMap<>();
    private final Deque<Report> losses=new ArrayDeque<>();
    private final int[] foothold={-200,-200};
    private int lastSwitch=-400,pressureSince=-1,carrierSince=-1,blockedUntil=-1;
    private int arrived=-1,go=-1;
    private boolean targetB;
    private int rotations;

    void reset(boolean b) {
        targetB=b;
        contacts.clear();
        losses.clear();
        Arrays.fill(foothold,-200);
        lastSwitch=-400;
        rotations=0;
        pressureSince=carrierSince=arrived=go=blockedUntil=-1;
    }
    void seen(UUID id,boolean b,int now) {contacts.put(id,new Report(b,now));}
    void down(boolean b,int now) {losses.addLast(new Report(b,now));}
    void clearLane(boolean b,int now) {foothold[b?1:0]=now;}
    void blocked(int now) {blockedUntil=now+100;}
    int defenders(boolean b,int now) {
        contacts.values().removeIf(r->now-r.time>100);
        int count=0;
        for(var report:contacts.values()) if(report.b==b) count++;
        return count;
    }

    // An actual carrier's sustained movement takes precedence over the opening call.
    boolean rotate(int now,int remaining,double otherDistance,boolean human,boolean headsElsewhere,
                   boolean sealed,boolean committed) {
        if(committed) {pressureSince=carrierSince=-1;return false;}
        if(human && headsElsewhere) {
            if(carrierSince<0) carrierSince=now;
        } else carrierSince=-1;
        while(!losses.isEmpty() && now-losses.peekFirst().time>140) losses.removeFirst();
        int here=defenders(targetB,now),other=defenders(!targetB,now);
        int died=0;
        for(var loss:losses) if(loss.b==targetB) died++;
        boolean open=now-foothold[targetB?0:1]<=60 && other==0;
        int pressure=here-other+died+(sealed?2:0)+(open?1:0);
        if(pressure>=3 && (here>0 || died>0 || sealed)) {
            if(pressureSince<0) pressureSince=now;
        } else pressureSince=-1;
        boolean blocked=now<blockedUntil;
        if(human) {
            if(carrierSince<0 || now-carrierSince<20 || now-lastSwitch<80) return false;
        } else {
            if(rotations>=2 || now-lastSwitch<240 || remaining<=110+otherDistance*5) return false;
            if(!blocked && (pressureSince<0 || now-pressureSince<30)) return false;
        }
        targetB=!targetB;
        lastSwitch=now;
        rotations++;
        blockedUntil=pressureSince=carrierSince=arrived=go=-1;
        return true;
    }

    // The group never waits indefinitely for a delayed flank, missing utility or a dead teammate.
    void assemble(int now,int remaining,int alive,int ready,boolean breach,int flashAt) {
        if(go>=0 && now>=go) return;
        if(ready==0 && arrived<0) return;
        if(arrived<0) arrived=now;
        if(breach || alive<=1 || remaining<200) {go=now;return;}
        if(flashAt>now) go=Math.min(arrived+64,flashAt);
        else if(go<0 && (ready>=Math.min(3,alive) || now-arrived>=40)) go=now+6;
    }
    boolean waitForTeam(int now,boolean carrier,boolean entry) {
        if(arrived<0 || now-arrived>=80) return false;
        return go<0 || now<go+(carrier?14:entry?0:5);
    }
    boolean executing(int now) {return go>=0 && now>=go;}

    static int giftBudget(int donor,int recipient,BotTactics.Buy plan) {
        if(recipient>=2000 || donor-recipient<1500) return 0;
        if(plan==BotTactics.Buy.FORCE) return Math.min(3500,donor);
        return plan==BotTactics.Buy.FULL?Math.max(0,Math.min(3200,donor-1400)):0;
    }

    /** Half-local outcome bias. Try an alternate opening after repeated failures. */
    static final class Playbook {
        private final EnumMap<Route,Integer> results=new EnumMap<>(Route.class);
        private Route last;
        void clear() {results.clear();last=null;}
        void finish(boolean won) {
            if(last!=null) results.merge(last,won?1:-1,(a,b)->Math.max(-3,Math.min(3,a+b)));
            last=null;
        }
        Route choose(Route candidate,Route alternate,int roll) {
            int gap=results.getOrDefault(alternate,0)-results.getOrDefault(candidate,0);
            return last=gap>0 && roll<Math.min(65,gap*16)?alternate:candidate;
        }
    }
}
