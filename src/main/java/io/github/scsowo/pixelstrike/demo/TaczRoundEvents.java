package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.*;

final class TaczRoundEvents {
    private static Class<? extends Event> event(String name) throws ClassNotFoundException {
        return Class.forName("com.tacz.guns.api.event."+name).asSubclass(Event.class);
    }
    static void register() {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,false,
                net.minecraftforge.event.entity.living.LivingDamageEvent.class,
                e->HeadshotSound.confirm(e.getEntity(),e.getSource(),e.getAmount()));
        try {
            var type=event("common.GunReloadEvent");
            var entity=type.getMethod("getEntity");
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,false,type,e -> {
                try {
                    if(entity.invoke(e) instanceof ServerPlayer p) try(var binding=Rooms.bind(p)) {
                        if(RoundDemo.botPlay()
                            && RoundDemo.participant(p) && RoundDemo.inPlay(p))
                            Guards.reload(p,RoundDemo.attacker(p));
                    }
                } catch(ReflectiveOperationException ex) {PixelStrike.LOGGER.warn("Reload sound hook failed",ex);}
            });
        } catch(ReflectiveOperationException | LinkageError ex) {PixelStrike.LOGGER.warn("No TaCZ reload event",ex);}
        try {
            var type=event("server.AmmoHitBlockEvent");
            var ammo=type.getMethod("getAmmo");
            var hit=type.getMethod("getHitResult");
            var state=type.getMethod("getState");
            MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST,false,type,e -> {
                try {
                    if (!(ammo.invoke(e) instanceof Projectile shot) || !(shot.level() instanceof ServerLevel level)) return;
                    try(var binding=Rooms.bind(shot)) {
                        if(!RoundDemo.running()) return;
                        var contact=(BlockHitResult)hit.invoke(e);
                        RoundUtility.impact(shot,contact.getLocation());
                        var pos=contact.getBlockPos();
                        var player=shot.getOwner() instanceof ServerPlayer p?p:null;
                        if(player==null ? Guards.id(shot.getOwner())==null : !RoundDemo.protectedAt(player,pos)) return;
                        boolean playing=player==null?RoundDemo.botCombat():RoundDemo.inPlay(player);
                        var block=(BlockState)state.invoke(e);
                        if(!GlassRound.glass(block) || !RoundDemo.arenaGlass(level,pos)) return;
                        if(!playing || GlassRound.protectedGlass(block)) {
                            if(e.isCancelable()) e.setCanceled(true);
                            return;
                        }
                        // TaCZ removes the block in its normal-priority handler.
                        BlockSnapshot.record(level,pos,block);
                    }
                } catch (ReflectiveOperationException ex) { PixelStrike.LOGGER.warn("Glass snapshot failed",ex); }
            });
        } catch (ReflectiveOperationException | LinkageError ex) { PixelStrike.LOGGER.warn("No TaCZ glass event",ex); }
        try {
            var type=event("common.EntityHurtByGunEvent$Pre");
            var target=type.getMethod("getHurtEntity");
            var attacker=type.getMethod("getAttacker");
            var head=type.getMethod("isHeadShot");
            var bullet=type.getMethod("getBullet");
            var gun=type.getMethod("getGunId");
            var amount=type.getMethod("getBaseAmount");
            var set=type.getMethod("setBaseAmount",float.class);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,false,type,e -> {
                try {
                    var victim=target.invoke(e);
                    var src=attacker.invoke(e);
                    if(!(src instanceof net.minecraft.world.entity.LivingEntity a)) return;
                    try(var binding=Rooms.bind(a)) {
                        boolean critical=(boolean)head.invoke(e);
                        var projectile=(net.minecraft.world.entity.Entity)bullet.invoke(e);
                        if(critical && a instanceof ServerPlayer shooter && victim instanceof net.minecraft.world.entity.LivingEntity targetEntity)
                            HeadshotSound.mark(projectile,shooter,targetEntity,gun.invoke(e).toString());
                        if(!RoundDemo.running()) return;
                        boolean human=a instanceof ServerPlayer player && RoundDemo.participant(player) && RoundDemo.inPlay(player);
                        if(!human && !(a instanceof Guards.Guard && RoundDemo.botCombat())) return;
                        boolean team=human?RoundDemo.attacker((ServerPlayer)a):((Guards.Guard)a).t;
                        if(projectile instanceof Projectile shot && victim instanceof net.minecraft.world.entity.LivingEntity targetEntity)
                            RoundUtility.impact(shot,targetEntity.getBoundingBox().getCenter());
                        float base=(float)amount.invoke(e);
                        if(RoundDemo.ffa()) {
                            if(victim instanceof net.minecraft.world.entity.LivingEntity targetEntity)
                                RoundDemo.state().ffa.shot(projectile,a,targetEntity,gun.invoke(e).toString(),critical,base);
                            return;
                        }
                        if(victim instanceof ServerPlayer p && RoundDemo.participant(p) && RoundDemo.inPlay(p)) {
                            if(a instanceof Guards.Guard && team==RoundDemo.attacker(p)) {set.invoke(e,0f);return;}
                            DamageReport.shot(projectile,a,p,gun.invoke(e).toString(),critical);
                            if(a!=p && team==RoundDemo.attacker(p)) base*=.5f;
                            set.invoke(e,Shop.mitigate(p,base,critical));
                        } else if(victim instanceof Guards.Guard g && g.t!=team && RoundDemo.botCombat()) {
                            DamageReport.shot(projectile,a,g,gun.invoke(e).toString(),critical);
                            set.invoke(e,Shop.mitigateBot(g.key,base,critical));
                        }
                    }
                } catch (ReflectiveOperationException ex) { PixelStrike.LOGGER.warn("Armor update failed",ex); }
            });
        } catch (ReflectiveOperationException | LinkageError ex) { PixelStrike.LOGGER.warn("No TaCZ armor event",ex); }
    }
}
