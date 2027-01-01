package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import java.lang.reflect.Method;
import java.util.function.Supplier;

final class BotGun {
    private final Guards.Guard bot;
    private Method draw,shoot,reload,bolt;
    private boolean failed;
    private String last="";
    private int failures;
    BotGun(Guards.Guard bot) {
        this.bot=bot;
        if(RoundDemo.ffa() && !RoundLoot.gun(bot.getMainHandItem())) {failed=true;return;}
        try {
            var op=Class.forName("com.tacz.guns.api.entity.IGunOperator");
            draw=op.getMethod("draw",Supplier.class);
            shoot=op.getMethod("shoot",Supplier.class,Supplier.class);
            reload=op.getMethod("reload");
            bolt=op.getMethod("bolt");
            op.getMethod("initialData").invoke(bot);
            draw();
        } catch(ReflectiveOperationException | RuntimeException | LinkageError e) {fail(e);}
    }
    private void fail(Throwable e) {
        failed=true;
        PixelStrike.LOGGER.error("AI gun unavailable for {}",bot.getName().getString(),e);
    }
    private void draw() throws ReflectiveOperationException {
        draw.invoke(bot,(Supplier<ItemStack>)bot::getMainHandItem);
    }
    void equip(ItemStack stack) {
        bot.setItemSlot(EquipmentSlot.MAINHAND,stack);
        try { if(!failed) draw(); }
        catch(ReflectiveOperationException | RuntimeException e) {fail(e);}
    }
    // Queried only for a potential backstab. Unknown TaCZ states keep the current weapon out.
    boolean canHolster() {
        if(failed || bot.tickCount-lastShot<20 || !RoundLoot.gun(bot.getMainHandItem())) return false;
        try {
            var op=draw.getDeclaringClass();
            var state=op.getMethod("getSynReloadState").invoke(bot);
            var type=state.getClass().getMethod("getStateType").invoke(state);
            return type instanceof Enum<?> phase && phase.name().equals("NOT_RELOADING")
                    && Boolean.FALSE.equals(op.getMethod("getSynIsBolting").invoke(bot))
                    && (long)op.getMethod("getSynDrawCoolDown").invoke(bot)<=0
                    && (long)op.getMethod("getSynShootCoolDown").invoke(bot)<=0;
        } catch(ReflectiveOperationException | RuntimeException | LinkageError e) {return false;}
    }
    private LivingEntity tracked;
    private Vec3 aim;
    private int trackedAt, burst, lastShot;

    Vec3 track(LivingEntity target,Vec3 point,int skill) {
        if(skill==3) return point;
        if(target!=tracked || bot.tickCount-trackedAt>1) {
            tracked=target;
            aim=point;
        } else {
            var smooth=aim.lerp(point,.42+.16*skill);
            aim=bot.visiblePoint(smooth)?smooth:point;
        }
        trackedAt=bot.tickCount;
        return aim;
    }

    int fire(Vec3 point,int skill) {
        if(failed || bot.getMainHandItem().isEmpty()) return 20;
        var v=point.subtract(bot.getEyePosition());
        double spread=bot.mind==null?(skill==3?0:4.0-1.2*skill):bot.mind.spread(skill);
        return fireVector(v,spread,skill,skill!=3);
    }

    /** Blind fire into smoke: aim at a random point in a volume instead of a tracked entity. */
    int fireAt(Vec3 center,double radius,double spread,int skill) {
        if(failed || bot.getMainHandItem().isEmpty()) return 20;
        var rng=bot.getRandom();
        var aim=center.add((rng.nextDouble()*2-1)*radius,(rng.nextDouble()*2-1)*radius*.6,(rng.nextDouble()*2-1)*radius);
        return fireVector(aim.subtract(bot.getEyePosition()),spread,skill,false);
    }

    private int fireVector(Vec3 v,double spread,int skill,boolean waitAim) {
        if(ObjectiveAction.busy(bot)) return 1;
        var rng=bot.getRandom();
        if(bot.tickCount-lastShot>=10) burst=0;
        double climb=waitAim?Math.min(4,burst)*(.34-.1*skill):0;
        float targetPitch=(float)-Math.toDegrees(Math.atan2(v.y,v.horizontalDistance()));
        float targetYaw=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
        // Test acquisition before sampling dispersion, or poor rolls get silently rerolled.
        if(waitAim && !BotAngles.aligned(bot.getYHeadRot(),bot.getXRot(),targetYaw,targetPitch)) return 1;
        float pitch=(float)(targetPitch-climb+rng.nextGaussian()*spread);
        float yaw=(float)(targetYaw+rng.nextGaussian()*spread);
        if(bot.friendlyInLine(v) || bot.friendlyInLine(Vec3.directionFromRotation(pitch,yaw).scale(v.length()))) return 2;
        bot.setXRot(pitch);
        bot.setYRot(yaw);
        bot.setYHeadRot(yaw);
        try {
            var result=shoot.invoke(bot,(Supplier<Float>)()->pitch,(Supplier<Float>)()->yaw).toString();
            if(!last.equals(result) && !result.equals("SUCCESS") && !result.equals("COOL_DOWN"))
                PixelStrike.LOGGER.debug("AI {} gun state {}",bot.getName().getString(),result);
            last=result;
            switch(result) {
                case "SUCCESS" -> {
                    lastShot=bot.tickCount;
                    burst++;
                    bot.shots++;
                    FfaMatch.fire(bot);
                    Guards.sound(bot,bot.t,CompetitiveGuns.hearing(bot.getMainHandItem()));
                    if(skill==3) return 1;
                    if(burst>=5) {burst=0;return 12-skill*2;}
                    return 6-skill*2;
                }
                case "NEED_BOLT" -> bolt.invoke(bot);
                case "NOT_DRAW" -> draw();
                case "NO_AMMO" -> {
                    var gun=bot.getMainHandItem();
                    if(gun.getOrCreateTag().getInt("DummyAmmo")>0) {
                        reload.invoke(bot);
                        bot.reloads++;
                        Guards.reload(bot,bot.t);
                    }
                    else if(gun==bot.loadout.primary() && !bot.loadout.pistol().isEmpty()) {
                        bot.setItemSlot(EquipmentSlot.MAINHAND,bot.loadout.pistol()); draw();
                    }
                    return 10;
                }
                case "COOL_DOWN","IS_DRAWING","IS_BOLTING","IS_RELOADING" -> {return skill==3?1:2;}
                default -> {
                    if(++failures==1 || failures%50==0)
                        PixelStrike.LOGGER.warn("AI {} shoot result={} total={}",bot.getName().getString(),result,failures);
                    return 10;
                }
            }
        } catch(ReflectiveOperationException | RuntimeException | LinkageError e) {fail(e);}
        return 5;
    }
}
