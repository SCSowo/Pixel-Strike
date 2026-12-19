package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

final class DamageReport {
    private record Shot(UUID shooter,UUID target,String gun,boolean head,long tick) {}
    private record Key(String name,String weapon,boolean friendly) {}
    private static final class Line {
        float hp;
        int hits,heads;
        final Set<UUID> bullets=new HashSet<>();
    }
    private static final Map<UUID,Shot> shots=new HashMap<>();
    private static final Map<UUID,Map<Key,Line>> taken=new HashMap<>();
    private static final Map<UUID,String> lastWeapon=new HashMap<>();
    static void clear() { taken.clear(); shots.clear(); lastWeapon.clear(); }
    static void shot(Entity bullet,Entity from,ServerPlayer to,String gun,boolean head) {
        if(bullet==null) return;
        long now=to.level().getGameTime();
        shots.values().removeIf(s->s.tick!=now);
        shots.put(bullet.getUUID(),new Shot(from.getUUID(),to.getUUID(),gun,head,now));
    }
    static String last(ServerPlayer victim) { return lastWeapon.getOrDefault(victim.getUUID(),""); }
    static void hit(ServerPlayer p,DamageSource damage,float hp) {
        if(!RoundDemo.inPlay(p) || !RoundDemo.participant(p) || !(hp>0)) return;
        var from=damage.getEntity() instanceof ServerPlayer a ? a:null;
        var direct=damage.getDirectEntity();
        var shot=direct==null ? null:shots.get(direct.getUUID());
        if(shot!=null && (damage.getEntity()==null || !shot.shooter.equals(damage.getEntity().getUUID()) ||
                !shot.target.equals(p.getUUID()) || shot.tick!=p.level().getGameTime())) shot=null;
        String weapon=damage.getMsgId();
        if(damage.getEntity() instanceof Guards.Guard g && g.getMainHandItem().hasTag()) weapon=g.getMainHandItem().getTag().getString("GunId");
        if(from==null && DemoC4.isActive() && weapon.equals("explosion")) weapon="C4";
        if(shot!=null) weapon=shot.gun;
        else if(from!=null) {
            var held=from.getMainHandItem();
            if(direct==from && RoundLoot.blade(held)) weapon="knife";
            else if(direct!=from && RoundLoot.gun(held) && held.hasTag()) weapon=held.getTag().getString("GunId");
        }
        lastWeapon.put(p.getUUID(),weapon);
        boolean ally=from!=null && from!=p && RoundDemo.attacker(from)==RoundDemo.attacker(p);
        var key=new Key(from==null ? Guards.id(damage.getEntity())==null?"—":damage.getEntity().getName().getString():from.getGameProfile().getName(),weapon,ally);
        var line=taken.computeIfAbsent(p.getUUID(),k->new LinkedHashMap<>()).computeIfAbsent(key,k->new Line());
        line.hp+=hp;
        if(shot==null || line.bullets.add(direct.getUUID())) {
            line.hits++;
            if(shot!=null && shot.head) line.heads++;
        }
    }
    static ListTag rows(UUID id) {
        var list=new ListTag();
        taken.getOrDefault(id,Map.of()).forEach((k,line)->{
            var n=new CompoundTag();
            n.putString("name",k.name);
            n.putString("weapon",k.weapon.substring(k.weapon.indexOf(':')+1).replace('_',' ').toUpperCase(Locale.ROOT));
            n.putBoolean("friendly",k.friendly);
            n.putInt("hp",Math.round(line.hp));
            n.putInt("hits",line.hits);
            n.putInt("heads",line.heads);
            list.add(n);
        });
        return list;
    }
}