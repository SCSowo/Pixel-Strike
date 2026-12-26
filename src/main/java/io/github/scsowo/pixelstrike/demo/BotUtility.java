package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.demo.UtilityItem.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import java.util.*;

import static io.github.scsowo.pixelstrike.demo.UtilityItem.Kind.*;

/** Uses the match clock so pausing also freezes the preparation and throw recovery. */
final class BotUtility {
    private static final Kind[] ATTACK={HE,FIRE,FLASH};
    private static final int[] ELEVATIONS={0,12,-12,24,-25,36,48};
    private static final int[] BANKS={-25,25,-47,47};
    private static final int[] BANK_ELEVATIONS={0,12,-12};
    private int retryAt,readyAt,scanAt,attempt;
    private Kind failed;
    private int failedUntil;
    private Vec3 pressure,objective,turnFrom,breach,injury;
    private int heardAt,turnUntil,breachAt,injuryAt;

    void observe(LivingEntity visible,Vec3 heard) {
        pressure=heard;
        // Hurt animation, not a lookup of an unseen target's health or current position.
        if(visible!=null && visible.hurtTime>0) {
            injury=visible.position();
            injuryAt=RoundUtility.now();
        }
    }

    void heardObjective(Vec3 at) {
        objective=at;
        heardAt=RoundUtility.now();
    }

    static Vec3 onLine(Vec3 from,Vec3 to,Vec3 point) {
        var ray=to.subtract(from);
        if(ray.lengthSqr()<.001) return from;
        return from.lerp(to,Mth.clamp(point.subtract(from).dot(ray)/ray.lengthSqr(),0,1));
    }

    // A fake tap produces exactly the same short-lived cue as a real defuse.
    boolean deny(Guards.Guard bot) {
        int now=RoundUtility.now();
        if(objective==null || now-heardAt>30 || now-heardAt<5+Guards.number(bot.key)%6
                || bot.t!=DemoC4.isActive() || now<retryAt || now<readyAt || !RoundUtility.canThrow(bot)) return false;
        var bag=bot.loadout.utilities();
        var kind=denial(bag,RoundUtility.screened(bot,objective) || unavailable(FIRE),bot.distanceToSqr(objective));
        if(kind==null) return false;
        if(!throwAt(bot,kind,objective)) return false;
        objective=null;
        return true;
    }

    static Kind denial(EnumSet<Kind> bag,boolean smoke,double distanceSqr) {
        if(distanceSqr>34*34) return null;
        if(!smoke && bag.contains(FIRE) && distanceSqr>=clearance(FIRE)*clearance(FIRE)) return FIRE;
        return bag.contains(HE) && distanceSqr>=64?HE:null;
    }

    private boolean unavailable(Kind kind) {
        return failed==kind && RoundUtility.now()<failedUntil;
    }

    void prepareTurn(Vec3 at,int burst) {
        turnFrom=at;
        turnUntil=burst;
    }

    boolean turnAway(Guards.Guard bot) {
        int left=turnUntil-RoundUtility.now();
        if(turnFrom==null || left<=0 || left>7 || bot.distanceToSqr(turnFrom)>19*19) return false;
        var away=bot.getEyePosition().subtract(turnFrom);
        float yaw=(float)Math.toDegrees(Math.atan2(-away.x,away.z));
        bot.setYRot(Mth.approachDegrees(bot.getYRot(),yaw,40));
        bot.setYHeadRot(Mth.approachDegrees(bot.getYHeadRot(),yaw,40));
        bot.getLookControl().setLookAt(bot.getX()+away.x,bot.getEyeY(),bot.getZ()+away.z,40,30);
        return true;
    }

    boolean avoidFlash(Guards.Guard bot,int skill) {
        if(turnAway(bot)) return true;
        var threat=RoundUtility.incomingFlash(bot,3+skill*2);
        if(threat==null) return false;
        prepareTurn(threat.at(),RoundUtility.now()+threat.ticks());
        return turnAway(bot);
    }

    boolean coverBreach(Guards.Guard bot) {
        int age=RoundUtility.now()-breachAt;
        if(breach==null || age<0 || age>=16 || !RoundUtility.sees(bot,breach)
                || !RoundUtility.clearLine(bot,bot.getEyePosition(),breach)) return false;
        bot.getLookControl().setLookAt(breach.x,breach.y,breach.z,35,25);
        return true; // Normal sight and target selection still govern shooting.
    }

    static void buy(Wallet wallet,EnumSet<Kind> carried,EnumSet<Kind> selected) {
        for(var kind:selected) {
            if(wallet.cash>=kind.price && carried.add(kind)) wallet.credit(-kind.price);
        }
    }

    static double clearance(Kind kind) {
        return switch(kind) {
            case HE -> 8;
            case FIRE -> FlameSpread.RADIUS+2;
            case FLASH -> 19;
            case SMOKE -> 0;
        };
    }

    // Use both current positions and a short lead for teammates already moving into the area.
    static boolean unsafe(Kind kind,Vec3 end,Vec3 ally,Vec3 motion) {
        double radius=clearance(kind);
        if(radius==0) return false;
        double length=motion.length();
        var lead=length<.001 || length>1?Vec3.ZERO:motion.scale(Math.min(10,4/length));
        double t=lead.lengthSqr()<.001?0:Math.max(0,Math.min(1,end.subtract(ally).dot(lead)/lead.lengthSqr()));
        return end.distanceToSqr(ally.add(lead.scale(t)))<radius*radius;
    }

    private static boolean safe(Guards.Guard bot,Guards.Guard support,Kind kind,Vec3 end,List<LivingEntity> allies) {
        if(kind==SMOKE) return !RoundUtility.screened(bot,end);
        if(kind==FIRE && (RoundUtility.burning(end) || RoundUtility.screened(bot,end))) return false;
        for(var ally:allies) {
            var pos=kind==FLASH?ally.getEyePosition():ally.getBoundingBox().getCenter();
            var motion=ally.position().subtract(ally.xOld,ally.yOld,ally.zOld);
            if(!unsafe(kind,end,pos,motion)) continue;
            if(kind!=FLASH) return false;
            // Only the two coordinated bots can be told to turn. Never assume a human will.
            if(ally==bot || ally==support) continue;
            if(motion.lengthSqr()>.001 || RoundUtility.clearLine(bot,end,pos)) return false;
        }
        return true;
    }

    static Kind attack(EnumSet<Kind> carried,int index,double range) {
        for(int i=0;i<ATTACK.length;i++) {
            var kind=ATTACK[(index+i)%ATTACK.length];
            if(carried.contains(kind) && range>=clearance(kind) && range<=34) return kind;
        }
        return null;
    }

    // Screen the far end of an exposed line, keeping the approach and planting area clear.
    static Vec3 screen(Vec3 site,Vec3 lane) {
        var delta=lane.subtract(site);
        double distance=delta.horizontalDistance();
        return distance<4?null:site.lerp(lane,Math.min(1,9/distance));
    }

    private static Vec3 corner(Guards.Guard bot,Vec3 site,Vec3 lane) {
        var axis=lane.subtract(site).multiply(1,0,1).normalize();
        var level=(ServerLevel)bot.level();
        Vec3 best=null;
        int score=0;
        for(int side:new int[]{-1,1}) {
            var test=site.add(axis.scale(3)).add(-axis.z*side*4,0,axis.x*side*4);
            for(int y:new int[]{-1,0,-2}) {
                var point=RoundUtility.surface(level,BlockPos.containing(test).offset(0,y,0));
                if(point==null || !RoundDemo.arenaGlass(level,BlockPos.containing(point))
                        || RoundUtility.burning(point) || RoundUtility.smothered(point)) continue;
                var chest=point.add(0,1,0);
                int walls=0;
                for(int sign:new int[]{-1,1}) {
                    if(!RoundUtility.clearLine(bot,chest,chest.add(1.8*sign,0,0))) walls++;
                    if(!RoundUtility.clearLine(bot,chest,chest.add(0,0,1.8*sign))) walls++;
                }
                if(walls>score) {score=walls;best=point;}
                break;
            }
        }
        return best;
    }

    boolean execute(Guards.Guard bot,Vec3 site,Vec3 lane,boolean fake) {
        int now=RoundUtility.now();
        if(now<readyAt) return true;
        var bag=bot.loadout.utilities();
        if(!bot.t || site==null || bag.isEmpty() || now<retryAt || !RoundUtility.canThrow(bot)) return false;
        if(lane==null) lane=site.add(site.subtract(bot.position()).multiply(1,0,1).normalize().scale(7));
        var cover=fake?site:screen(site,lane);
        boolean smoked=cover!=null && RoundUtility.screened(bot,cover);
        if(bag.contains(SMOKE) && !unavailable(SMOKE) && cover!=null && !smoked && !RoundUtility.burning(cover)
                && !RoundUtility.obscured(site.add(0,1.5,0),lane.add(0,1.5,0)))
            return throwAt(bot,SMOKE,cover);
        if(!fake && bag.contains(FIRE) && !unavailable(FIRE)
                && (bot.role==BotTactics.Role.ENTRY || !bag.contains(FLASH) || unavailable(FLASH))) {
            var target=corner(bot,site,lane);
            if(target!=null) return throwAt(bot,FIRE,target);
        }
        return bag.contains(FLASH) && !unavailable(FLASH) && throwAt(bot,FLASH,site.add(0,1.6,0));
    }

    boolean act(Guards.Guard bot,Vec3 known,int skill) {
        int now=RoundUtility.now();
        if(now<readyAt) return true;
        var carried=bot.loadout.utilities();
        if(carried.isEmpty() || now<retryAt || !RoundUtility.canThrow(bot)) return false;
        int number=Guards.number(bot.key);
        if(objective!=null && now-heardAt<=30 && bot.t==DemoC4.isActive()) return false;
        // A CT can delay a heard rush without seeing through the doorway.
        if(!bot.t && !DemoC4.isActive() && known==null && pressure!=null && bot.goal!=null
                && pressure.distanceToSqr(bot.goal)<16*16 && bot.distanceToSqr(pressure)>64
                && bot.distanceToSqr(pressure)<28*28 && !RoundUtility.screened(bot,pressure)
                && !RoundUtility.burning(pressure)) {
            if(carried.contains(FIRE) && !unavailable(FIRE) && pressure.distanceToSqr(bot.goal)<10*10)
                return throwAt(bot,FIRE,pressure);
            if(carried.contains(SMOKE) && !unavailable(SMOKE)) {
                var screen=screen(bot.goal,pressure);
                if(screen!=null) return throwAt(bot,SMOKE,screen);
            }
        }
        if(known!=null) {
            // Only called when no enemy is actually visible: pre-nade/flash the last seen spot.
            double range=bot.position().distanceTo(known);
            if(carried.contains(HE) && range>=8 && range<=34) {
                var aim=known.add(0,1.5,0);
                var smoke=RoundUtility.blockingSmoke(bot,aim);
                if(smoke!=null && bot.distanceToSqr(smoke)>=64) {
                    if(!throwAt(bot,HE,smoke)) return false;
                    breach=aim;
                    breachAt=now+HE.fuse;
                    return true;
                }
                if(injury!=null && now-injuryAt<=65 && injury.distanceToSqr(known)<16)
                    return throwAt(bot,HE,known);
            }
            Kind kind=attack(carried,number+attempt++,range);
            if(kind==null) {retryAt=now+5;return false;}
            Vec3 target=kind==FLASH?known.add(0,1.6,0):known;
            return throwAt(bot,kind,target);
        }
        // Out of contact: smother fire or cover a planted C4 with smoke.
        if(!carried.contains(SMOKE) || now<scanAt) return false;
        scanAt=now+10+number%5;
        Vec3 target=RoundUtility.nearbyFire(bot);
        if(target==null) {
            if(bot.t || !DemoC4.isActive() || bot.distanceToSqr(DemoC4.center())>20*20
                    || !RoundUtility.sees(bot,DemoC4.center()) || RoundUtility.smothered(DemoC4.center())) return false;
            target=DemoC4.center();
        }
        return throwAt(bot,SMOKE,target);
    }

    boolean setup(Guards.Guard bot,Kind kind,Vec3 target) {
        int now=RoundUtility.now();
        if(now<readyAt || now<retryAt || !bot.loadout.utilities().contains(kind)
                || !RoundUtility.canThrow(bot)) return false;
        return throwAt(bot,kind,target);
    }

    private record Shot(ThrowFlight flight,Vec3 end,Vec3 aim,int elevation,double score) {}

    static double flashScore(double missSqr,boolean hidden,boolean banked) {
        // Prefer a flash that appears in the lane during its final quarter second.
        return (hidden?30:0)+(banked?1:0)-missSqr;
    }

    private Shot aim(Guards.Guard bot,Guards.Guard support,Kind kind,Vec3 target) {
        var level=(ServerLevel)bot.level();
        var allies=RoundUtility.targets(level).stream().filter(e->!bot.canHit(e)).toList();
        var delta=target.subtract(bot.position());
        var direction=delta.multiply(1,0,1).normalize();
        if(direction.lengthSqr()<.5) direction=bot.getLookAngle().multiply(1,0,1).normalize();
        double tolerance=kind==FLASH?5:kind==HE?3:2.5;
        Shot best=null;
        // Direct arcs first. Offset arcs must actually bounce off a wall, not merely miss sideways.
        for(int i=-1;i<(kind==FLASH?BANKS.length:2);i++) {
            var heading=i<0?direction:direction.yRot((float)Math.toRadians(BANKS[i]));
            for(var power:ThrowPower.values()) {
                if(power==ThrowPower.LOW && (i>=0 || delta.horizontalDistance()>14)) continue;
                for(int elevation:i<0?ELEVATIONS:BANK_ELEVATIONS) {
                    double angle=Math.toRadians(elevation);
                    Vec3 aim=heading.scale(Math.cos(angle)).add(0,Math.sin(angle),0);
                    var flight=ThrowFlight.aimed(bot,kind,power,aim,pos->RoundDemo.arenaGlass(level,pos),RoundUtility::burning);
                    var hit=flight.preview();
                    if(hit==null || i>=0 && !hit.banked()) continue;
                    var end=hit.end();
                    double miss=end.distanceToSqr(target);
                    if(miss>tolerance*tolerance || !safe(bot,support,kind,end,allies)) continue;
                    var eye=kind==FLASH?target:target.add(0,.5,0);
                    if(!RoundUtility.clearLine(bot,end,eye)) continue;
                    double score=-miss;
                    if(kind==FLASH) {
                        if(RoundUtility.obscured(end,eye)) continue;
                        boolean hidden=!RoundUtility.clearLine(bot,hit.approach(),eye)
                                || RoundUtility.obscured(hit.approach(),eye);
                        score=flashScore(miss,hidden,hit.banked());
                    }
                    if(best==null || score>best.score) best=new Shot(flight,end,aim,elevation,score);
                    if(kind!=FLASH && miss<=1) return best;
                }
            }
            if(kind!=FLASH && best!=null) break;
        }
        return best;
    }

    private boolean throwAt(Guards.Guard bot,Kind kind,Vec3 target) {
        if(!RoundUtility.reservePlan(bot)) return false;
        int now=RoundUtility.now();
        retryAt=now+15+Guards.number(bot.key)%5;
        var support=kind==FLASH?bot.flashSupport():null;
        var shot=aim(bot,support,kind,target);
        if(shot==null) {
            failed=kind;
            failedUntil=now+38;
            return false;
        }
        if(!RoundUtility.launch(bot,shot.flight,shot.end)) return false;
        if(kind==FLASH) bot.callFlash(shot.end,now+kind.fuse,support);
        bot.setYHeadRot((float)Math.toDegrees(Math.atan2(-shot.aim.x,shot.aim.z)));
        bot.setXRot(-shot.elevation);
        readyAt=now+10;
        retryAt=now+120;
        return true;
    }
}
