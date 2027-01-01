package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.*;
import static io.github.scsowo.pixelstrike.demo.RoundLoot.*;

final class WatchFrame {
    private record Sent(int target,CompoundTag bar,int duration,int elapsed,long tick,long fullTick,
                        boolean passive,boolean paused) {}
    static final class State {
        final WatchFrame live=new WatchFrame();
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    private final Map<ServerGamePacketListenerImpl,Sent> last=new WeakHashMap<>();
    private final Map<LivingEntity,CompoundTag> samples=new IdentityHashMap<>();
    private long sampledAt;

    static void clear() {
        state().live.last.clear();
        state().live.samples.clear();
    }

    static void forget(ServerPlayer viewer) {
        state().live.last.remove(viewer.connection);
    }

    static void endPassive(ServerPlayer viewer) {
        var last=state().live.last.get(viewer.connection);
        if(last==null || !last.passive) return;
        forget(viewer);
        ArenaPackets.send(viewer,new ArenaPackets.Watch(-2));
    }

    static void send(ServerPlayer viewer,LivingEntity target,boolean passive,boolean force) {
        var packet=state().live.next(viewer,target,passive,force,viewer.level().getGameTime(),
                ObjectiveAction.current(target),RoundDemo.paused());
        if(packet!=null) ArenaPackets.send(viewer,packet);
    }

    // Viewers share one immutable hotbar snapshot per target and server tick.
    private CompoundTag sample(LivingEntity target,long now) {
        if(now!=sampledAt) {
            samples.clear();
            sampledAt=now;
        }
        return samples.computeIfAbsent(target,WatchFrame::bar);
    }

    ArenaPackets.Watch next(ServerPlayer viewer,LivingEntity target,boolean passive,boolean force,long now,
                            ObjectiveAction motion,boolean paused) {
        var old=last.get(viewer.connection);
        int id=target.getId();
        long age=old==null?-1:now-old.tick;
        boolean refresh=force || old==null || WatchRules.refresh(old.target,id,old.passive,passive,age);
        // WatchHud retains the slots across heartbeats and times out after 15 ticks.
        // Piggyback a recovery snapshot on an idle heartbeat every five seconds.
        boolean full=refresh && (force || old==null || old.target!=id || old.passive!=passive
                || age<0 || age>15 || now-old.fullTick>=100);
        int duration=motion==null?0:motion.duration(),elapsed=motion==null?0:motion.elapsed();
        boolean transition=full || duration!=old.duration || elapsed<old.elapsed || paused!=old.paused;
        boolean due=refresh || transition || duration>0 && !paused && age>=4;
        if(!due && now%3!=0) return null;
        var bar=transition || now%3==0?sample(target,now):old.bar;
        boolean changed=full || !bar.equals(old.bar);
        if(!due && !changed) return null;

        var frame=new CompoundTag();
        if(motion!=null) motion.write(frame);
        if(changed) frame.put("bar",bar);
        if(passive) frame.putInt("camera",id);
        frame.putBoolean("paused",paused);
        last.put(viewer.connection,new Sent(id,bar,duration,elapsed,now,changed?now:old.fullTick,passive,paused));
        return new ArenaPackets.Watch(passive?-2:id,frame);
    }

    static CompoundTag bar(LivingEntity target) {
        var bar=new CompoundTag();
        if(RoundDemo.ffa()) bar.putBoolean("ffa",true);
        else Shop.balance(target.getUUID(),bar);
        if(target instanceof ServerPlayer p) {
            var inv=p.getInventory();
            bar.putInt("selected",inv.selected);
            for(int i=0;i<9;i++) slot(bar,i,inv.getItem(i));
            slot(bar,9,p.getOffhandItem());
        } else if(target instanceof Guards.Guard bot) {
            var kit=bot.loadout;
            slot(bar,PRIMARY_SLOT,kit.primary());
            slot(bar,PISTOL_SLOT,kit.pistol());
            slot(bar,KNIFE_SLOT,startingKnife());
            if(bot.t) slot(bar,OBJECTIVE_SLOT,bot.pack);
            else if(kit.kit()) slot(bar,OBJECTIVE_SLOT,new ItemStack(Items.SHEARS));
            int i=FIRST_UTILITY;
            for(var kind:kit.utilities()) {
                if(i>=FREE_SLOT) break;
                slot(bar,i++,kind.stack());
            }
            boolean pistol=kit.primary().isEmpty() || !kit.pistol().isEmpty() && bot.getMainHandItem()==kit.pistol();
            boolean planting=bot.t && bot.progress>0 && !bot.pack.isEmpty();
            boolean knife=RoundLoot.matchKnife(bot.getMainHandItem());
            bar.putInt("selected",planting?OBJECTIVE_SLOT:knife?KNIFE_SLOT:pistol?PISTOL_SLOT:PRIMARY_SLOT);
        }
        return bar;
    }

    // Send only visible icons and ammo, never full inventory NBT or purchase receipts.
    private static void slot(CompoundTag bar,int index,ItemStack stack) {
        if(stack.isEmpty()) return;
        var knife=KnifeLoadout.icon(stack);
        if(knife!=null) {bar.put(Integer.toString(index),knife);return;}
        var icon=new ItemStack(stack.getItem(),stack.getCount());
        var tag=stack.getTag();
        if(tag!=null && tag.contains("GunId")) {
            for(String key:List.of("GunId","GunFireMode","GunCurrentAmmoCount","HasBulletInBarrel","DummyAmmo"))
                if(tag.contains(key)) icon.getOrCreateTag().put(key,tag.get(key).copy());
            int capacity=MatchSupply.capacity(stack);
            if(capacity>0) icon.getOrCreateTag().putInt("ammoCapacity",capacity);
        }
        bar.put(Integer.toString(index),icon.save(new CompoundTag()));
    }
}
