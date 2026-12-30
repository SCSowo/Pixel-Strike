package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.ArenaPackets;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;

/** The first positive damage part confirms a hit. TaCZ can split one bullet into two parts. */
final class HeadshotSound {
    private record Hit(int shooter,int target,long tick,boolean helmet) {}
    private static final Map<Entity,Hit> pending=new WeakHashMap<>();

    private HeadshotSound() {}

    static void mark(Entity bullet,ServerPlayer shooter,LivingEntity target,String gun) {
        if(bullet==null || shooter==target || shooter.isSpectator() || !target.isAlive()) return;
        boolean helmet;
        if(RoundDemo.participant(shooter)) {
            if(!RoundDemo.inPlay(shooter)) return;
            if(target instanceof ServerPlayer player && !RoundDemo.inPlay(player)) return;
            // Read before Shop.mitigate wears out the last point. AI equipment is keyed by seat.
            var armor=Shop.armor(target instanceof Guards.Guard g?g.key:target.getUUID());
            helmet=armor!=null && armor.points>0 && armor.helmet;
        } else {
            if(target instanceof Guards.Guard || target instanceof ServerPlayer p && RoundDemo.participant(p)) return;
            if(!CompetitiveGuns.isBuiltInRifle(gun) && !Shop.catalogGun(shooter.serverLevel(),gun)) return;
            helmet=target.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof ArmorItem;
        }
        pending.put(bullet,new Hit(shooter.getId(),target.getId(),target.level().getGameTime(),helmet));
    }

    static void confirm(LivingEntity victim,DamageSource source,float amount) {
        if(!(amount>0) || !(source.getEntity() instanceof ServerPlayer shooter)) return;
        var bullet=source.getDirectEntity();
        var hit=pending.get(bullet);
        if(hit==null || hit.shooter!=shooter.getId() || hit.target!=victim.getId()
                || hit.tick!=victim.level().getGameTime()) return;
        pending.remove(bullet);
        var tag=new CompoundTag();
        tag.putString("overlay","headshot");
        tag.putInt("target",hit.target);
        tag.putInt("bullet",bullet.getId());
        tag.putBoolean("helmet",hit.helmet);
        ArenaPackets.send(shooter,new ArenaPackets.Radar(tag));
    }
}
