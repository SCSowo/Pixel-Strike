package io.github.scsowo.pixelstrike.demo;

import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.world.phys.Vec3;

/** One side's rough contact map. No entity references, live tracking or disk storage. */
final class BotAngles {
    static final int LIMIT=48;
    private static final class Contact {
        final Vec3 feet;
        long last;
        double heat;
        Contact(Vec3 feet,long now) {this.feet=feet;last=now;heat=1;}
    }
    private final ArrayList<Contact> cells=new ArrayList<>();

    void round(boolean reset) {
        if(reset) cells.clear();
        else cells.removeIf(c -> (c.heat*=.65)<.25);
    }

    void seen(Vec3 feet,long now) {
        for(var c:cells) {
            if(Math.abs(c.feet.y-feet.y)>1.8 || c.feet.distanceToSqr(feet)>16) continue;
            // A stack of teammates watching the same peek counts as one contact.
            if(now-c.last>=60) {
                c.heat=Math.min(5,c.heat+1);
                c.last=now;
            }
            return;
        }
        if(cells.size()>=LIMIT) cells.remove(cells.stream()
                .min(Comparator.comparingDouble((Contact c)->c.heat).thenComparingLong(c->c.last)).orElseThrow());
        cells.add(new Contact(new Vec3(Math.floor(feet.x)+.5,feet.y,Math.floor(feet.z)+.5),now));
    }

    Vec3 approach(Vec3 from,Vec3 toward) {
        Vec3 best=null;
        double highest=0;
        var axis=toward.subtract(from).multiply(1,0,1).normalize();
        for(var c:cells) {
            var delta=c.feet.subtract(from);
            double d=delta.lengthSqr();
            if(d<16 || d>24*24 || Math.abs(delta.y)>5) continue;
            double forward=axis.dot(delta.normalize());
            if(forward<.15) continue;
            double weight=c.heat*(.6+forward)/(1+d/196);
            if(weight>highest) {highest=weight;best=c.feet;}
        }
        return best;
    }

    // Reward a second line of fire across the same doorway, not two guns in one lane.
    static double crossfire(Vec3 feet,Vec3 mate,Vec3 entry) {
        var a=feet.subtract(entry).multiply(1,0,1);
        var b=mate.subtract(entry).multiply(1,0,1);
        if(a.lengthSqr()<4 || b.lengthSqr()<4) return 0;
        double cos=a.normalize().dot(b.normalize());
        return cos<-.65 ? -6 : cos>.92 ? -5 : 9*(1-Math.abs(cos));
    }

    static boolean aligned(float head,float pitch,float targetYaw,float targetPitch) {
        return Math.abs(net.minecraft.util.Mth.wrapDegrees(targetYaw-head))<=5
                && Math.abs(targetPitch-pitch)<=5;
    }

    static double postBonus(boolean seesEntry,boolean hiddenOnApproach,int walls,double crossfire) {
        if(!seesEntry) return 0;
        return 9+crossfire+(hiddenOnApproach && walls>0?11:0);
    }
}
