package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.*;
import static io.github.scsowo.pixelstrike.demo.RoundDemo.state;
import static io.github.scsowo.pixelstrike.demo.RoundClock.Phase.*;

/** Individual deathmatch. The room owns the roster and original inventories. */
public final class FfaMatch {
    final FfaRules rules;
    private FfaSpawns spawns;
    private final Map<UUID,Long> waiting=new HashMap<>();
    private Shop.FfaPool pool;
    private Map<UUID,FfaLoadouts.Kit> fixed=Map.of();
    private FfaCalibration rotation;
    private String rotationGun="";
    private final Map<Entity,Impact> impacts=new WeakHashMap<>();
    private record Impact(int shooter,int target,long tick,float amount) {}

    FfaMatch(FfaRules rules) {this.rules=rules;}

    boolean prepare(ServerLevel world,Set<UUID> roster) {
        var s=state();
        if(!Arena.ffaReady(s.arena)) return false;
        spawns=new FfaSpawns(world,s.arena,s.spawnPoints);
        return spawns.opening(roster,s.spawns);
    }

    void start() {
        var s=state();
        s.clock.phase=LIVE;
        s.clock.remaining=rules.duration;
        s.out.clear();
        Shop.beginHalf(s.level,s.spawns.keySet());
        pool=new Shop.FfaPool();
        fixed=Rooms.current().loadouts.snapshot(s.level,s.spawns.keySet());
        readRotation();
        RoundLoot.start(s.level);
        Guards.map(s.level,s.arena,Arena.get(s.level).selected);
        Guards.assignRoles(s.teams);
        for(var id:s.spawns.keySet()) {
            if(Guards.isBot(id)) Guards.spawn(s.level,id,s.teams.get(id),s.spawns.get(id),s.arena,s.names.get(id));
            else {
                var p=s.level.getPlayerByUUID(id);
                if(p instanceof ServerPlayer player) {
                    RoundDemo.spawnPlayer(player,s.spawns.get(id));
                    kit(player);
                }
            }
            rules.spawn(id);
        }
        s.changed=true;
        Shop.syncAll(s.level);
        RoundDemo.syncBoard();
    }

    private void readRotation() {
        var gun=pool.weapon();
        rotation=FfaCalibration.analyze(gun);
        rotationGun=rotation==null?"":gun.getTag().getString("GunId");
    }
    Shop.BotLoadout loadout() {
        return new Shop.BotLoadout(pool.weapon(),ItemStack.EMPTY,false,EnumSet.noneOf(UtilityItem.Kind.class));
    }
    private void kit(ServerPlayer p) {
        p.stopUsingItem();
        p.closeContainer();
        var inv=p.getInventory();
        if(Shop.issued(p.containerMenu.getCarried())) p.containerMenu.setCarried(ItemStack.EMPTY);
        for(int i=0;i<inv.getContainerSize();i++)
            if(Shop.issued(inv.getItem(i))) inv.removeItemNoUpdate(i);
        var custom=fixed.get(p.getUUID());
        var weapon=custom==null?pool.weapon():custom.issue();
        if(inv.getItem(0).isEmpty()) inv.setItem(0,weapon);
        else inv.add(weapon);
        if(custom!=null || pool.armed()) {
            if(inv.getItem(2).isEmpty()) inv.setItem(2,pool.knife());
            else inv.add(pool.knife());
        }
        inv.selected=0;
        p.connection.send(new ClientboundSetCarriedItemPacket(0));
        p.inventoryMenu.broadcastChanges();
    }
    private static LivingEntity body(UUID id) {
        return Guards.isBot(id)?Guards.body(id):state().level.getPlayerByUUID(id);
    }
    static boolean active(LivingEntity e) {
        return e!=null && e.level()==state().level && e.isAlive() && !e.isSpectator()
                && state().spawns.containsKey(e.getUUID()) && !state().out.contains(e.getUUID());
    }
    static List<LivingEntity> fighters() {
        return state().spawns.keySet().stream().map(FfaMatch::body).filter(FfaMatch::active).toList();
    }
    static void fire(LivingEntity actor) {
        if(!RoundDemo.ffa()) return;
        var rules=state().ffa.rules;
        if(rules.shield(actor.getUUID())>0) {
            rules.fire(actor.getUUID());
            if(actor instanceof ServerPlayer) state().changed=true;
        }
    }
    private static boolean blocked(LivingEntity target,DamageSource damage) {
        var s=state();
        var attacker=damage.getEntity();
        if(!s.spawns.containsKey(target.getUUID()) || s.ffa.rules.finished() || !active(target)) return true;
        if(attacker instanceof LivingEntity source && source!=target) {
            if(!active(source)) return true;
            fire(source);
            return s.ffa.rules.shield(target.getUUID())>0;
        }
        return false;
    }
    public static void attack(LivingAttackEvent event) {
        var source=event.getSource().getEntity();
        if((state().spawns.containsKey(event.getEntity().getUUID()) || source!=null && state().spawns.containsKey(source.getUUID()))
                && blocked(event.getEntity(),event.getSource())) event.setCanceled(true);
    }
    // TaCZ publishes one pre-event per pellet and can split the result into two hurt calls.
    // Remember a consumed hit until that projectile moves on to a different target.
    void shot(Entity bullet,LivingEntity source,LivingEntity target,String gun,boolean head,float raw) {
        if(bullet==null || !active(target) || !active(source)) return;
        var choice=fixed.get(source.getUUID());
        var profile=choice==null?rotation:choice.stats();
        if(profile==null || !gun.equals(choice==null?rotationGun:choice.gun())) return;
        double d=source.distanceTo(target);
        float value=raw>0 && Float.isFinite(raw)?(head?profile.head(d):profile.body(d)):0;
        impacts.put(bullet,new Impact(source.getId(),target.getId(),target.level().getGameTime(),
                value*target.getMaxHealth()/(100*profile.pellets())));
    }
    float impact(Entity bullet,LivingEntity source,LivingEntity target,float amount) {
        if(!(amount>0) || !Float.isFinite(amount)) return 0;
        var hit=impacts.get(bullet);
        if(hit==null || hit.shooter!=source.getId() || hit.target!=target.getId()
                || hit.tick!=target.level().getGameTime())
            return rules.gun(source.getUUID(),target.getUUID(),amount,target.getMaxHealth());
        if(hit.amount>0) impacts.put(bullet,new Impact(hit.shooter,hit.target,hit.tick,0));
        return hit.amount;
    }
    public static boolean damage(LivingDamageEvent event) {
        var s=state();
        var target=event.getEntity();
        var id=target.getUUID();
        if(s.ffa==null || !s.spawns.containsKey(id)) return false;
        var damage=event.getSource();
        if(blocked(target,damage)) {event.setCanceled(true);return true;}
        float amount=event.getAmount();
        var rules=s.ffa.rules;
        if(damage.getEntity() instanceof LivingEntity source && source!=target) {
            if(!KnifeCombat.knifeDamage(damage) && (damage.getDirectEntity() instanceof Projectile
                    || RoundLoot.gun(source.getMainHandItem()) || damage.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)))
                amount=s.ffa.impact(damage.getDirectEntity(),source,target,amount);
            if(amount>0 && Float.isFinite(amount)) {
                s.stats.hit(source.getUUID(),id,100f*Math.min(amount,target.getHealth())/target.getMaxHealth());
                HeadshotSound.confirm(target,damage,amount);
            }
        }
        if(!(amount>0) || !Float.isFinite(amount)) {event.setCanceled(true);return true;}
        rules.hit(id);
        if(amount>=target.getHealth()) {
            event.setCanceled(true);
            s.ffa.down(target,damage);
        } else event.setAmount(amount);
        return true;
    }
    public static boolean death(LivingDeathEvent event) {
        if(!RoundDemo.ffa() || !state().spawns.containsKey(event.getEntity().getUUID())) return false;
        event.setCanceled(true);
        event.getEntity().setHealth(1);
        state().ffa.down(event.getEntity(),event.getSource());
        return true;
    }
    private void down(LivingEntity target,DamageSource damage) {
        var s=state();
        var id=target.getUUID();
        if(rules.finished() || !s.out.add(id)) return;
        target.setHealth(1);
        target.clearFire();
        target.stopUsingItem();
        var source=damage.getEntity();
        UUID killer=source!=null && source!=target && s.spawns.containsKey(source.getUUID())?source.getUUID():null;
        boolean bonus=rules.death(s.stats,id,killer);
        if(killer!=null && source instanceof LivingEntity actor) {
            if(bonus && active(actor)) actor.heal(actor.getMaxHealth()*.25f);
            RoundDemo.sendFrag(killer,id,BehaviorLog.item(actor.getMainHandItem()));
        }
        waiting.put(id,s.level.getGameTime()+15);
        s.changed=true;
        if(rules.finished()) finish();
    }

    void rejoin(ServerPlayer p) {
        state().out.add(p.getUUID());
        waiting.put(p.getUUID(),state().level.getGameTime()+1);
    }
    private void respawn(UUID id,LivingEntity e) {
        var s=state();
        var point=spawns.respawn(fighters());
        if(point==null) {waiting.put(id,s.level.getGameTime()+10);return;}
        if(e instanceof ServerPlayer p) {
            p.setGameMode(s.playModes.get(id));
            RoundDemo.spawnPlayer(p,point);
            kit(p);
        } else if(e instanceof Guards.Guard g) {
            g.getNavigation().stop();
            g.teleportTo(point.pos().x,point.pos().y,point.pos().z);
            g.setYRot(point.yaw());
            g.setYHeadRot(point.yaw());
            g.setDeltaMovement(Vec3.ZERO);
            g.fallDistance=0;
            g.setHealth(g.getMaxHealth());
            g.loadout=loadout();
            g.gun.equip(g.loadout.weapon());
        }
        s.previous.put(id,point.pos());
        e.invulnerableTime=0;
        e.clearFire();
        rules.spawn(id);
        waiting.remove(id);
        s.out.remove(id);
        s.changed=true;
    }
    private void finish() {
        state().clock.phase=RESULT;
        state().clock.remaining=FfaRules.RESULTS;
        state().changed=true;
    }
    void tick() {
        var s=state();
        var level=s.level;
        if(level.players().stream().noneMatch(RoundDemo::participant)) {RoundDemo.stop();return;}
        if(rules.finished()) {
            if(--s.clock.remaining<=0) {RoundDemo.stop();return;}
        } else {
            boolean rotate=rules.advance();
            s.clock.remaining=rules.remaining();
            if(rules.finished()) finish();
            else {
                if(rotate) {pool.rotate();readRotation();}
                for(var id:s.spawns.keySet()) {
                    var e=body(id);
                    if(e==null || e.level()!=level) continue;
                    if(s.out.contains(id)) {
                        if(waiting.getOrDefault(id,Long.MAX_VALUE)<=level.getGameTime()) respawn(id,e);
                        continue;
                    }
                    if(!Arena.inside(s.arena.getIntArray("bounds"),e.blockPosition(),true)) {
                        var last=s.previous.getOrDefault(id,s.spawns.get(id).pos());
                        e.teleportTo(last.x,last.y,last.z);
                    } else s.previous.put(id,e.position());
                    if(e instanceof ServerPlayer p) {
                        if(p.isSpectator() || p.isCreative()) {
                            p.setCamera(p);
                            p.setGameMode(s.playModes.get(id));
                        }
                        for(var item:p.getInventory().items) MatchSupply.deathmatch(item);
                        var food=p.getFoodData();
                        food.setFoodLevel(20);
                        food.setSaturation(0);
                        food.setExhaustion(0);
                        if(rotate && !fixed.containsKey(id)) kit(p);
                    } else if(rotate && e instanceof Guards.Guard g) {
                        g.loadout=loadout();
                        g.gun.equip(g.loadout.weapon());
                    }
                    if(rules.recover(id)) e.heal(e.getMaxHealth()*.1f);
                }
            }
        }
        BotChunks.tick(level);
        RoundUtility.tick(level);
        if(level.getGameTime()%5==0) RoundDemo.broadcastView();
        if(s.changed || s.clock.remaining%20==0) Shop.syncAll(level);
        RoundDemo.syncBoard();
    }
}
