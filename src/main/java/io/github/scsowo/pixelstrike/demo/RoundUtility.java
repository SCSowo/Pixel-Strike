package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.UtilityItem.Kind;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/** The active match owns the clock, projectiles and hazards. No world blocks are changed. */
@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID)
public final class RoundUtility {
    private RoundUtility() {}
    static final class State {
        final List<Throw> flying=new ArrayList<>();
        final List<SmokeCloud> smoke=new ArrayList<>();
        final Map<BlockPos,Flame> fire=new LinkedHashMap<>();
        final Map<UUID,Integer> blind=new HashMap<>();
        final Map<Projectile,Vec3> shots=new LinkedHashMap<>();
        int time;
        boolean sent,dirty;
        final UtilityFrames<net.minecraft.server.network.ServerGamePacketListenerImpl> audience=new UtilityFrames<>();
        final int[] teamThrowAt=new int[2];
        final int[] teamPlanAt=new int[2];
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    private record Flame(LivingEntity owner,Vec3 pos,int end) {}

    private record Throw(LivingEntity owner,ThrowFlight flight,Vec3 planned) {
        boolean advance(ServerLevel level) {
            var state=flight.advance();
            if(flight.impact()) sound(level,flight.position(),SoundEvents.STONE_HIT,.45f);
            if(state==ThrowFlight.State.DETONATE) detonate(level,owner,flight.kind,flight.position());
            return state!=ThrowFlight.State.FLYING;
        }
    }

    private static boolean inArena(ServerLevel level,BlockPos p) {
        return RoundDemo.arenaGlass(level,p) && level.hasChunkAt(p);
    }

    static boolean launch(ServerPlayer p,Kind kind,ThrowPower power) {
        if(!RoundDemo.botPlay() || !RoundDemo.participant(p) || !RoundDemo.inPlay(p)
                || !p.isAlive() || p.isSpectator() || state().flying.size()>=24) return false;
        var level=p.serverLevel();
        var flight=ThrowFlight.start(p,kind,power,pos->RoundDemo.arenaGlass(level,pos),RoundUtility::burning);
        release(level,p,flight,null);
        return true;
    }

    private static void release(ServerLevel level,LivingEntity owner,ThrowFlight flight,Vec3 planned) {
        state().flying.add(new Throw(owner,flight,planned));
        if(flight.kind==Kind.SMOKE) PixelStrike.LOGGER.debug("[Pixel Strike] smoke launched");
        sound(level,owner.position(),SoundEvents.SNOWBALL_THROW,.55f);
        state().dirty=true;
    }

    static int now() {return state().time;}
    // At most one trajectory search per team per tick, including failed attempts.
    static boolean reservePlan(Guards.Guard bot) {
        var roomState=state();
        int side=bot.t?0:1;
        if(!canThrow(bot) || roomState.teamPlanAt[side]>roomState.time) return false;
        roomState.teamPlanAt[side]=roomState.time+1;
        return true;
    }
    static boolean canThrow(Guards.Guard bot) {
        var roomState=state();
        return RoundDemo.botPlay() && roomState.time>=roomState.teamThrowAt[bot.t?0:1] && roomState.flying.size()<24
                && bot.isAlive() && Guards.body(bot.key)==bot && !roomState.blind.containsKey(bot.key);
    }
    static boolean launch(Guards.Guard bot,ThrowFlight flight,Vec3 landing) {
        if(!canThrow(bot) || !bot.loadout.utilities().remove(flight.kind)) return false;
        state().teamThrowAt[bot.t?0:1]=state().time+36;
        release((ServerLevel)bot.level(),bot,flight,landing);
        bot.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);
        PixelStrike.LOGGER.debug("AI throw #{} {}",Guards.number(bot.key),flight.kind);
        return true;
    }

    private static BlockHitResult clip(ServerLevel level,Vec3 a,Vec3 b,Entity context) {
        return level.clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,context));
    }
    private static void sound(ServerLevel level,Vec3 pos,SoundEvent sound,float pitch) {
        level.playSound(null,pos.x,pos.y,pos.z,sound,SoundSource.PLAYERS,1,pitch);
    }

    static boolean obscured(Vec3 from,Vec3 to) {
        double depth=0;
        for(var cloud:state().smoke) if((depth+=cloud.opticalDepth(from,to))>=1.3) return true;
        return false;
    }
    static boolean sees(LivingEntity viewer,Vec3 target) {
        return !state().blind.containsKey(viewer.getUUID()) && !obscured(viewer.getEyePosition(),target);
    }

    static boolean clearLine(Guards.Guard bot,Vec3 from,Vec3 to) {
        return clip((ServerLevel)bot.level(),from,to,bot).getType()==HitResult.Type.MISS;
    }

    // Never use the position of a hidden opponent. Aim at the smoke along the last known sightline.
    static Vec3 blockingSmoke(Guards.Guard bot,Vec3 aim) {
        var eye=bot.getEyePosition();
        if(state().smoke.isEmpty() || !obscured(eye,aim) || !clearLine(bot,eye,aim)) return null;
        Vec3 best=null;
        for(var cloud:state().smoke) {
            if(cloud.opticalDepth(eye,aim)<=0) continue;
            var point=BotUtility.onLine(eye,aim,cloud.center);
            if(best==null || eye.distanceToSqr(point)<eye.distanceToSqr(best)) best=point;
        }
        return best;
    }

    record FlashThreat(Vec3 at,int ticks) {}
    static FlashThreat incomingFlash(Guards.Guard bot,int window) {
        var eye=bot.getEyePosition();
        FlashThreat best=null;
        for(var thrown:state().flying) {
            var f=thrown.flight;
            if(f.kind!=Kind.FLASH || f.kind.fuse-f.age>window || thrown.owner instanceof Guards.Guard ally && ally.t==bot.t) continue;
            var pos=f.position();
            if(pos.distanceToSqr(eye)>30*30 || bot.getLookAngle().dot(pos.subtract(eye).normalize())<.35
                    || !sees(bot,pos) || !clearLine(bot,eye,pos)) continue;
            var hit=f.preview();
            if(hit==null || hit.end().distanceToSqr(eye)>=Flashbang.RANGE*Flashbang.RANGE
                    || !clearLine(bot,eye,hit.end()) || obscured(eye,hit.end())) continue;
            if(best==null || hit.ticks()<best.ticks) best=new FlashThreat(hit.end(),hit.ticks());
        }
        return best;
    }

    static boolean smothered(Vec3 point) {
        for(var cloud:state().smoke) if(cloud.extinguishes(point)) return true;
        return false;
    }

    // A teammate's long smoke can still be in the air when the team cooldown ends.
    static boolean screened(Guards.Guard bot,Vec3 point) {
        if(smothered(point)) return true;
        for(var t:state().flying) if(t.flight.kind==Kind.SMOKE && t.owner instanceof Guards.Guard mate
                && mate.t==bot.t && t.planned!=null && t.planned.distanceToSqr(point)<25) return true;
        return false;
    }
    static boolean hasFire() {return !state().fire.isEmpty();}

    static boolean burning(Vec3 point) {
        for(var f:state().fire.values()) if(f.pos.distanceToSqr(point)<1.8) return true;
        return false;
    }

    private static boolean open(ServerLevel level,BlockPos p) {
        if(!inArena(level,p)) return false;
        var state=level.getBlockState(p);
        return state.getFluidState().isEmpty() && state.getCollisionShape(level,p).isEmpty();
    }

    static Vec3 nearbyFire(Guards.Guard bot) {
        Vec3 nearest=null;
        double range=10*10;
        for(var f:state().fire.values()) {
            // Don't immediately extinguish the entrance a teammate just closed.
            if(!DemoC4.isActive() && f.owner instanceof Guards.Guard mate && mate.t==bot.t) continue;
            double d=bot.distanceToSqr(f.pos);
            if(d<range && sees(bot,f.pos) && clip((ServerLevel)bot.level(),bot.getEyePosition(),f.pos,bot).getType()==HitResult.Type.MISS) {
                nearest=f.pos;
                range=d;
            }
        }
        return nearest;
    }

    static Vec3 surface(ServerLevel level,BlockPos base) {
        if(level.isOutsideBuildHeight(base) || !level.hasChunkAt(base)) return null;
        var state=level.getBlockState(base);
        if(state.isAir()) return null;
        var shape=state.getCollisionShape(level,base);
        if(shape.isEmpty()) shape=state.getShape(level,base);
        double top=shape.isEmpty()?1:shape.max(Direction.Axis.Y);
        var point=Vec3.atBottomCenterOf(base).add(0,top+.08,0);
        var cell=BlockPos.containing(point);
        if(level.isOutsideBuildHeight(cell) || !level.noCollision(new AABB(point,point).inflate(.025))) return null;
        return point;
    }

    // Cross the higher of the two faces. A direct diagonal ray would hit every upward step.
    static boolean clearStep(ServerLevel level,LivingEntity owner,Vec3 a,Vec3 b) {
        double y=Math.max(a.y,b.y);
        var start=new Vec3(a.x,y,a.z);
        var end=new Vec3(b.x,y,b.z);
        return clip(level,a,start,owner).getType()==HitResult.Type.MISS
                && clip(level,start,end,owner).getType()==HitResult.Type.MISS
                && clip(level,end,b,owner).getType()==HitResult.Type.MISS;
    }

    private static void ignite(ServerLevel level,LivingEntity owner,Vec3 at) {
        var points=FlameSpread.from(at,base->inArena(level,base)?surface(level,base):null,
                (a,b)->!smothered(b) && clearStep(level,owner,a,b));
        for(var point:points) addFlame(owner,point);
    }

    static void addFlame(LivingEntity owner,Vec3 point) {
        var roomState=state();
        var cell=BlockPos.containing(point);
        if(roomState.fire.size()<1024 || roomState.fire.containsKey(cell)) roomState.fire.put(cell,new Flame(owner,point,roomState.time+140));
    }

    static List<LivingEntity> targets(ServerLevel level) {
        if(!RoundDemo.botCombat()) return List.of();
        var targets=new ArrayList<LivingEntity>();
        for(var p:level.players()) if(RoundDemo.participant(p) && RoundDemo.inPlay(p)
                && p.isAlive() && !p.isSpectator()) targets.add(p);
        for(var id:Guards.state().ids) if(Guards.alive(id)) targets.add(Guards.body(id));
        return targets;
    }

    // Keep attribution attached to the thrown item even if the owner switched
    // weapons or was eliminated before the fuse/area damage resolved.
    public static final class Damage extends DamageSource {
        final Kind kind;
        private Damage(DamageSource base,LivingEntity owner,Kind kind,Vec3 at) {
            super(base.typeHolder(),owner,owner,at);
            this.kind=kind;
        }
    }

    // Forge 1.20.1's knockback event has no source. Scope the veto to one flame damage call.
    private static final ThreadLocal<ServerPlayer> flameVictim=new ThreadLocal<>();
    @SubscribeEvent public static void onKnockback(net.minecraftforge.event.entity.living.LivingKnockBackEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(event.getEntity()==flameVictim.get()) event.setCanceled(true);
        }
    }

    private static void hurt(ServerLevel level,LivingEntity owner,LivingEntity target,float amount,Kind kind,Vec3 at) {
        if(owner instanceof Guards.Guard bot && !bot.canHit(target)) return;
        if(owner instanceof ServerPlayer player && target!=owner && target instanceof ServerPlayer teammate && RoundDemo.livingAlly(player,teammate.getUUID()))
            amount*=.5f;
        var damage=level.damageSources();
        var base=kind==Kind.HE?damage.explosion(owner,owner):damage.indirectMagic(owner,owner);
        var source=new Damage(base,owner,kind,at);
        if(kind!=Kind.FIRE || !(target instanceof ServerPlayer player)) {
            target.hurt(source,amount);
            return;
        }
        flameVictim.set(player);
        try {target.hurt(source,amount);}
        finally {flameVictim.remove();}
    }

    static void detonate(ServerLevel level,LivingEntity owner,Kind kind,Vec3 at) {
        var roomState=state();
        roomState.dirty=true;
        if(RoundDemo.botCombat()) RoundLoot.impulse(level,at,kind.radius,kind.force);
        switch(kind) {
            case SMOKE -> {
                // A level throw can land beyond the normal 16-block sound radius.
                level.playSound(null,at.x,at.y,at.z,SoundEvents.FIRE_EXTINGUISH,SoundSource.PLAYERS,2.5f,.7f);
                var cloud=SmokeCloud.spreadFrom(at,p->open(level,p),
                        to->clip(level,at,to,owner).getType()==HitResult.Type.MISS);
                if(cloud==null) {
                    PixelStrike.LOGGER.debug("[Pixel Strike] smoke detonated without reachable air");
                    return;
                }
                if(roomState.smoke.size()>=12) roomState.smoke.remove(0);
                roomState.smoke.add(cloud);
                PixelStrike.LOGGER.debug("[Pixel Strike] smoke deployed, active={}",roomState.smoke.size());
                roomState.fire.values().removeIf(f->cloud.extinguishes(f.pos));
            }
            case FIRE -> {
                ignite(level,owner,at);
                sound(level,at,SoundEvents.GLASS_BREAK,.9f);
            }
            case FLASH,HE -> {
                if(kind==Kind.FLASH && RoundDemo.botCombat() && owner instanceof Guards.Guard bot) bot.flashBurst(at);
                boolean he=kind==Kind.HE;
                if(he) {
                    blast(at);
                    // One client-side emitter and a single burst, independent of the damage radius.
                    level.playSound(null,at.x,at.y,at.z,SoundEvents.GENERIC_EXPLODE,SoundSource.PLAYERS,2.2f,.86f);
                    level.sendParticles(ParticleTypes.EXPLOSION_EMITTER,at.x,at.y,at.z,1,0,0,0,0);
                    level.sendParticles(ParticleTypes.CRIT,at.x,at.y+.15,at.z,32,.16,.12,.16,.72);
                } else {
                    sound(level,at,SoundEvents.FIREWORK_ROCKET_BLAST,1.6f);
                    level.sendParticles(ParticleTypes.FLASH,at.x,at.y,at.z,1,0,0,0,0);
                }
                for(var target:targets(level)) {
                    // A teammate may have entered the blast area after the AI committed to a throw.
                    if(he) {
                        var point=target.getBoundingBox().getCenter();
                        double distance=point.distanceTo(at);
                        if(distance<7 && clip(level,at,point,owner).getType()==HitResult.Type.MISS)
                            hurt(level,owner,target,(float)(16*(1-distance/7)),kind,at);
                    } else {
                        int ticks=flashDuration(level,owner,target,at);
                        if(ticks>0) roomState.blind.merge(target.getUUID(),roomState.time+ticks,Math::max);
                    }
                }
                if(he && RoundDemo.botCombat()) RoundBodies.impulse(level,at,7,.72);
            }
        }
    }

    static int flashDuration(ServerLevel level,LivingEntity owner,LivingEntity target,Vec3 at) {
        if(owner instanceof Guards.Guard bot && !bot.canHit(target)) return 0;
        var eye=target.getEyePosition();
        double distance=eye.distanceTo(at);
        if(distance>=Flashbang.RANGE || clip(level,at,eye,owner).getType()!=HitResult.Type.MISS
                || obscured(at,eye)) return 0;
        double dot=distance<1e-4?1:target.getLookAngle().dot(at.subtract(eye).normalize());
        return Flashbang.duration(distance,dot);
    }

    static void blast(Vec3 at) {
        for(var cloud:state().smoke) state().dirty|=cloud.blast(at);
    }

    @SubscribeEvent public static void projectile(EntityJoinLevelEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(event.getLevel() instanceof ServerLevel && RoundDemo.ffa() && event.getEntity() instanceof Projectile bullet)
                RoundDemo.state().ffa.launched(bullet);
            if(event.getLevel().isClientSide || state().smoke.isEmpty() || !RoundDemo.botCombat()
                    || !(event.getEntity() instanceof Projectile shot) || state().shots.size()>=128) return;
            if(shot instanceof AbstractArrow || BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType()).getNamespace().equals("tacz")) {
                if(shot.getOwner() instanceof ServerPlayer p && RoundDemo.participant(p) && RoundDemo.inPlay(p)
                        || Guards.id(shot.getOwner())!=null) state().shots.put(shot,shot.position());
            }
        }
    }

    static void impact(Projectile shot,Vec3 point) {
        var before=state().shots.get(shot);
        if(before==null || RoundDemo.paused()) return;
        trace(before,point);
        state().shots.put(shot,point);
    }
    private static void trace(Vec3 before,Vec3 point) {
        if(before.distanceToSqr(point)<.0001) return;
        for(var cloud:state().smoke) state().dirty|=cloud.pierce(before,point);
    }

    static void tick(ServerLevel level) {
        var roomState=state();
        if(RoundDemo.paused()) return;
        // A decided round still has a playable interval. Keep the original fuses,
        // smoke ages and fire deadlines, without opening a new throw window.
        if(!RoundDemo.botPlay() && RoundDemo.resultTicks()<=0) {clear(level);return;}
        roomState.time++;
        roomState.blind.values().removeIf(end->roomState.time>=end);
        if(roomState.smoke.removeIf(SmokeCloud::tick)) roomState.dirty=true;
        if(roomState.smoke.isEmpty()) roomState.shots.clear();
        var iter=roomState.shots.entrySet().iterator();
        while(iter.hasNext()) {
            var entry=iter.next();
            var shot=entry.getKey();
            trace(entry.getValue(),shot.position());
            if(!shot.isAlive() || shot.tickCount>80 || shot.level()!=level) iter.remove();
            else entry.setValue(shot.position());
        }
        if(roomState.flying.removeIf(t->t.advance(level))) roomState.dirty=true;
        if(roomState.fire.values().removeIf(f->roomState.time>=f.end || smothered(f.pos))) roomState.dirty=true;
        if(!roomState.fire.isEmpty() && roomState.time%10==0) {
            for(var target:targets(level)) {
                for(var f:roomState.fire.values()) if(target.position().distanceToSqr(f.pos)<1.35
                        && clip(level,f.pos,target.position().add(0,.2,0),target).getType()==HitResult.Type.MISS) {
                    hurt(level,f.owner,target,3,Kind.FIRE,f.pos);
                    break;
                }
            }
        }
        boolean any=!roomState.smoke.isEmpty() || !roomState.fire.isEmpty() || !roomState.blind.isEmpty() || !roomState.flying.isEmpty();
        if(any && (roomState.dirty || roomState.time%(roomState.flying.isEmpty()?4:2)==0) || !any && roomState.sent) sync(level,any);
    }

    static void clear(ServerLevel level) {
        var roomState=state();
        roomState.smoke.clear(); roomState.shots.clear(); roomState.flying.clear(); roomState.fire.clear(); roomState.blind.clear();
        if(roomState.sent && level!=null) sync(level,false);
        roomState.audience.clear();
        roomState.time=0;
        Arrays.fill(roomState.teamThrowAt,0);
        Arrays.fill(roomState.teamPlanAt,0);
        roomState.dirty=roomState.sent=false;
    }

    static void forget(ServerPlayer p) {state().audience.forget(p.connection);}

    private static void sync(ServerLevel level,boolean any) {
        var roomState=state();
        boolean moving=!roomState.flying.isEmpty();
        boolean terrain=!roomState.smoke.isEmpty() || !roomState.fire.isEmpty();
        boolean shared=moving || terrain;
        if(!terrain) roomState.audience.deltas.clear();
        var packets=new IdentityHashMap<CompoundTag,Map<Integer,ArenaPackets.Radar>>();
        CompoundTag base=null;
        for(var p:level.players()) {
            if(!RoundDemo.participant(p) && !RoundDemo.watchingArena(p)) {
                forget(p);
                continue;
            }
            int flash=Math.max(0,roomState.blind.getOrDefault(p.getCamera().getUUID(),0)-roomState.time);
            if(!roomState.audience.due(p.connection,roomState.time,ArenaPackets.compact(p),shared,moving,roomState.dirty,flash)) continue;
            if(base==null) base=snapshot();
            var frame=roomState.audience.deltas.next(p.connection,base,roomState.time,terrain && ArenaPackets.utilityDeltas(p));
            var packet=packets.computeIfAbsent(frame,k->new HashMap<>())
                    .computeIfAbsent(flash,f->new ArenaPackets.Radar(UtilityDelta.withFlash(frame,f)));
            ArenaPackets.send(p,packet);
        }
        roomState.dirty=false;
        roomState.sent=any;
    }

    private static CompoundTag snapshot() {
        var roomState=state();
        var tag=new CompoundTag();
        tag.putString("overlay","utility");
        var clouds=new ListTag();
        for(var cloud:roomState.smoke) clouds.add(cloud.save());
        tag.put("clouds",clouds);
        tag.putLongArray("fire",roomState.fire.keySet().stream().mapToLong(BlockPos::asLong).toArray());
        byte[] heights=new byte[roomState.fire.size()];
        int i=0;
        for(var f:roomState.fire.values()) heights[i++]=(byte)Math.round((f.pos.y-Math.floor(f.pos.y))*255);
        tag.putByteArray("fireY",heights);
        var throwsList=new ListTag();
        for(var projectile:roomState.flying) {
            var t=projectile.flight;
            var pos=t.position();
            var data=new CompoundTag();
            data.putString("kind",t.kind.name());
            data.putDouble("x",pos.x); data.putDouble("y",pos.y); data.putDouble("z",pos.z);
            data.putFloat("dx",(float)t.velocity.x); data.putFloat("dy",(float)t.velocity.y); data.putFloat("dz",(float)t.velocity.z);
            data.putInt("age",t.age);
            throwsList.add(data);
        }
        tag.put("throws",throwsList);
        return tag;
    }
}
