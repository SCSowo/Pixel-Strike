package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.client.ClientMovement;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The server selects the players. Only a negotiated connection gets movement controls. */
public final class MatchMovement {
    private MatchMovement() {}
    private static final String PREFERENCE="pixelstrike:cs_movement";
    static final class State {
        final Map<ServerPlayer,Session> sessions=new IdentityHashMap<>();
        final Map<ServerPlayer,RifleAccuracy> bursts=new IdentityHashMap<>();
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    // Rifle bursts belong to the shooter, including outside matches and across movement corrections.
    private static int generation;

    private static final class Session {
        final int token=++generation;
        final MovementGuard guard;
        Vec3 from,delta=Vec3.ZERO;
        long lastMove=-1,landing=-1;
        boolean takeoff;

        Session(MovementRules rules) {guard=new MovementGuard(rules);}
    }

    public static boolean enabled(ServerPlayer p) {
        var saved=p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return !saved.contains(PREFERENCE) || saved.getBoolean(PREFERENCE);
    }

    public static void setEnabled(ServerPlayer p,boolean enabled) {
        if(enabled(p)==enabled) return;
        var root=p.getPersistentData();
        var saved=root.getCompound(Player.PERSISTED_NBT_TAG);
        saved.putBoolean(PREFERENCE,enabled);
        root.put(Player.PERSISTED_NBT_TAG,saved);
        if(!enabled) {
            if(state().sessions.remove(p)!=null) sync(p,null);
        } else if(eligible(p)) begin(p);
    }

    static boolean eligible(ServerPlayer p) {
        return ArenaPackets.movement(p) && enabled(p) && RoundDemo.participant(p) && RoundDemo.inPlay(p)
                && p.isAlive() && !p.isSpectator() && !p.isRemoved()
                && RoundDemo.arenaGlass(p.serverLevel(),p.blockPosition());
    }

    public static boolean walking(Player p) {
        return !p.noPhysics && !p.getAbilities().flying && !p.isPassenger() && !p.isFallFlying()
                && !p.isInWater() && !p.isInLava() && !p.isSwimming() && !p.onClimbable()
                && !p.isSleeping() && !p.isInPowderSnow;
    }

    public static double limit(Player p,MovementRules rules) {
        var held=p.getMainHandItem();
        boolean light=RoundLoot.matchKnife(held) || (rules==MovementRules.CURRENT && held.isEmpty());
        return rules.limit(light,
                p.getAttributeValue(Attributes.MOVEMENT_SPEED),p.isShiftKeyDown() || p.isCrouching());
    }

    private static void sync(ServerPlayer p,Session session) {
        var tag=new CompoundTag();
        tag.putString("overlay","movement");
        tag.putInt("actor",p.getId());
        tag.putInt("token",session==null?0:session.token);
        if(session!=null && session.guard.rules==MovementRules.CURRENT) tag.putBoolean("airStrafe",true);
        ArenaPackets.send(p,new ArenaPackets.Radar(tag));
    }

    public static void tick(MinecraftServer server) {
        var roomState=state();
        if(!roomState.bursts.isEmpty()) roomState.bursts.entrySet().removeIf(entry->{
            var p=entry.getKey();
            if(!p.isAlive() || p.isSpectator()) return true;
            var tag=p.getMainHandItem().getTag();
            return tag==null || !entry.getValue().continues(CompetitiveGuns.get(tag.getString("GunId")),
                    p.serverLevel().getGameTime());
        });
        if(roomState.sessions.isEmpty() && !RoundDemo.running()) return;
        roomState.sessions.keySet().removeIf(p->{
            if(eligible(p)) return false;
            if(!p.isRemoved() && p.connection.player==p) sync(p,null);
            return true;
        });
        if(!RoundDemo.running()) return;
        for(var p:server.getPlayerList().getPlayers()) {
            if(!roomState.sessions.containsKey(p) && eligible(p)) begin(p);
        }
    }

    static void begin(ServerPlayer p) {
        var session=new Session(ArenaPackets.airStrafe(p)?MovementRules.CURRENT:MovementRules.LEGACY);
        state().sessions.put(p,session);
        sync(p,session);
    }

    public static void disconnect(ServerPlayer p) {state().sessions.remove(p);state().bursts.remove(p);}
    public static void clear() {state().sessions.clear();state().bursts.clear();}

    public static void keys(ServerPlayer p,ArenaPackets.MotionKeys input) {
        var s=state().sessions.get(p);
        if(s!=null && input.token()==s.token && eligible(p))
            s.guard.keys(input.sequence(),input.buttons(),p.serverLevel().getGameTime());
    }

    // A vanilla teleport already corrects the client. Invalidate in-flight inputs and
    // exclude the position change from grenade inheritance and displacement checks.
    public static void teleport(ServerPlayer p) {
        try(var roomBinding=Rooms.bind(p)) {
            if(state().sessions.containsKey(p) && eligible(p)) begin(p);
        }
    }

    public static void impulse(ServerPlayer p,ClientboundSetEntityMotionPacket velocity) {
        try(var roomBinding=Rooms.bind(p)) {
            var s=state().sessions.get(p);
            if(s==null) return;
            long until=p.serverLevel().getGameTime()+3+Math.min(8,Math.max(0,p.latency)/50);
            s.guard.impulse(Math.hypot(velocity.getXa(),velocity.getZa())/8000.0,velocity.getYa()/8000.0,until);
        }
    }

    private static boolean supported(ServerPlayer p,AABB box) {
        var feet=new AABB(box.minX,box.minY-.001,box.minZ,box.maxX,box.minY,box.maxZ);
        return p.level().getBlockCollisions(p,feet).iterator().hasNext() || TeamStack.onHead(p,box);
    }

    public static boolean reject(ServerPlayer p,ServerboundMovePlayerPacket packet) {
        try(var roomBinding=Rooms.bind(p)) {
            var s=state().sessions.get(p);
            if(s==null || !packet.hasPosition() || !s.guard.ready() || !eligible(p)) return false;
            s.from=null;
            if(!walking(p)) {
                s.guard.terrain();
                s.delta=Vec3.ZERO;
                return false;
            }
            double x=packet.getX(p.getX())-p.getX(),z=packet.getZ(p.getZ())-p.getZ();
            double dy=packet.getY(p.getY())-p.getY();
            if(!Double.isFinite(x+z+dy)) return false; // Vanilla handles invalid coordinates.
            var box=p.getBoundingBox();
            boolean ground=supported(p,box);
            boolean takeoff=ground && dy>.001 && !supported(p,box.move(x,dy,z));
            if(p.isSprinting()) p.setSprinting(false);
            long tick=p.serverLevel().getGameTime();
            double maximum=s.guard.allowance(limit(p,s.guard.rules),tick,p.latency);
            if(!s.guard.accept(tick,Math.hypot(x,z),maximum,ground,takeoff)) {
                p.connection.teleport(p.getX(),p.getY(),p.getZ(),p.getYRot(),p.getXRot());
                return true;
            }
            s.takeoff=takeoff;
            if(!ground && dy<0) s.landing=tick;
            s.from=p.position();
            return false;
        }
    }

    // Vanilla can fire a synthetic jump event when stepping off the top of a ladder.
    public static boolean countsJump(ServerPlayer p) {
        var s=state().sessions.get(p);
        return s==null || s.from==null || s.takeoff;
    }

    public static void moved(ServerPlayer p) {
        try(var roomBinding=Rooms.bind(p)) {
            var s=state().sessions.get(p);
            if(s==null || s.from==null) return;
            s.delta=p.position().subtract(s.from);
            s.from=null;
            s.lastMove=p.serverLevel().getGameTime();
        }
    }

    // Vanilla xOld can span several move packets or none on a busy server.
    static Vec3 displacement(ServerPlayer p,Vec3 fallback) {
        var s=state().sessions.get(p);
        if(s==null || !s.guard.ready() || !walking(p)) return fallback;
        return p.serverLevel().getGameTime()-s.lastMove<=1?s.delta:Vec3.ZERO;
    }

    public static boolean shoot(ServerPlayer p,ItemStack gun,Projectile bullet,float speed,float nativeSpread,
                                float pitch,float yaw) {
        try(var roomBinding=Rooms.bind(p)) {
            var rifle=gun.hasTag()?CompetitiveGuns.get(gun.getTag().getString("GunId")):null;
            // TaCZ has already accepted the shot. Match restrictions are checked before firing.
            if(rifle==null || !p.isAlive() || p.isSpectator()) return false;
            long tick=p.serverLevel().getGameTime();
            var session=state().sessions.get(p);
            long landed=session==null || session.landing<0?Long.MAX_VALUE:tick-session.landing;
            var delta=displacement(p,p.position().subtract(p.xOld,p.yOld,p.zOld));
            boolean ground=walking(p) && supported(p,p.getBoundingBox());
            var rules=session==null?MovementRules.LEGACY:session.guard.rules;
            double run=rules.limit(false,p.getAttributeValue(Attributes.MOVEMENT_SPEED),false);
            var shots=state().bursts.computeIfAbsent(p,k->new RifleAccuracy());
            float spread=shots.fire(rifle,nativeSpread,tick,
                    delta.horizontalDistance(),run,ground,landed);
            var offset=shots.offset();
            bullet.shootFromRotation(p,pitch-offset.up(),yaw+offset.right(),0,speed,spread);
            return true;
        }
    }

    public static boolean silent(Player p) {
        try(var roomBinding=Rooms.bind(p)) {
            if(!p.isShiftKeyDown() || !walking(p)) return false;
            if(p instanceof ServerPlayer server) {
                var s=state().sessions.get(server);
                if(s==null) return false;
                var delta=s.from!=null?p.position().subtract(s.from):displacement(server,Vec3.ZERO);
                return s.guard.rules.quiet(true,delta.horizontalDistance());
            }
            return p.level().isClientSide && p.isLocalPlayer() && ClientMovement.active(p)
                    && ClientMovement.rules().quiet(true,p.getDeltaMovement().horizontalDistance());
        }
    }

    static boolean quietForBots(ServerPlayer p) {
        return state().sessions.containsKey(p)?silent(p):p.isShiftKeyDown();
    }
}
