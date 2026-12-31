package io.github.scsowo.pixelstrike.demo;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import java.util.*;

// Only camera poses are buffered, never written to disk. World rendering stays live.
final class Director {
    private record Pose(Vec3 eye,float yaw,float pitch) {}
    static final class State {
        final Map<UUID,Deque<Pose>> recent=new HashMap<>();
        final Map<Boolean,List<Pose>> cuts=new HashMap<>();
        final Map<UUID,Long> started=new HashMap<>();
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    static void clear() {state().recent.clear();state().cuts.clear();state().started.clear();}
    static void resetViewer(UUID id) {state().started.remove(id);}
    static void remember(LivingEntity entity) {
        if(entity==null || !entity.isAlive() || entity.isSpectator()) return;
        var q=state().recent.computeIfAbsent(entity.getUUID(),k->new ArrayDeque<>());
        if(q.size()>=60) q.removeFirst();
        q.addLast(new Pose(entity.getEyePosition(),entity.getYHeadRot(),entity.getXRot()));
    }
    static void cut(Boolean defeated,UUID killer) {
        if(defeated==null) return;
        var q=state().recent.get(killer);
        if(q!=null) state().cuts.put(defeated,List.copyOf(q));
    }
    static void focus(ServerPlayer p,Boolean team,Vec3 home) {
        long now=p.level().getGameTime();
        var dropped=RoundLoot.onFloor();
        Vec3 bomb=DemoC4.isActive() || Defuse.hasModel()?Defuse.modelCenter(DemoC4.center()):
                dropped!=null?dropped.position().add(0,.2,0):null;
        var frames=state().cuts.get(team);
        int frame=WatchRules.replayFrame(state().started,p.getUUID(),now,bomb==null && frames!=null?frames.size():0);
        if(bomb!=null) {
            Vec3 best=bomb;
            for(int i=0;i<8;i++) {
                double angle=i*Math.PI/4;
                var end=bomb.add(Math.cos(angle)*3,2.2,Math.sin(angle)*3);
                var point=p.level().clip(new ClipContext(bomb,end,ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,p)).getLocation();
                if(point.distanceToSqr(bomb)>best.distanceToSqr(bomb)) best=point;
            }
            var eye=best.lerp(bomb,.13);
            var v=bomb.subtract(eye);
            set(p,new Pose(eye,(float)Math.toDegrees(Math.atan2(-v.x,v.z)),
                    (float)-Math.toDegrees(Math.atan2(v.y,v.horizontalDistance()))));
        } else if(frame>=0) {
            set(p,frames.get(frame));
        } else set(p,new Pose(home.add(0,1.62,0),p.getYRot(),p.getXRot()));
    }
    private static void set(ServerPlayer p,Pose pose) {
        if(p.getEyePosition().distanceToSqr(pose.eye)<.0001 && Math.abs(pose.yaw-p.getYRot())<1 && Math.abs(pose.pitch-p.getXRot())<1) return;
        p.connection.teleport(pose.eye.x,pose.eye.y-p.getEyeHeight(),pose.eye.z,pose.yaw,pose.pitch);
    }
}
