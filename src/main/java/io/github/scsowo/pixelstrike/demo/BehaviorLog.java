package io.github.scsowo.pixelstrike.demo;

import com.google.gson.*;
import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class BehaviorLog {
    private static final String KEY="pixelstrike:record_v1";
    private static final Map<UUID,Integer> ids=new HashMap<>();
    private static final List<TraceFile> closing=new ArrayList<>();
    private static TraceFile file;
    private static int number,round,slot;
    private static long origin;
    private static String match;
    private static boolean active,solo,failed;
    private static final String HELP="仅本人可开启。记录本服对局中的位置、视角、移动、装备、可见目标和事件，供服主分析及训练人机。文件留在服务端，关闭后保留已有数据。";
    private static boolean opted(ServerPlayer p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(KEY);
    }
    public static int command(ServerPlayer p,String action) {
        if(!action.equals("status")) {
            var root=p.getPersistentData();
            var saved=root.getCompound(Player.PERSISTED_NBT_TAG);
            saved.putBoolean(KEY,action.equals("on"));
            root.put(Player.PERSISTED_NBT_TAG,saved);
            if(!opted(p)) ids.remove(p.getUUID());
        }
        String msg=opted(p) ? (failed?"本场记录写入失败，请联系服主。":
            "已开启，参赛时自动记录。输入 /psrecord off 停止。"):"已关闭。输入 /psrecord on 同意并开启。";
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(HELP+"\n"+msg));
        return 1;
    }
    static void start(ServerLevel w,int selected,boolean test) {
        finish();
        match=UUID.randomUUID().toString();
        slot=selected;solo=test;number=0;origin=w.getGameTime();failed=false;
    }
    static void begin(int n) {round=n;active=!failed;}
    private static boolean eligible(ServerPlayer p) {
        return active && !failed && !RoundDemo.paused() && RoundDemo.participant(p) && !p.isSpectator()
                && !RoundDemo.eliminated(p) && opted(p);
    }
    private static JsonObject row(ServerPlayer p,String type) {
        if(file==null) {
            var dir=p.getServer().getWorldPath(LevelResource.ROOT).resolve("pixelstrike/records");
            file=new TraceFile(dir.resolve(match+".jsonl.gz"));
            var header=new JsonObject();
            header.addProperty("type","header");header.addProperty("version",1);
            header.addProperty("slot",slot);header.addProperty("solo",solo);
            file.offer(header.toString());
        }
        var j=new JsonObject();
        j.addProperty("type",type);j.addProperty("tick",p.serverLevel().getGameTime()-origin);
        j.addProperty("round",round);
        j.addProperty("player",ids.computeIfAbsent(p.getUUID(),k->++number));
        j.addProperty("team",solo?"solo":RoundDemo.team(p));
        return j;
    }
    static String item(ItemStack s) {
        if(s.isEmpty()) return "empty";
        if(s.hasTag() && s.getTag().contains("GunId")) return s.getTag().getString("GunId");
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }
    static void event(ServerPlayer p,String type,String value) {
        if(p==null || !eligible(p)) return;
        var j=row(p,type);
        j.addProperty("value",value);
        file.offer(j.toString());
    }
    private static double trim(double x) {return Math.round(x*1000)/1000.0;}
    private static JsonArray vector(Vec3 v) {
        var a=new JsonArray();a.add(trim(v.x));a.add(trim(v.y));a.add(trim(v.z));return a;
    }
    private static void observe(ServerPlayer p,LivingEntity other,boolean ally,JsonArray seen) {
        if(other==p || other==null || !other.isAlive() || other.isInvisibleTo(p) || other.level()!=p.level()) return;
        if(!TeamRadar.sees(p,other.getEyePosition()) && !TeamRadar.sees(p,other.position().add(0,.95,0))) return;
        var target=new JsonObject();
        target.addProperty("ally",ally);
        target.addProperty("bot",other instanceof Guards.Guard);
        target.addProperty("id",ids.computeIfAbsent(other.getUUID(),k->++number));
        target.add("relative",vector(other.position().subtract(p.position())));
        seen.add(target);
    }
    static void sample(ServerLevel w,RoundClock clock) {
        if(!active || failed || RoundDemo.paused()) return;
        for(var p:w.players()) {
            if(!eligible(p) || !p.isAlive() || p.getCamera()!=p) continue;
            var j=row(p,"frame");
            Shop.recordGear(p,j);
            j.addProperty("tScore",clock.tScore);j.addProperty("ctScore",clock.ctScore);
            j.addProperty("phase",clock.phase.name());
            j.addProperty("left",clock.phase==RoundClock.Phase.PLANTED?DemoC4.ticksLeft():clock.remaining);
            j.add("pos",vector(p.position()));
            j.addProperty("yaw",trim(p.getYRot()));j.addProperty("pitch",trim(p.getXRot()));
            j.addProperty("ground",p.onGround());j.addProperty("sprint",p.isSprinting());
            j.addProperty("sneak",p.isShiftKeyDown());j.addProperty("hp",p.getHealth());
            j.addProperty("slot",p.getInventory().selected+1);
            var hand=p.getMainHandItem();
            j.addProperty("item",item(hand));
            if(hand.hasTag() && RoundLoot.gun(hand)) {
                var tag=hand.getTag();
                j.addProperty("ammo",tag.getInt("GunCurrentAmmoCount")+(tag.getBoolean("HasBulletInBarrel")?1:0));
                j.addProperty("reserve",tag.getInt("DummyAmmo"));
            }
            j.addProperty("c4",RoundLoot.carries(p));
            j.addProperty("planting",p.isUsingItem() && RoundLoot.current(p.getUseItem()));
            j.addProperty("defusing",Defuse.working(p));
            var seen=new JsonArray();
            boolean t=RoundDemo.attacker(p);
            for(var other:w.players()) if(eligible(other) && other.getCamera()==other)
                observe(p,other,t==RoundDemo.attacker(other),seen);
            for(var id:Guards.ids) if(Guards.body(id) instanceof Guards.Guard g) observe(p,g,g.t==t,seen);
            j.add("seen",seen);
            file.offer(j.toString());
        }
    }
    static void result(RoundClock clock,ServerLevel w) {
        if(active && file!=null) {
            var j=new JsonObject();j.addProperty("type","result");j.addProperty("round",round);
            j.addProperty("tick",w.getGameTime()-origin);
            j.addProperty("value",clock.surrenderedBy()==0?clock.result.name():"SURRENDER");
            file.offer(j.toString());
        }
        active=false;
    }
    static void finish() {
        active=false;ids.clear();
        if(file!=null) {file.finish();closing.add(file);file=null;}
    }
    public static void check() {
        if(file!=null && file.error()!=null) {failed=true;finish();}
        closing.removeIf(f->{
            if(!f.done()) return false;
            if(f.error()!=null) PixelStrike.LOGGER.error("Behavior recording failed",f.error());
            if(f.skipped()>0) PixelStrike.LOGGER.warn("Behavior recording skipped {} rows",f.skipped());
            return true;
        });
    }
    public static void shutdown() {
        finish();
        for(var f:closing) try {f.await();} catch(InterruptedException e) {Thread.currentThread().interrupt();break;}
        check();
    }
}
