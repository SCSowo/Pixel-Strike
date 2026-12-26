package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import java.util.*;

final class WatchFrame {
    private record Sent(int target,CompoundTag bar,int duration,int elapsed,long tick,boolean passive) {}
    private static final Map<ServerPlayer,Sent> last=new WeakHashMap<>();
    static void clear() {last.clear();}

    static void send(ServerPlayer viewer,LivingEntity target,boolean passive,boolean force) {
        long now=viewer.level().getGameTime();
        var old=last.get(viewer);
        int id=target.getId();
        boolean fresh=force || old==null || WatchRules.refresh(old.target,id,old.passive,passive,now-old.tick);
        var frame=new CompoundTag();
        if(!RoundDemo.resultPhase()) {
            if(target instanceof ServerPlayer p) {
                if(p.getUseItem().getItem() instanceof C4Item) {
                    frame.putInt("duration",C4Item.PLANT_TICKS);
                    frame.putInt("elapsed",p.getTicksUsingItem());
                } else Defuse.watch(p,frame);
            } else if(target instanceof Guards.Guard g && g.progress>0 && g.t!=DemoC4.isActive()) {
                frame.putInt("duration",g.t?C4Item.PLANT_TICKS:g.loadout.kit()?HoldClock.KIT_DURATION:HoldClock.DURATION);
                frame.putInt("elapsed",g.progress);
            }
        }
        int duration=frame.getInt("duration"),elapsed=frame.getInt("elapsed");
        boolean action=fresh || duration!=old.duration || elapsed<old.elapsed || duration>0 && now-old.tick>=4;
        if(!action && now%3!=0) return;
        var bar=fresh || now%3==0?bar(target):old.bar;
        boolean changed=fresh || !bar.equals(old.bar);
        if(!action && !changed) return;
        if(changed) frame.put("bar",bar);
        if(passive) frame.putInt("camera",id);
        frame.putBoolean("paused",RoundDemo.paused());
        ArenaPackets.send(viewer,new ArenaPackets.Watch(passive?-2:id,frame));
        last.put(viewer,new Sent(id,bar,duration,elapsed,now,passive));
    }

    private static CompoundTag bar(LivingEntity target) {
        var bar=new CompoundTag();
        var armor=Shop.armor(target.getUUID());
        if(armor!=null) bar.putInt("armor",armor.points);
        if(target instanceof ServerPlayer p) {
            var inv=p.getInventory();
            bar.putInt("selected",inv.selected);
            for(int i=0;i<9;i++) slot(bar,i,inv.getItem(i));
            slot(bar,9,p.getOffhandItem());
        } else if(target instanceof Guards.Guard bot) {
            var kit=bot.loadout;
            slot(bar,0,kit.primary());
            slot(bar,1,kit.pistol());
            bar.putInt("selected",kit.primary().isEmpty()?1:0);
            slot(bar,3,bot.pack);
            if(bot.t && bot.progress>0 && !bot.pack.isEmpty()) bar.putInt("selected",3);
            int i=4;
            for(var kind:kit.utilities()) slot(bar,i++,kind.stack());
            if(kit.kit()) slot(bar,i,new ItemStack(net.minecraft.world.item.Items.SHEARS));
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
        }
        bar.put(Integer.toString(index),icon.save(new CompoundTag()));
    }
}
