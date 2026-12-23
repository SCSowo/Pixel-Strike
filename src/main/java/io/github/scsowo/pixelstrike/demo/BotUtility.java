package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.demo.UtilityItem.Kind;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import java.util.*;

import static io.github.scsowo.pixelstrike.demo.UtilityItem.Kind.*;

/** Uses the match clock so pausing also freezes the preparation and throw recovery. */
final class BotUtility {
    private static final Kind[] SHOP={HE,SMOKE,FLASH,FIRE};
    private static final Kind[] ATTACK={HE,FIRE,FLASH};
    private static final int[] ELEVATIONS={0,12,-12,24,-25,36,48};
    private int retryAt,readyAt,scanAt,attempt;

    static void buy(Wallet wallet,EnumSet<Kind> carried,int number) {
        for(int i=0;i<SHOP.length;i++) {
            var kind=SHOP[(number+i)%SHOP.length];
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

    private static boolean safe(Kind kind,Vec3 end,List<LivingEntity> allies) {
        if(kind==SMOKE) return !RoundUtility.smothered(end);
        if(kind==FIRE && (RoundUtility.burning(end) || RoundUtility.smothered(end))) return false;
        for(var ally:allies) {
            var pos=kind==FLASH?ally.getEyePosition():ally.getBoundingBox().getCenter();
            var motion=ally.position().subtract(ally.xOld,ally.yOld,ally.zOld);
            if(unsafe(kind,end,pos,motion)) return false;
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

    boolean act(Guards.Guard bot,LivingEntity enemy,int seen,int skill) {
        int now=RoundUtility.now();
        if(now<readyAt) return true;
        var carried=bot.loadout.utilities();
        if(carried.isEmpty() || now<retryAt || !RoundUtility.canThrow(bot)) return false;
        if(enemy!=null && seen<Math.max(6,16-4*skill)) return false;
        int number=Guards.number(bot.key);
        // Space out smoke searches while patrolling without delaying a newly spotted enemy.
        if(enemy==null) {
            if(!carried.contains(SMOKE) || now<scanAt) return false;
            scanAt=now+10+number%5;
        }
        Kind kind=SMOKE;
        Vec3 target=carried.contains(SMOKE)?RoundUtility.nearbyFire(bot):null;
        if(target==null && enemy==null) {
            if(bot.t || !DemoC4.isActive() || bot.distanceToSqr(DemoC4.center())>20*20
                    || !RoundUtility.sees(bot,DemoC4.center()) || RoundUtility.smothered(DemoC4.center())) return false;
            target=DemoC4.center();
        } else if(target==null) {
            double range=bot.distanceTo(enemy);
            if(carried.contains(SMOKE) && bot.getHealth()<=bot.getMaxHealth()*.5 && range>=12) {
                target=bot.position().lerp(enemy.position(),.45);
            } else {
                kind=attack(carried,number+attempt++,range);
                if(kind==null) {retryAt=now+5;return false;}
                target=kind==FLASH?enemy.getEyePosition():enemy.position();
            }
        }
        return throwAt(bot,kind,target);
    }

    boolean setup(Guards.Guard bot,Kind kind,Vec3 target) {
        int now=RoundUtility.now();
        if(now<readyAt || now<retryAt || !bot.loadout.utilities().contains(kind)
                || !RoundUtility.canThrow(bot)) return false;
        return throwAt(bot,kind,target);
    }

    private boolean throwAt(Guards.Guard bot,Kind kind,Vec3 target) {
        int now=RoundUtility.now();
        retryAt=now+15+Guards.number(bot.key)%5;
        var level=(ServerLevel)bot.level();
        var allies=RoundUtility.targets(level).stream().filter(e->!bot.canHit(e)).toList();
        var delta=target.subtract(bot.position());
        var direction=delta.multiply(1,0,1).normalize();
        if(direction.lengthSqr()<.5) direction=bot.getLookAngle().multiply(1,0,1).normalize();
        double tolerance=kind==FLASH?5:kind==HE?3:2.5;
        // Try normal player grips and elevations. Trace actual collisions, bounces, fuses and borders.
        for(var power:ThrowPower.values()) {
            if(power==ThrowPower.LOW && delta.horizontalDistance()>14) continue;
            for(int elevation:ELEVATIONS) {
                double angle=Math.toRadians(elevation);
                Vec3 aim=direction.scale(Math.cos(angle)).add(0,Math.sin(angle),0);
                var flight=ThrowFlight.aimed(bot,kind,power,aim,pos->RoundDemo.arenaGlass(level,pos),RoundUtility::burning);
                Vec3 end=flight.predictedEnd();
                if(end==null || end.distanceToSqr(target)>tolerance*tolerance || !safe(kind,end,allies)) continue;
                if(!RoundUtility.launch(bot,flight)) return false;
                if(kind==FLASH) bot.callFlash(end,now+kind.fuse);
                bot.setYHeadRot((float)Math.toDegrees(Math.atan2(-aim.x,aim.z)));
                bot.setXRot(-elevation);
                readyAt=now+10;
                retryAt=now+120;
                return true;
            }
        }
        return false;
    }
}
