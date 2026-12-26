package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.PacketDistributor;
import java.util.*;

/** Read the actual use/hold clocks. Rendering never owns or advances the interaction. */
public record ObjectiveAction(int duration,int elapsed) {
    private static final Map<LivingEntity,Integer> actors=new IdentityHashMap<>();

    static ObjectiveAction current(LivingEntity actor) {
        if(!actor.isAlive() || actor.isRemoved()) return null;
        if(actor instanceof ServerPlayer p) {
            if(p.getUseItem().getItem() instanceof C4Item)
                return new ObjectiveAction(C4Item.PLANT_TICKS,p.getTicksUsingItem());
            return Defuse.action(p);
        }
        if(actor instanceof Guards.Guard g && g.progress>0 && g.t!=DemoC4.isActive()
                && (g.t?RoundLoot.current(g.pack):!RoundDemo.resultPhase()))
            return new ObjectiveAction(g.t?C4Item.PLANT_TICKS:g.loadout.kit()?HoldClock.KIT_DURATION:HoldClock.DURATION,g.progress);
        return null;
    }

    public static boolean busy(LivingEntity actor) {return current(actor)!=null;}

    void write(CompoundTag tag) {
        tag.putInt("duration",duration);
        tag.putInt("elapsed",elapsed);
    }

    static void start(LivingEntity actor) {actors.put(actor,-1);}
    public static void clear() {actors.clear();}

    public static void tick() {
        var it=actors.entrySet().iterator();
        while(it.hasNext()) {
            var entry=it.next();
            var actor=entry.getKey();
            if(actor.isRemoved()) {it.remove();continue;}
            var action=current(actor);
            if(action==null) it.remove();
            else {
                if(entry.getValue()>=0 && action.elapsed>=entry.getValue()
                        && actor.tickCount%4!=0) continue;
                entry.setValue(action.elapsed);
            }
            var tag=new CompoundTag();
            tag.putString("overlay","hands");
            tag.putUUID("actor",actor.getUUID());
            tag.putBoolean("paused",RoundDemo.paused());
            if(action!=null) action.write(tag);
            PixelStrikeNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->actor),
                    new ArenaPackets.Radar(tag));
        }
    }
}
