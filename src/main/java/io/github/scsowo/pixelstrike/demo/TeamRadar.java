package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import java.util.*;

final class TeamRadar {
    static boolean sees(ServerPlayer p,Vec3 target) {
        Vec3 eye=p.getEyePosition();
        Vec3 delta=target.subtract(eye);
        if (!inCone(delta,p.getLookAngle()) || !RoundUtility.sees(p,target)) return false;
        return p.serverLevel().clip(new ClipContext(eye,target,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS;
    }

    static boolean inCone(Vec3 delta,Vec3 facing) {
        return delta.lengthSqr()<=160*160 && facing.dot(delta.normalize())>=0.64;
    }

    private static void capture(CompoundTag data,int round) {
        data.putInt("round",round);
        data.putLong("matchId",MatchArchive.matchId());
        data.putInt("replayRound",round+(RoundDemo.resultPhase()?0:1));
    }

    static void add(ListTag dots,int id,Vec3 pos,int kind) {
        dots.add(new IntArrayTag(new int[]{id,(int)Math.round(pos.x*8),(int)Math.round(pos.z*8),kind,(int)Math.round(pos.y*8)}));
    }

    // Only RoundDemo's non-participant audience may receive the full set of dots.
    static void broadcast(CompoundTag arena,List<ServerPlayer> audience,ListTag dots,int round,int carrier) {
        var data=arena.copy();
        data.remove("corner");
        capture(data,round);
        data.putBoolean("broadcast",true);
        if(carrier!=0) data.putInt("carrierId",carrier);
        data.putIntArray("loot",RoundLoot.manualIds());
        data.putBoolean("locked",true);
        data.putBoolean("planted",DemoC4.isActive());
        if(DemoC4.isActive()) add(dots,-1,DemoC4.center(),2);
        data.put("dots",dots);
        var message=new ArenaPackets.Radar(data);
        for(var viewer:audience) ArenaPackets.send(viewer,message);
    }

    static void send(CompoundTag arena,List<ServerPlayer> audience,List<ServerPlayer> alive,
                     Map<UUID,Boolean> teams,boolean solo,boolean planted,boolean live,int round) {
        List<ItemEntity> dropped=new ArrayList<>();
        if (live && !alive.isEmpty()) {
            Set<ItemEntity> nearby=new LinkedHashSet<>();
            for (var p:alive) {
                nearby.addAll(p.serverLevel().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(48,24,48),
                        item -> RoundLoot.current(item.getItem())));
            }
            dropped.addAll(nearby);
        }
        for (boolean t:new boolean[]{false,true}) {
            if (solo && t) continue;
            var viewers=alive.stream().filter(p->solo || teams.get(p.getUUID())==t).toList();
            var dots=new ListTag();
            int carrier=0;
            for (var other:alive) {
                boolean ally=solo || teams.get(other.getUUID())==t;
                if(ally && (t || solo) && RoundLoot.carries(other)) carrier=other.getId();
                if (ally || (!other.isInvisible() && viewers.stream().anyMatch(v ->
                        sees(v,other.getEyePosition()) || sees(v,other.position().add(0,0.95,0)))))
                    add(dots,other.getId(),other.position(),ally ? 0 : 1);
            }
            for(var id:Guards.ids) if(Guards.alive(id)) {
                var bot=Guards.body(id);
                boolean ally=teams.get(id)==t;
                if(t && ally && bot instanceof Guards.Guard g && RoundLoot.current(g.pack)) carrier=g.getId();
                if(ally || viewers.stream().anyMatch(v->sees(v,bot.getEyePosition())))
                    add(dots,bot.getId(),bot.position(),ally?0:1);
            }
            for (var item:dropped) {
                if (viewers.stream().anyMatch(v->sees(v,item.position().add(0,0.15,0))))
                    add(dots,item.getId(),item.position(),2);
            }
            if (planted && viewers.stream().anyMatch(v->sees(v,Defuse.modelCenter(DemoC4.center()))))
                add(dots,-1,DemoC4.center(),2);
            var data=arena.copy();
            data.remove("corner");
            capture(data,round);
            data.putBoolean("attack",t);
            if(carrier!=0 && !planted) data.putInt("carrierId",carrier);
            if((t || solo) && !planted && !RoundDemo.resultPhase()) {
                var pack=RoundLoot.onFloor();
                if(pack!=null) data.putInt("pickupC4",pack.getId());
            }
            data.putBoolean("planted",planted);
            data.putBoolean("stacking",TeamStack.active());
            data.put("dots",dots);
            data.putIntArray("loot",RoundLoot.manualIds());
            data.putBoolean("locked",viewers.stream().noneMatch(p->RoundDemo.canTakeLoot(p,true)));
            data.putBoolean("equipmentOnly",RoundDemo.resultPhase());
            var message=new ArenaPackets.Radar(data);
            for (var p:audience) if (solo || teams.get(p.getUUID())==t) ArenaPackets.send(p,message);
        }
    }
}
