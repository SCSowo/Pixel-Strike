package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.entity.living.*;
import static io.github.scsowo.pixelstrike.demo.RoundDemo.state;
import static io.github.scsowo.pixelstrike.demo.RoundClock.Phase.*;
import io.github.scsowo.pixelstrike.demo.SpawnPoints.Spawn;

/** Individual deathmatch. The room owns the roster and original inventories. */
public final class FfaMatch {
    final FfaRules rules;
    private final List<Spawn> spots=new ArrayList<>();
    private final Map<UUID,Long> waiting=new HashMap<>();
    private Shop.FfaPool pool;

    FfaMatch(FfaRules rules) {this.rules=rules;}

    private boolean free(Vec3 pos) {
        return spots.stream().noneMatch(s->SpawnPoints.body(s.pos()).intersects(SpawnPoints.body(pos)));
    }
    boolean prepare(ServerLevel world,Set<UUID> roster) {
        var s=state();
        var taken=new HashSet<BlockPos>();
        for(var side:List.of("t","ct")) for(var point:SpawnPoints.list(s.spawnPoints,side))
            if(SpawnPoints.inZone(s.arena,side,point) && SpawnPoints.safe(world,point.pos()) && free(point.pos()))
                spots.add(point);
        // Sample once, not on every death. Sites spread players beyond the two team bases.
        var zones=new ArrayList<>(List.of("t","ct","a","b"));
        var bounds=s.arena.getIntArray("bounds");
        for(int i=0;!zones.isEmpty() && spots.size()<Math.max(16,roster.size()*2);i++) {
            var key=zones.get(i%zones.size());
            var pos=Arena.spawn(world,s.arena.getIntArray(key),taken,v->free(v) && SpawnPoints.safe(world,v)
                    && (bounds.length==0 || Arena.inside(bounds,BlockPos.containing(v),true)));
            if(pos==null) zones.remove(key);
            else spots.add(new Spawn(pos,s.arena.getFloat(key+"Yaw"),0));
        }
        if(spots.size()<roster.size()) return false;
        Collections.shuffle(spots);
        // Spread the opening lineup before anyone is teleported.
        for(var id:roster) {
            var best=spots.stream().max(Comparator.comparingDouble(point->s.spawns.values().stream()
                    .mapToDouble(other->other.pos().distanceToSqr(point.pos())).min().orElse(0))).orElseThrow();
            s.spawns.put(id,best);
        }
        return true;
    }

    void start() {
        var s=state();
        s.clock.phase=LIVE;
        s.clock.remaining=rules.duration;
        s.out.clear();
        Shop.beginHalf(s.level,s.spawns.keySet());
        pool=new Shop.FfaPool();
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
        if(inv.getItem(0).isEmpty()) inv.setItem(0,pool.weapon());
        else inv.add(pool.weapon());
        if(pool.armed()) {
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
                amount=rules.gun(source.getUUID(),id,amount,target.getMaxHealth());
            s.stats.hit(source.getUUID(),id,100f*Math.min(amount,target.getHealth())/target.getMaxHealth());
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
    private Spawn safest(List<LivingEntity> others) {
        var world=state().level;
        Spawn best=null;
        double score=Double.NEGATIVE_INFINITY;
        for(var spot:spots) {
            var pos=spot.pos();
            if(!SpawnPoints.safe(world,pos)) continue;
            double nearest=64;
            int visible=0;
            for(var e:others) {
                if(e.getBoundingBox().intersects(SpawnPoints.body(pos))) {nearest=-1;break;}
                double distance=e.position().distanceTo(pos);
                nearest=Math.min(nearest,distance);
                if(distance<40 && world.clip(new ClipContext(e.getEyePosition(),pos.add(0,1.5,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,e)).getType()==HitResult.Type.MISS) visible++;
            }
            double value=nearest-12*visible+world.random.nextDouble();
            if(nearest>=0 && value>score) {score=value;best=spot;}
        }
        return best;
    }
    private void respawn(UUID id,LivingEntity e) {
        var s=state();
        var point=safest(fighters());
        if(point==null) {waiting.put(id,s.level.getGameTime()+10);return;}
        if(e instanceof ServerPlayer p) {
            p.setGameMode(s.playModes.get(id));
            RoundDemo.spawnPlayer(p,point);
            kit(p);
        } else if(e instanceof Guards.Guard g) {
            g.getNavigation().stop();
            g.teleportTo(point.pos().x,point.pos().y,point.pos().z);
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
                if(rotate) pool.rotate();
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
                        if(rotate) kit(p);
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
