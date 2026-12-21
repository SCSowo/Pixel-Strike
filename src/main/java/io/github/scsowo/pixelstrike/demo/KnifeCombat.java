package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID)
public final class KnifeCombat {
    private static final Map<UUID,KnifeRules.Swing> swings=new HashMap<>();

    private KnifeCombat() {}
    static void clear() {swings.clear();}

    // A normal item chosen as a knife must not be consumed, thrown or placed on right-click.
    @SubscribeEvent public static void use(PlayerInteractEvent.RightClickItem event) {
        if(KnifeLoadout.issued(event.getItemStack())) event.setCanceled(true);
    }
    @SubscribeEvent public static void place(PlayerInteractEvent.RightClickBlock event) {
        if(KnifeLoadout.issued(event.getItemStack())) event.setUseItem(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void slash(AttackEntityEvent event) {
        if(event.getEntity() instanceof ServerPlayer p && strike(p,event.getTarget(),false))
            event.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void stab(PlayerInteractEvent.EntityInteract event) {
        if(event.getHand()!=InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer p)) return;
        if(strike(p,event.getTarget(),true) || KnifeLoadout.issued(event.getItemStack())) {
            event.setCancellationResult(InteractionResult.CONSUME);
            event.setCanceled(true);
        }
    }

    // Packs with custom inputs can call this on the server. True consumes the action,
    // including attempts rejected for range or cooldown, to prevent a second vanilla hit.
    public static boolean strike(ServerPlayer p,Entity entity,boolean stab) {
        if(!RoundDemo.participant(p) || !RoundLoot.matchKnife(p.getMainHandItem())
                || !(entity instanceof LivingEntity target) || target.level()!=p.level() || target==p) return false;
        if(target instanceof ServerPlayer victim) {
            if(!RoundDemo.participant(victim) || RoundDemo.attacker(p)==RoundDemo.attacker(victim)) return false;
            if(!RoundDemo.inPlay(victim) || victim.isSpectator()) return true;
        } else if(!(target instanceof Guards.Guard bot) || Guards.body(bot.key)!=bot || bot.t==RoundDemo.attacker(p))
            return false;

        if(!RoundDemo.inPlay(p) || !p.isAlive() || p.isSpectator() || !target.isAlive()
                || p.isUsingItem() || Defuse.working(p) || p.containerMenu!=p.inventoryMenu
                || p.getCooldowns().isOnCooldown(p.getMainHandItem().getItem())) return true;
        long now=p.level().getGameTime();
        var last=swings.get(p.getUUID());
        if(last!=null && !last.ready(now)) return true;
        if(!aimed(p,target,stab?2.5:3)) return true;

        boolean behind=KnifeRules.behind(target.getX()-p.getX(),target.getZ()-p.getZ(),target.getYRot());
        var vest=Shop.armor(target.getUUID());
        var hit=KnifeRules.hit(stab,behind,last!=null && last.combo(now),vest==null?0:vest.points);
        swings.put(p.getUUID(),new KnifeRules.Swing(now,stab));
        p.resetAttackStrengthTicker();
        if(stab) p.swing(InteractionHand.MAIN_HAND,true);
        if(target.hurt(new KnifeDamage(p),hit.health(target.getMaxHealth()))) {
            if(vest!=null) vest.wear(hit.wear());
            p.level().playSound(null,target.blockPosition(),behind?SoundEvents.PLAYER_ATTACK_CRIT:
                    stab?SoundEvents.PLAYER_ATTACK_STRONG:SoundEvents.PLAYER_ATTACK_WEAK,SoundSource.PLAYERS,1,1);
        }
        return true;
    }

    private static boolean aimed(ServerPlayer p,LivingEntity target,double reach) {
        var eye=p.getEyePosition();
        var ray=p.getLookAngle().scale(reach);
        var hit=ProjectileUtil.getEntityHitResult(p,eye,eye.add(ray),p.getBoundingBox().expandTowards(ray).inflate(1),
                e->e.isPickable() && !e.isSpectator(),reach*reach);
        return hit!=null && hit.getEntity()==target && p.level().clip(new ClipContext(eye,hit.getLocation(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS;
    }

    // Preserve player-attack attribution. KnifeRules handles armor and swing timing,
    // including the guards' cosmetic leather vests and simultaneous hits from different players.
    private static final class KnifeDamage extends DamageSource {
        KnifeDamage(ServerPlayer p) {super(p.damageSources().playerAttack(p).typeHolder(),p);}
        @Override public boolean is(TagKey<DamageType> tag) {
            return tag==DamageTypeTags.BYPASSES_ARMOR || tag==DamageTypeTags.BYPASSES_COOLDOWN || super.is(tag);
        }
    }
}
