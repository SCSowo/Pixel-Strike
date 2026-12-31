package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraftforge.network.PacketDistributor;
import java.util.*;

/** Read the actual use/hold clocks. Rendering never owns or advances the interaction. */
public record ObjectiveAction(int duration,int elapsed) {
    static final class State {
        final Map<LivingEntity,Integer> actors=new IdentityHashMap<>();
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    private static void crouch(LivingEntity actor) {
        actor.setSprinting(false);
        if(actor instanceof ServerPlayer p && p.getForcedPose()!=null) return;
        if(actor.getPose()==Pose.STANDING) actor.setPose(Pose.CROUCHING);
    }

    // TaCZ clears Forge's forced pose on its crawl tick. Apply our pose after vanilla's
    // update, without owning Shift or changing another mod's forced pose.
    public static void updatePose(ServerPlayer p) {
        if(state().actors.containsKey(p) && busy(p)) crouch(p);
    }

    private static void release(LivingEntity actor) {
        // Players use vanilla's next pose update, including Shift and headroom checks.
        if(actor instanceof Guards.Guard g) g.leaveCrouch();
    }

    static ObjectiveAction current(LivingEntity actor) {
        if(!actor.isAlive() || actor.isRemoved()) return null;
        if(actor instanceof ServerPlayer p) {
            if(p.getUseItem().getItem() instanceof C4Item)
                return new ObjectiveAction(C4Item.PLANT_TICKS,p.getTicksUsingItem());
            return Defuse.action(p);
        }
        if(actor instanceof Guards.Guard g && g.t!=DemoC4.isActive()) {
            if(g.t) return g.progress>0 && RoundLoot.current(g.pack)?new ObjectiveAction(C4Item.PLANT_TICKS,g.progress):null;
            int elapsed=g.progress>0?g.progress:g.tapElapsed();
            if(elapsed>=0 && !RoundDemo.resultPhase())
                return new ObjectiveAction(g.loadout.kit()?HoldClock.KIT_DURATION:HoldClock.DURATION,elapsed);
        }
        return null;
    }

    public static boolean busy(LivingEntity actor) {return current(actor)!=null;}

    void write(CompoundTag tag) {
        tag.putInt("duration",duration);
        tag.putInt("elapsed",elapsed);
    }

    static void start(LivingEntity actor) {
        state().actors.put(actor,-1);
        crouch(actor);
    }
    public static void clear() {
        state().actors.keySet().forEach(ObjectiveAction::release);
        state().actors.clear();
    }

    public static void tick() {
        var it=state().actors.entrySet().iterator();
        while(it.hasNext()) {
            var entry=it.next();
            var actor=entry.getKey();
            if(actor.isRemoved()) {it.remove();continue;}
            var action=current(actor);
            if(action==null) {
                release(actor);
                it.remove();
            } else {
                if(entry.getValue()>=0 && action.elapsed>=entry.getValue() && actor.tickCount%4!=0) continue;
                entry.setValue(action.elapsed);
            }
            var tag=new CompoundTag();
            tag.putString("overlay","hands");
            tag.putUUID("actor",actor.getUUID());
            tag.putBoolean("paused",RoundDemo.paused());
            if(action!=null) {
                action.write(tag);
                if(action.duration!=C4Item.PLANT_TICKS) {
                    tag.putInt("generation",Defuse.generation());
                    var delta=actor.position().subtract(DemoC4.center());
                    tag.putFloat("facing",delta.horizontalDistanceSqr()<.01
                            ?(float)Math.toRadians(180-actor.yBodyRot):(float)Math.atan2(delta.x,delta.z));
                } else if(actor instanceof ServerPlayer p && p.getUseItem().getItem() instanceof C4Item c4) {
                    var pos=c4.placement(p);
                    if(pos!=null) tag.putLong("placement",pos.asLong());
                }
            }
            PixelStrikeNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->actor),
                    new ArenaPackets.Radar(tag));
        }
    }
}
