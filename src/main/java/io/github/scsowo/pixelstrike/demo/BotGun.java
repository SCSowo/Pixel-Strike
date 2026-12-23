package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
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
    int fire(LivingEntity target,int skill) {
        if(failed || bot.getMainHandItem().isEmpty()) return 20;
        var v=(skill==3?target.getEyePosition():target.position().add(0,target.getBbHeight()*.65,0)).subtract(bot.getEyePosition());
        var rng=bot.getRandom();
        double spread=skill==3?0:4.0-1.2*skill;
        float pitch=(float)(-Math.toDegrees(Math.atan2(v.y,v.horizontalDistance()))+rng.nextGaussian()*spread);
        float yaw=(float)(Math.toDegrees(Math.atan2(-v.x,v.z))+rng.nextGaussian()*spread);
        // Wait for LookControl to finish acquiring the target, including vertical aim.
        if(skill!=3 && !BotAngles.aligned(bot.getYHeadRot(),bot.getXRot(),yaw,pitch)) return 1;
        bot.setXRot(pitch);
        bot.setYRot(yaw);
        bot.setYHeadRot(yaw);
        try {
            var result=shoot.invoke(bot,(Supplier<Float>)()->pitch,(Supplier<Float>)()->yaw).toString();
            if(!last.equals(result) && !result.equals("SUCCESS") && !result.equals("COOL_DOWN"))
                PixelStrike.LOGGER.debug("AI {} gun state {}",bot.getName().getString(),result);
            last=result;
            switch(result) {
                case "SUCCESS" -> {bot.shots++; Guards.sound(bot,bot.t,52);return skill==3?1:(bot.shots%5==0?12:6)-skill*2;}
                case "NEED_BOLT" -> bolt.invoke(bot);
                case "NOT_DRAW" -> draw();
                case "NO_AMMO" -> {
                    var gun=bot.getMainHandItem();
                    if(gun.getOrCreateTag().getInt("DummyAmmo")>0) {reload.invoke(bot); bot.reloads++;}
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
