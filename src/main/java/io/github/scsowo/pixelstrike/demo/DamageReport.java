package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

final class DamageReport {
    private record Shot(UUID shooter,UUID target,String gun,boolean head,long tick) {}
    private record Key(UUID id,String name,boolean friendly) {}
    private static final class Exchange {
        final Line given=new Line(),received=new Line();
        boolean kill,death;
    }
    private static final class Line {
        float hp,headHp;
        String weapon="";
        CompoundTag knife;
        int hits,heads;
        final Set<UUID> bullets=new HashSet<>();
    }
    private static final Map<UUID,Shot> shots=new HashMap<>();
    private static final Map<UUID,Map<Key,Exchange>> taken=new HashMap<>();
    private static final Map<UUID,String> lastWeapon=new HashMap<>();
    private static final Map<UUID,ListTag> previous=new HashMap<>();
    static ListTag previous(UUID id) {return previous.getOrDefault(id,new ListTag());}
    static void nextRound() {
        previous.clear();
        for(UUID id:taken.keySet()) previous.put(id,rows(id));
        taken.clear(); shots.clear(); lastWeapon.clear();
    }
    static void clear() {previous.clear();taken.clear();shots.clear();lastWeapon.clear();}
    static void shot(Entity bullet,Entity from,LivingEntity to,String gun,boolean head) {
        if(bullet==null) return;
        long now=to.level().getGameTime();
        shots.values().removeIf(s->s.tick!=now);
        shots.put(bullet.getUUID(),new Shot(from.getUUID(),to.getUUID(),gun,head,now));
    }
    static String last(UUID victim) { return lastWeapon.getOrDefault(victim,""); }
    static void hit(LivingEntity p,DamageSource damage,float hp) {
        if(!RoundDemo.botPlay() || !(hp>0) || (p instanceof ServerPlayer who && (!RoundDemo.inPlay(who) || !RoundDemo.participant(who)))) return;
        var from=damage.getEntity() instanceof ServerPlayer a ? a:null;
        var direct=damage.getDirectEntity();
        var shot=direct==null ? null:shots.get(direct.getUUID());
        if(shot!=null && (damage.getEntity()==null || !shot.shooter.equals(damage.getEntity().getUUID()) ||
                !shot.target.equals(p.getUUID()) || shot.tick!=p.level().getGameTime())) shot=null;
        String weapon=damage.getMsgId();
        if(damage.getEntity() instanceof Guards.Guard g && g.getMainHandItem().hasTag()) weapon=g.getMainHandItem().getTag().getString("GunId");
        if(from==null && DemoC4.isActive() && weapon.equals("explosion")) weapon="C4";
        if(damage instanceof RoundUtility.Damage hit) weapon=hit.kind.key;
        else if(shot!=null) weapon=shot.gun;
        else if(from!=null) {
            var held=from.getMainHandItem();
            if(direct==from && RoundLoot.blade(held)) weapon="knife";
            else if(direct!=from && RoundLoot.gun(held) && held.hasTag()) weapon=held.getTag().getString("GunId");
        }
        lastWeapon.put(p.getUUID(),weapon);
        var source=damage.getEntity();
        boolean ally=from!=null && p instanceof ServerPlayer victim && from!=p && RoundDemo.attacker(from)==RoundDemo.attacker(victim);
        if(p instanceof ServerPlayer) add(pair(p,source,ally).received,weapon,hp,shot,direct);
        if(from!=null && from!=p && RoundDemo.participant(from)) add(pair(from,p,ally).given,weapon,hp,shot,direct);
    }
    private static Exchange pair(Entity viewer,Entity other,boolean ally) {
        var key=other==null?new Key(null,"—",false):new Key(other.getUUID(),other.getName().getString(),ally);
        return taken.computeIfAbsent(viewer.getUUID(),k->new LinkedHashMap<>()).computeIfAbsent(key,k->new Exchange());
    }
    private static void add(Line line,String weapon,float hp,Shot shot,Entity direct) {
        line.weapon=weapon;
        line.knife=weapon.equals("knife") && direct instanceof ServerPlayer p?KnifeLoadout.icon(p.getMainHandItem()):null;
        line.hp+=hp;
        if(shot!=null && shot.head) line.headHp+=hp;
        if(shot==null || line.bullets.add(direct.getUUID())) {
            line.hits++;
            if(shot!=null && shot.head) line.heads++;
        }
    }
    static void death(UUID killer,UUID victim) {
        if(killer==null) return;
        taken.getOrDefault(killer,Map.of()).forEach((key,e)->{if(victim.equals(key.id)) e.kill=true;});
        taken.getOrDefault(victim,Map.of()).forEach((key,e)->{if(killer.equals(key.id)) e.death=true;});
    }
    private static void put(CompoundTag n,String prefix,Line line) {
        Shop.putIcon(n,prefix,line.weapon,line.knife);
        n.putString(prefix+"weapon",line.weapon.substring(line.weapon.indexOf(':')+1).replace('_',' ').toUpperCase(Locale.ROOT));
        n.putInt(prefix+"hp",Math.round(line.hp));
        n.putInt(prefix+"hits",line.hits);
        n.putInt(prefix+"heads",line.heads);
        n.putInt(prefix+"headHp",Math.round(line.headHp));
    }
    static ListTag rows(UUID id) {
        var list=new ListTag();
        taken.getOrDefault(id,Map.of()).forEach((k,e)->{
            var n=new CompoundTag();
            if(k.id!=null) n.putUUID("id",k.id);
            n.putString("name",k.name);
            n.putBoolean("friendly",k.friendly);
            n.putBoolean("kill",e.kill);n.putBoolean("death",e.death);
            put(n,"",e.received);put(n,"out",e.given);
            if(e.death) list.add(0,n);else list.add(n);
        });
        return list;
    }
}
