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
import java.util.function.Predicate;

/** The active match owns the clock, projectiles and hazards. No world blocks are changed. */
@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID)
public final class RoundUtility {
    private RoundUtility() {}
    private static final List<Throw> flying=new ArrayList<>();
    private static final List<SmokeCloud> smoke=new ArrayList<>();
    private static final Map<BlockPos,Flame> fire=new LinkedHashMap<>();
    private static final Map<UUID,Integer> blind=new HashMap<>();
    private static final Map<Projectile,Vec3> shots=new LinkedHashMap<>();
    private static int time;
    private static boolean sent,dirty;
    private record Flame(ServerPlayer owner,Vec3 pos,int end) {}

    private static final class Throw {
        final ServerPlayer owner;
        final Kind kind;
        Vec3 pos,velocity;
        int age;
        Throw(ServerPlayer owner,Kind kind,ThrowPower power) {
            this.owner=owner;
            this.kind=kind;
            pos=owner.getEyePosition();
            var lower=pos.add(0,-.5*(1-power.strength),0);
            if(power!=ThrowPower.HIGH && clip(owner.serverLevel(),pos,lower,owner).getType()==HitResult.Type.MISS)
                pos=lower;
            // Player move packets overwrite xo/yo/zo via absMoveTo. Use the previous tick instead.
            var movement=owner.position().subtract(owner.xOld,owner.yOld,owner.zOld);
            velocity=power.velocity(owner.getLookAngle(),movement);
        }
        boolean advance(ServerLevel level) {
            var next=pos.add(velocity);
            boolean edge=!inArena(level,BlockPos.containing(next));
            if(edge) {
                if(kind!=Kind.SMOKE || !inArena(level,BlockPos.containing(pos))) return true;
                // A fast throw can cross the last wall AND the arena boundary in one tick.
                // Resolve collisions on the loaded, in-bounds segment first.
                next=smokeEndpoint(pos,next,p->inArena(level,p));
            }
            var hit=clip(level,pos,next,owner);
            boolean floor=hit.getType()==HitResult.Type.BLOCK && hit.getDirection()==Direction.UP;
            if(hit.getType()==HitResult.Type.BLOCK) {
                var normal=Vec3.atLowerCornerOf(hit.getDirection().getNormal());
                pos=hit.getLocation().add(normal.scale(.04));
                if(velocity.lengthSqr()>.08) sound(level,pos,SoundEvents.STONE_HIT,.45f);
                velocity=bounce(velocity,normal);
            } else pos=next;
            velocity=velocity.scale(.985).add(0,-.05,0);
            age++;
            if((edge && hit.getType()==HitResult.Type.MISS) || age>=kind.fuse || (floor && kind==Kind.FIRE)
                    || (kind==Kind.SMOKE && (burning(pos) || floor && velocity.lengthSqr()<.025))) {
                detonate(level,owner,kind,pos);
                return true;
            }
            return false;
        }
    }

    private static boolean inArena(ServerLevel level,BlockPos p) {
        return RoundDemo.arenaGlass(level,p) && level.hasChunkAt(p);
    }

    // Only called on a boundary crossing. Stop within 1/256 of the step without
    // tracing into an unloaded chunk or placing smoke outside the play area.
    static Vec3 smokeEndpoint(Vec3 inside,Vec3 outside,Predicate<BlockPos> allowed) {
        for(int i=0;i<8;i++) {
            var mid=inside.lerp(outside,.5);
            if(allowed.test(BlockPos.containing(mid))) inside=mid;
            else outside=mid;
        }
        return inside;
    }

    static Vec3 bounce(Vec3 velocity,Vec3 normal) {
        return velocity.subtract(normal.scale(2*velocity.dot(normal))).scale(.48);
    }

    static boolean launch(ServerPlayer p,Kind kind,ThrowPower power) {
        if(!RoundDemo.botPlay() || !RoundDemo.participant(p) || !RoundDemo.inPlay(p)
                || !p.isAlive() || p.isSpectator() || flying.size()>=24) return false;
        flying.add(new Throw(p,kind,power));
        if(kind==Kind.SMOKE) PixelStrike.LOGGER.debug("[Pixel Strike] smoke launched");
        sound(p.serverLevel(),p.position(),SoundEvents.SNOWBALL_THROW,.55f);
        dirty=true;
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
        for(var cloud:smoke) if((depth+=cloud.opticalDepth(from,to))>=1.3) return true;
        return false;
    }
    static boolean sees(LivingEntity viewer,Vec3 target) {
        return !blind.containsKey(viewer.getUUID()) && !obscured(viewer.getEyePosition(),target);
    }

    private static boolean smothered(Vec3 point) {
        for(var cloud:smoke) if(cloud.extinguishes(point)) return true;
        return false;
    }
    private static boolean burning(Vec3 point) {
        for(var f:fire.values()) if(f.pos.distanceToSqr(point)<1.8) return true;
        return false;
    }

    private static boolean open(ServerLevel level,BlockPos p) {
        if(!inArena(level,p)) return false;
        var state=level.getBlockState(p);
        return state.getFluidState().isEmpty() && state.getCollisionShape(level,p).isEmpty();
    }

    private static void ignite(ServerLevel level,ServerPlayer owner,Vec3 at) {
        var seed=BlockPos.containing(at);
        for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++) {
            if(x*x+z*z>9 || fire.size()>=256) continue;
            var start=Vec3.atCenterOf(seed.offset(x,0,z)).add(0,.5,0);
            if(!level.hasChunkAt(BlockPos.containing(start))) continue;
            var hit=clip(level,start,start.add(0,-3,0),owner);
            if(hit.getType()!=HitResult.Type.BLOCK || hit.getDirection()!=Direction.UP) continue;
            var point=hit.getLocation().add(0,.08,0);
            var cell=BlockPos.containing(point);
            if(!open(level,cell) || smothered(point)
                    || clip(level,at,point,owner).getType()!=HitResult.Type.MISS) continue;
            fire.put(cell,new Flame(owner,point,time+140));
        }
    }

    private static List<LivingEntity> targets(ServerLevel level) {
        var targets=new ArrayList<LivingEntity>();
        for(var p:level.players()) if(RoundDemo.participant(p) && RoundDemo.inPlay(p)
                && p.isAlive() && !p.isSpectator()) targets.add(p);
        for(var id:Guards.ids) if(Guards.alive(id)) targets.add(Guards.body(id));
        return targets;
    }

    // Keep attribution attached to the thrown item even if the owner switched
    // weapons or was eliminated before the fuse/area damage resolved.
    public static final class Damage extends DamageSource {
        final Kind kind;
        private Damage(DamageSource base,ServerPlayer owner,Kind kind,Vec3 at) {
            super(base.typeHolder(),owner,owner,at);
            this.kind=kind;
        }
    }

    private static void hurt(ServerLevel level,ServerPlayer owner,LivingEntity target,float amount,Kind kind,Vec3 at) {
        if(target!=owner && target instanceof ServerPlayer teammate && RoundDemo.livingAlly(owner,teammate.getUUID()))
            amount*=.33f;
        var damage=level.damageSources();
        var base=kind==Kind.HE?damage.explosion(owner,owner):damage.indirectMagic(owner,owner);
        target.hurt(new Damage(base,owner,kind,at),amount);
    }

    static void detonate(ServerLevel level,ServerPlayer owner,Kind kind,Vec3 at) {
        dirty=true;
        RoundLoot.impulse(level,at,kind.radius,kind.force);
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
                if(smoke.size()>=12) smoke.remove(0);
                smoke.add(cloud);
                PixelStrike.LOGGER.debug("[Pixel Strike] smoke deployed, active={}",smoke.size());
                fire.values().removeIf(f->cloud.extinguishes(f.pos));
            }
            case FIRE -> {
                ignite(level,owner,at);
                sound(level,at,SoundEvents.GLASS_BREAK,.9f);
            }
            case FLASH,HE -> {
                boolean he=kind==Kind.HE;
                if(he) blast(at);
                sound(level,at,he?SoundEvents.GENERIC_EXPLODE:SoundEvents.FIREWORK_ROCKET_BLAST,he?1f:1.6f);
                level.sendParticles(he?ParticleTypes.EXPLOSION:ParticleTypes.FLASH,at.x,at.y,at.z,1,0,0,0,0);
                for(var target:targets(level)) {
                    var point=he?target.getBoundingBox().getCenter():target.getEyePosition();
                    double distance=point.distanceTo(at),range=he?7:18;
                    if(distance>=range || clip(level,at,point,owner).getType()!=HitResult.Type.MISS) continue;
                    if(he) hurt(level,owner,target,(float)(16*(1-distance/range)),kind,at);
                    else if(!obscured(at,point)) {
                        double dot=target.getLookAngle().dot(at.subtract(point).normalize());
                        int ticks=(int)((1-distance/range)*(12+48*Math.max(0,dot)));
                        if(ticks>0) blind.merge(target.getUUID(),time+ticks,Math::max);
                    }
                }
            }
        }
    }

    static void blast(Vec3 at) {
        for(var cloud:smoke) dirty|=cloud.blast(at);
    }

    @SubscribeEvent public static void projectile(EntityJoinLevelEvent event) {
        if(event.getLevel().isClientSide || smoke.isEmpty() || !RoundDemo.botPlay()
                || !(event.getEntity() instanceof Projectile shot) || shots.size()>=128) return;
        if(shot instanceof AbstractArrow || BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType()).getNamespace().equals("tacz")) {
            if(shot.getOwner() instanceof ServerPlayer p && RoundDemo.participant(p) && RoundDemo.inPlay(p)
                    || Guards.id(shot.getOwner())!=null) shots.put(shot,shot.position());
        }
    }

    static void impact(Projectile shot,Vec3 point) {
        var before=shots.get(shot);
        if(before==null || RoundDemo.paused()) return;
        trace(before,point);
        shots.put(shot,point);
    }
    private static void trace(Vec3 before,Vec3 point) {
        if(before.distanceToSqr(point)<.0001) return;
        for(var cloud:smoke) dirty|=cloud.pierce(before,point);
    }

    static void tick(ServerLevel level) {
        if(RoundDemo.paused()) return;
        if(!RoundDemo.botPlay()) {clear(level);return;}
        time++;
        blind.values().removeIf(end->time>=end);
        smoke.removeIf(SmokeCloud::tick);
        if(smoke.isEmpty()) shots.clear();
        var iter=shots.entrySet().iterator();
        while(iter.hasNext()) {
            var entry=iter.next();
            var shot=entry.getKey();
            trace(entry.getValue(),shot.position());
            if(!shot.isAlive() || shot.tickCount>80 || shot.level()!=level) iter.remove();
            else entry.setValue(shot.position());
        }
        flying.removeIf(t->t.advance(level));
        fire.values().removeIf(f->time>=f.end);
        if(!fire.isEmpty() && time%10==0) {
            for(var target:targets(level)) {
                for(var f:fire.values()) if(target.position().distanceToSqr(f.pos)<1.35
                        && clip(level,f.pos,target.position().add(0,.2,0),target).getType()==HitResult.Type.MISS) {
                    hurt(level,f.owner,target,3,Kind.FIRE,f.pos);
                    break;
                }
            }
        }
        boolean any=!smoke.isEmpty() || !fire.isEmpty() || !blind.isEmpty() || !flying.isEmpty();
        if(any && (dirty || time%(flying.isEmpty()?4:2)==0) || !any && sent) sync(level,any);
    }

    static void clear(ServerLevel level) {
        smoke.clear(); shots.clear(); flying.clear(); fire.clear(); blind.clear();
        if(sent && level!=null) sync(level,false);
        time=0;
        dirty=sent=false;
    }

    private static void sync(ServerLevel level,boolean any) {
        var tag=new CompoundTag();
        tag.putString("overlay","utility");
        var clouds=new ListTag();
        for(var cloud:smoke) clouds.add(cloud.save());
        tag.put("clouds",clouds);
        tag.putLongArray("fire",fire.keySet().stream().mapToLong(BlockPos::asLong).toArray());
        var throwsList=new ListTag();
        for(var t:flying) {
            var data=new CompoundTag();
            data.putString("kind",t.kind.name());
            data.putDouble("x",t.pos.x); data.putDouble("y",t.pos.y); data.putDouble("z",t.pos.z);
            data.putFloat("dx",(float)t.velocity.x); data.putFloat("dy",(float)t.velocity.y); data.putFloat("dz",(float)t.velocity.z);
            data.putInt("age",t.age);
            throwsList.add(data);
        }
        tag.put("throws",throwsList);
        for(var p:level.players()) if(RoundDemo.participant(p) || RoundDemo.watchingArena(p)) {
            var data=tag.copy();
            data.putInt("flash",Math.max(0,blind.getOrDefault(p.getCamera().getUUID(),0)-time));
            ArenaPackets.send(p,new ArenaPackets.Radar(data));
        }
        dirty=false;
        sent=any;
    }
}
