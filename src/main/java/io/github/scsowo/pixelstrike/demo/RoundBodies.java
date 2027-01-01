package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.ArenaPackets;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Transient, server-owned bodies. Never insert an entity into the world or its save. */
public final class RoundBodies {
    static final class State {
        final Map<Ragdoll,Body> bodies=new LinkedHashMap<>();
        final Collection<Ragdoll> active=Collections.unmodifiableSet(bodies.keySet());
        final BodyFrames attackers=new BodyFrames(),defenders=new BodyFrames(),broadcast=new BodyFrames();
        final Map<net.minecraft.server.network.ServerGamePacketListenerImpl,BodyFrames> audience=new IdentityHashMap<>();
        ServerLevel world;
        boolean dirty;
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    private static final ArenaPackets.Radar empty=BodyFrames.packet(List.of(),false);

    private RoundBodies() {}

    public static Collection<Ragdoll> active(ServerLevel level) {
        return level!=null && level==state().world?state().active:List.of();
    }

    static UUID owner(Ragdoll doll) {
        var body=state().bodies.get(doll);
        return body==null?null:body.id;
    }

    private static final class Body {
        final UUID id;
        final boolean attack,bot;
        final byte skin;
        final float yaw;
        boolean seen;
        CompoundTag cached;
        List<AABB> support;

        Body(LivingEntity victim,boolean attack,boolean seen) {
            this.id=victim.getUUID();
            this.attack=attack;
            this.bot=victim instanceof Guards.Guard;
            this.skin=victim instanceof Guards.Guard guard?guard.skin():0;
            this.yaw=victim.yBodyRot;
            this.seen=seen;
        }

        // A hidden elimination must not disclose its coordinates. Like radar, one living
        // teammate spotting the body makes it known to the team, including death cameras.
        boolean discover(Ragdoll doll) {
            if(seen) return false;
            for(var p:state().world.players()) {
                if(!RoundDemo.participant(p) || RoundDemo.eliminated(p) || !p.isAlive() ||
                        p.isSpectator() || RoundDemo.attacker(p)==attack) continue;
                if(TeamRadar.sees(p,doll.point(Ragdoll.PELVIS)) || TeamRadar.sees(p,doll.point(Ragdoll.HEAD))) {
                    seen=true;
                    return true;
                }
            }
            return false;
        }

        void step(Ragdoll doll,long time) {
            boolean sleeping=doll.sleeping();
            if(sleeping && time%10!=0) return;
            var blocks=new ArrayList<AABB>();
            for(var shape:state().world.getBlockCollisions(null,doll.bounds().inflate(1.5))) blocks.addAll(shape.toAabbs());
            if(sleeping) {
                if(blocks.equals(support)) return;
                doll.wake();
            }
            doll.tick(blocks);
            cached=null;
            support=doll.sleeping()?blocks:null;
            state().dirty=true;
        }

        CompoundTag frame(Ragdoll doll) {
            if(cached!=null) return cached;
            var tag=new CompoundTag();
            tag.putUUID("id",id);
            tag.putBoolean("attack",attack);
            tag.putBoolean("bot",bot);
            if(bot) tag.putByte("botSkin",skin);
            tag.putFloat("yaw",yaw);
            write(tag,doll.pose());
            cached=tag;
            return tag;
        }
    }

    static void died(ServerLevel level,LivingEntity victim,boolean attack,Vec3 source,boolean seen) {
        var roomState=state();
        if(roomState.world!=level) clear();
        if(roomState.bodies.values().stream().anyMatch(b->b.id.equals(victim.getUUID()))) return;
        roomState.world=level;
        var body=new Body(victim,attack,seen);
        Vec3 velocity=victim.getDeltaMovement();
        if(source!=null) {
            var away=victim.position().subtract(source).multiply(1,0,1).normalize();
            velocity=velocity.add(away.scale(.14)).add(0,.06,0);
        }
        roomState.bodies.put(new Ragdoll(victim.position(),body.yaw,velocity),body);
        roomState.dirty=true;
    }

    static void tick(ServerLevel level) {
        var roomState=state();
        if(roomState.world!=level || roomState.bodies.isEmpty()) return;
        long time=level.getGameTime();
        for(var it=roomState.bodies.entrySet().iterator();it.hasNext();) {
            var entry=it.next();
            var doll=entry.getKey();
            var body=entry.getValue();
            if(!RoundDemo.paused()) body.step(doll,time);
            if(doll.point(Ragdoll.PELVIS).y<level.getMinBuildHeight()-8) {
                it.remove();
                roomState.dirty=true;
            } else if(time%4==0) roomState.dirty|=body.discover(doll);
        }
        if(roomState.bodies.isEmpty()) {clear();return;}
        if(time%2==0 && (roomState.dirty || time%20==0)) sync(time%20==0);
    }

    /** Apply the blast after damage, so casualties from this explosion also receive its impulse. */
    public static void impulse(ServerLevel level,Vec3 center,double radius,double strength) {
        if(state().world!=level || radius<=0 || strength<=0 || RoundDemo.paused()) return;
        for(var doll:state().bodies.keySet()) {
            Vec3 hit=doll.point(Ragdoll.PELVIS),delta=hit.subtract(center);
            double distance=delta.length();
            if(distance>=radius) continue;
            boolean blocked=false;
            for(var shape:level.getBlockCollisions(null,new AABB(center,hit).inflate(.001))) {
                if(shape.toAabbs().stream().anyMatch(box->box.clip(center,hit).isPresent())) {
                    blocked=true;
                    break;
                }
            }
            if(blocked) continue;
            double force=strength*(1-distance/radius);
            doll.impulse(hit,delta.normalize().add(0,.4,0).normalize().scale(force));
        }
    }

    // Quantize offsets, not world coordinates: distant maps retain sub-pixel precision.
    static void write(CompoundTag tag,Vec3[] pose) {
        Vec3 origin=pose[Ragdoll.PELVIS];
        tag.putDouble("x",origin.x);
        tag.putDouble("y",origin.y);
        tag.putDouble("z",origin.z);
        int[] data=new int[3*Ragdoll.COUNT];
        for(int i=0;i<pose.length;i++) {
            var delta=pose[i].subtract(origin);
            data[3*i]=(int)Math.round(delta.x*1024);
            data[3*i+1]=(int)Math.round(delta.y*1024);
            data[3*i+2]=(int)Math.round(delta.z*1024);
        }
        tag.putIntArray("pose",data);
    }

    public static Vec3[] points(CompoundTag tag) {
        var data=tag.getIntArray("pose");
        Vec3 origin=new Vec3(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z"));
        if(data.length!=3*Ragdoll.COUNT || !Double.isFinite(origin.lengthSqr())) return new Vec3[0];
        var pose=new Vec3[Ragdoll.COUNT];
        for(int i=0;i<pose.length;i++)
            pose[i]=origin.add(data[3*i]/1024d,data[3*i+1]/1024d,data[3*i+2]/1024d);
        return pose;
    }

    private static void sync(boolean heartbeat) {
        var roomState=state();
        roomState.dirty=false;
        var t=new LinkedHashMap<UUID,CompoundTag>();
        var ct=new LinkedHashMap<UUID,CompoundTag>();
        var all=new LinkedHashMap<UUID,CompoundTag>();
        roomState.bodies.forEach((doll,body)->{
            var frame=body.frame(doll);
            all.put(body.id,frame);
            if(body.attack || body.seen) t.put(body.id,frame);
            if(!body.attack || body.seen) ct.put(body.id,frame);
        });
        roomState.attackers.prepare(t);
        roomState.defenders.prepare(ct);
        roomState.broadcast.prepare(all);
        var current=new IdentityHashMap<net.minecraft.server.network.ServerGamePacketListenerImpl,BodyFrames>();
        for(var p:roomState.world.players()) {
            var old=roomState.audience.get(p.connection);
            BodyFrames stream;
            if(RoundDemo.participant(p)) stream=RoundDemo.attacker(p)?roomState.attackers:roomState.defenders;
            else if(RoundDemo.watchingArena(p)) stream=roomState.broadcast;
            else {
                if(old!=null) ArenaPackets.send(p,empty);
                continue;
            }
            var packet=stream.next(old!=stream,ArenaPackets.compact(p),heartbeat);
            if(packet!=null) ArenaPackets.send(p,packet);
            current.put(p.connection,stream);
        }
        roomState.audience.clear();
        roomState.audience.putAll(current);
    }

    static void clear() {
        var roomState=state();
        if(roomState.world!=null) for(var p:roomState.world.players()) if(roomState.audience.containsKey(p.connection)) ArenaPackets.send(p,empty);
        roomState.bodies.clear();
        roomState.audience.clear();
        roomState.attackers.clear();
        roomState.defenders.clear();
        roomState.broadcast.clear();
        roomState.world=null;
        roomState.dirty=false;
    }
}
