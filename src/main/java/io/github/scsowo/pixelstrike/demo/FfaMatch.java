package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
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
    private static final int RETRY=10, MAX_WAIT=20*10;
    private record Waiting(long due,int retries,Vec3 position) {}
    private final Map<UUID,Waiting> waiting=new HashMap<>();
    private record Resume(float health,ItemStack gun,int slot,int rotation) {}
    private final Map<UUID,Resume> returning=new HashMap<>();
    private int rotations;
    private Shop.FfaPool pool;
    private Map<UUID,FfaLoadouts.Kit> fixed=Map.of();
    private FfaCalibration.Modes rotation;
    private String rotationGun="";
    private final Map<Entity,Impact> impacts=new WeakHashMap<>();
    private record Impact(int shooter,int target,long tick,float amount) {}
    private record Launch(UUID owner,int generation,String gun,FfaCalibration profile) {}
    private final Map<Entity,Launch> launches=new WeakHashMap<>();

    FfaMatch(FfaRules rules) {this.rules=rules;}
    int capacity() {return spawns==null?0:spawns.capacity();}

    void board(CompoundTag data,ServerPlayer viewer) {
        data.putInt("ffaLimit",rules.limit);
        if(rules.finished()) return;
        var s=state();
        var id=viewer.getUUID();
        var wait=waiting.get(id);
        if(wait!=null && s.out.contains(id) && !returning.containsKey(id)) {
            data.putInt("ffaRespawn",wait.retries>0?0:(int)Math.max(0,wait.due-s.level.getGameTime()));
            data.putInt("ffaRespawnTotal",FfaRules.RESPAWN);
            var recap=rules.recap(id);
            if(recap!=null) {
                data.putUUID("ffaKiller",recap.killer());
                data.putInt("ffaGiven",recap.given());
                data.putInt("ffaTaken",recap.taken());
            }
        }
        if(s.spawns.containsKey(id) && !s.out.contains(id)) {
            data.putInt("ffaShield",rules.shield(id));
            data.putInt("ffaShieldTotal",rules.shieldLength(id));
            int ticks=rules.untilRotation();
            if(!fixed.containsKey(id) && ticks<=100 && ticks<rules.remaining() && !pool.upcoming().isEmpty()) {
                data.putInt("ffaRotate",ticks);
                data.putString("ffaNext",BehaviorLog.item(pool.upcoming()));
            }
        }
        var shields=new CompoundTag();
        for(var other:s.spawns.keySet()) {
            int left=rules.shield(other);
            if(left>0 && !s.out.contains(other) && !id.equals(other))
                shields.putByte(other.toString(),(byte)left);
        }
        if(!shields.isEmpty()) data.put("ffaShields",shields);
    }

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
                    clearLoginShield(player);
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
        rotation=FfaCalibration.modes(gun);
        rotationGun=RoundLoot.gun(gun)?BehaviorLog.item(gun):"";
    }
    Shop.BotLoadout loadout() {
        return new Shop.BotLoadout(pool.weapon(),ItemStack.EMPTY,false,EnumSet.noneOf(UtilityItem.Kind.class));
    }
    private void kit(ServerPlayer p) {
        kit(p,null);
    }
    private void kit(ServerPlayer p,Resume resume) {
        p.stopUsingItem();
        p.closeContainer();
        var inv=p.getInventory();
        if(Shop.issued(p.containerMenu.getCarried())) p.containerMenu.setCarried(ItemStack.EMPTY);
        for(int i=0;i<inv.getContainerSize();i++)
            if(Shop.issued(inv.getItem(i))) inv.removeItemNoUpdate(i);
        var custom=fixed.get(p.getUUID());
        boolean same=resume!=null && (custom!=null || resume.rotation==rotations);
        var weapon=same && !resume.gun.isEmpty()?resume.gun:custom==null?pool.weapon():custom.issue();
        if(inv.getItem(0).isEmpty()) inv.setItem(0,weapon);
        else inv.add(weapon);
        if(custom!=null || pool.armed()) {
            if(inv.getItem(2).isEmpty()) inv.setItem(2,pool.knife());
            else inv.add(pool.knife());
        }
        inv.selected=same && resume.slot==2 && !inv.getItem(2).isEmpty()?2:0;
        p.connection.send(new ClientboundSetCarriedItemPacket(inv.selected));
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
            state().changed=true;
        }
    }
    // Snapshot at launch: switching to the knife or rotating the pool in flight must
    // not change calibration. A projectile from a previous life cannot spend a new shield.
    void launched(Projectile bullet) {
        if(!(bullet.getOwner() instanceof LivingEntity actor) || !active(actor)) return;
        var id=actor.getUUID();
        var kit=fixed.get(id);
        launches.put(bullet,new Launch(id,rules.generation(id),kit==null?rotationGun:kit.gun(),
                (kit==null?rotation:kit.modes()).forShot(actor.getMainHandItem())));
        fire(actor);
    }
    private boolean expired(Entity bullet,LivingEntity shooter) {
        var launch=launches.get(bullet);
        return launch!=null && (!launch.owner.equals(shooter.getUUID()) ||
                rules.generation(launch.owner)!=launch.generation);
    }
    private static boolean blocked(LivingEntity target,DamageSource damage) {
        var s=state();
        if(!active(target) || s.ffa.rules.finished()) return true;
        // TaCZ can report a null owner after logout. A registered round cannot
        // become environmental damage and bypass the match's damage rules.
        var direct=damage.getDirectEntity();
        if(!(damage.getEntity() instanceof LivingEntity source)) return s.ffa.launches.containsKey(direct);
        if(!active(source) || s.ffa.expired(direct,source)) return true;
        if(source==target) return false;
        if(direct==source) fire(source);
        return s.ffa.rules.shield(target.getUUID())>0;
    }
    public static void attack(LivingAttackEvent event) {
        var source=event.getSource().getEntity();
        if((state().spawns.containsKey(event.getEntity().getUUID()) || source!=null && state().spawns.containsKey(source.getUUID()))
                && blocked(event.getEntity(),event.getSource())) event.setCanceled(true);
    }
    // TaCZ publishes one pre-event per pellet and can split the result into two hurt calls.
    // Remember a consumed hit until that projectile moves on to a different target.
    void shot(Entity bullet,LivingEntity source,LivingEntity target,String gun,boolean head,float raw) {
        if(bullet==null || !active(target) || !active(source) || expired(bullet,source)) return;
        var choice=fixed.get(source.getUUID());
        var launch=launches.get(bullet);
        var profile=launch!=null?launch.profile:
                (choice==null?rotation:choice.modes()).forShot(source.getMainHandItem());
        if(profile==null || !gun.equals(launch!=null?launch.gun:choice==null?rotationGun:choice.gun())) return;
        double d=source.distanceTo(target);
        float value=raw>0 && Float.isFinite(raw)?(head?profile.head(d):profile.body(d)):0;
        impacts.put(bullet,new Impact(source.getId(),target.getId(),target.level().getGameTime(),
                value*target.getMaxHealth()/(100*profile.pellets())));
    }
    float impact(Entity bullet,LivingEntity source,LivingEntity target,float amount) {
        if(!(amount>0) || !Float.isFinite(amount) || expired(bullet,source)) return 0;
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
                float actual=100f*Math.min(amount,target.getHealth())/target.getMaxHealth();
                s.stats.hit(source.getUUID(),id,actual);
                rules.dealt(source.getUUID(),id,actual);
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
        spawns.death(target.position());
        target.setHealth(1);
        target.clearFire();
        target.stopUsingItem();
        var source=damage.getEntity();
        UUID killer=source!=null && source!=target && s.spawns.containsKey(source.getUUID())?source.getUUID():null;
        int ended=rules.streak(id);
        boolean revenge=killer!=null && rules.revenge(killer,id);
        boolean bonus=rules.death(s.stats,id,killer);
        if(killer!=null && source instanceof LivingEntity actor) {
            if(bonus && active(actor)) heal(actor,.25f);
            var shot=launches.get(damage.getDirectEntity());
            String weapon=shot!=null && !shot.gun.isEmpty()?shot.gun:
                    KnifeCombat.knifeDamage(damage)?"knife":BehaviorLog.item(actor.getMainHandItem());
            RoundDemo.sendFrag(killer,id,weapon,revenge,ended);
        }
        var pause=new Waiting(s.level.getGameTime()+FfaRules.RESPAWN,0,target.position());
        waiting.put(id,pause);
        if(target instanceof ServerPlayer player) beginWait(player,pause);
        else if(target instanceof Guards.Guard guard) guard.suspendFfa();
        s.changed=true;
        if(rules.finished()) finish();
    }

    // LivingHealEvent is deliberately blocked for participants. Apply only these
    // two match awards directly, leaving vanilla regeneration and potions blocked.
    private static void heal(LivingEntity actor,float part) {
        float max=actor.getMaxHealth();
        if(actor.getHealth()>=max) return;
        actor.setHealth(Math.min(max,actor.getHealth()+max*part));
        if(actor.getHealth()>=max) {
            state().stats.recovered(actor.getUUID());
            state().ffa.rules.healed(actor.getUUID());
        }
    }

    private static void clearLoginShield(ServerPlayer p) {
        // Vanilla's login immunity is independent of hurt cooldown and FFA's shield.
        net.minecraftforge.fml.util.ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class,p,0,
                net.minecraftforge.fml.loading.FMLEnvironment.production?"f_8921_":"spawnInvulnerableTime");
    }
    void disconnect(ServerPlayer p) {
        var id=p.getUUID();
        if(rules.finished() || state().out.contains(id)) return;
        // RoundLoot.restore discards match items on login. Retain only the server-issued
        // weapon so an interrupted reload cannot turn into a fresh magazine.
        var gun=ItemStack.EMPTY;
        var inv=p.getInventory();
        for(int i=0;i<=inv.getContainerSize();i++) {
            var item=i==inv.getContainerSize()?p.containerMenu.getCarried():inv.getItem(i);
            if(Shop.issued(item) && RoundLoot.gun(item)) {gun=item.copy();break;}
        }
        // Logout precedes vanilla's menu cleanup. The player's own 2x2 grid
        // can still hold the weapon. Never read the result or an external menu.
        for(int i=1;gun.isEmpty() && i<=4;i++) {
            var item=p.inventoryMenu.getSlot(i).getItem();
            if(Shop.issued(item) && RoundLoot.gun(item)) gun=item.copy();
        }
        returning.put(id,new Resume(p.getHealth(),gun,inv.selected,rotations));
    }
    // Remove the target from collision and projectile queries. Keep the camera at
    // the death position, including while the server is looking for a safe spot.
    private static void beginWait(ServerPlayer p,Waiting pause) {
        hold(p,pause);
        ArenaPackets.send(p,new ArenaPackets.Watch(0));
    }
    private static void hold(ServerPlayer p,Waiting pause) {
        if(!p.isSpectator()) p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        if(p.getCamera()!=p) p.setCamera(p);
        p.setDeltaMovement(Vec3.ZERO);
        var pos=pause.position;
        if(p.distanceToSqr(pos)>.01)
            p.teleportTo(p.serverLevel(),pos.x,pos.y,pos.z,p.getYRot(),p.getXRot());
    }
    void rejoin(ServerPlayer p) {
        var id=p.getUUID();
        if(!state().out.contains(id)) return;
        beginWait(p,waiting.computeIfAbsent(id,k->new Waiting(state().level.getGameTime()+1,0,p.position())));
    }
    /** False requests an immediate room stop, without declaring a winner. */
    private boolean respawn(UUID id,LivingEntity e) {
        var s=state();
        var point=spawns.respawn(fighters());
        if(point==null) {
            int attempts=waiting.get(id).retries+1;
            if(attempts*RETRY>=MAX_WAIT) {
                for(var p:s.level.players()) if(RoundDemo.participant(p))
                    p.sendSystemMessage(Component.translatableWithFallback("pixelstrike.ffa.blocked","地图没有安全重生点，对局已中止"));
                return false;
            }
            if(e instanceof ServerPlayer p && attempts%2==1)
                p.displayClientMessage(Component.translatableWithFallback("pixelstrike.ffa.waiting","正在寻找安全重生点…"),true);
            waiting.put(id,new Waiting(s.level.getGameTime()+RETRY,attempts,waiting.get(id).position));
            return true;
        }
        var resume=returning.remove(id);
        if(e instanceof ServerPlayer p) {
            if(p.getCamera()!=p) p.setCamera(p);
            p.setGameMode(s.playModes.get(id));
            ArenaPackets.send(p,new ArenaPackets.Watch(-2));
            RoundDemo.spawnPlayer(p,point);
            clearLoginShield(p);
            if(resume!=null) p.setHealth(resume.health);
            kit(p,resume);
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
            g.resumeFfa();
        }
        s.previous.put(id,point.pos());
        e.invulnerableTime=0;
        e.clearFire();
        if(resume==null) rules.spawn(id);
        waiting.remove(id);
        s.out.remove(id);
        s.changed=true;
        return true;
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
            for(var p:level.players()) {
                var pause=waiting.get(p.getUUID());
                if(pause!=null) hold(p,pause);
            }
        } else {
            boolean rotate=rules.advance();
            s.clock.remaining=rules.remaining();
            if(rules.finished()) finish();
            else {
                if(rotate) {pool.rotate();rotations++;readRotation();}
                for(var id:s.spawns.keySet()) {
                    var e=body(id);
                    if(e==null || e.level()!=level) continue;
                    if(s.out.contains(id)) {
                        var wait=waiting.get(id);
                        if(wait!=null && e instanceof ServerPlayer p) hold(p,wait);
                        if(wait!=null && wait.due<=level.getGameTime() && !respawn(id,e)) {
                            RoundDemo.stop();
                            return;
                        }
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
                    if(rules.recover(id)) heal(e,.1f);
                }
            }
        }
        BotChunks.tick(level);
        RoundUtility.tick(level);
        RoundDemo.spectators();
        if(s.changed || s.clock.remaining%20==0) Shop.syncAll(level);
        RoundDemo.syncBoard();
    }
}
