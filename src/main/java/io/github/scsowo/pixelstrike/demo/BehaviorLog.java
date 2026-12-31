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
    static final class State {
        final Map<UUID,Integer> ids=new HashMap<>();
        TraceFile file;
        int number,round,slot;
        long origin;
        String match;
        boolean active,solo,failed;
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    private static final List<TraceFile> closing=new ArrayList<>();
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
            if(!opted(p)) state().ids.remove(p.getUUID());
        }
        String msg=opted(p) ? (state().failed?"本场记录写入失败，请联系服主。":
            "已开启，参赛时自动记录。输入 /psrecord off 停止。"):"已关闭。输入 /psrecord on 同意并开启。";
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(HELP+"\n"+msg));
        return 1;
    }
    static void start(ServerLevel w,int selected,boolean test) {
        var roomState=state();
        finish();
        roomState.match=UUID.randomUUID().toString();
        roomState.slot=selected;roomState.solo=test;roomState.number=0;roomState.origin=w.getGameTime();roomState.failed=false;
    }
    static void begin(int n) {state().round=n;state().active=!state().failed;}
    private static boolean eligible(ServerPlayer p) {
        return state().active && !state().failed && !RoundDemo.paused() && RoundDemo.participant(p) && !p.isSpectator()
                && !RoundDemo.eliminated(p) && opted(p);
    }
    private static JsonObject row(ServerPlayer p,String type) {
        var roomState=state();
        if(roomState.file==null) {
            var dir=p.getServer().getWorldPath(LevelResource.ROOT).resolve("pixelstrike/records");
            roomState.file=new TraceFile(dir.resolve(roomState.match+".jsonl.gz"));
            var header=new JsonObject();
            header.addProperty("type","header");header.addProperty("version",1);
            header.addProperty("slot",roomState.slot);header.addProperty("solo",roomState.solo);
            roomState.file.offer(header.toString());
        }
        var j=new JsonObject();
        j.addProperty("type",type);j.addProperty("tick",p.serverLevel().getGameTime()-roomState.origin);
        j.addProperty("round",roomState.round);
        j.addProperty("player",roomState.ids.computeIfAbsent(p.getUUID(),k->++roomState.number));
        j.addProperty("team",roomState.solo?"solo":RoundDemo.team(p));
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
        state().file.offer(j.toString());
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
        target.addProperty("id",state().ids.computeIfAbsent(other.getUUID(),k->++state().number));
        target.add("relative",vector(other.position().subtract(p.position())));
        seen.add(target);
    }
    static void sample(ServerLevel w,RoundClock clock) {
        if(!state().active || state().failed || RoundDemo.paused()) return;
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
            for(var id:Guards.state().ids) if(Guards.body(id) instanceof Guards.Guard g) observe(p,g,g.t==t,seen);
            j.add("seen",seen);
            state().file.offer(j.toString());
        }
    }
    static void result(RoundClock clock,ServerLevel w) {
        var roomState=state();
        if(roomState.active && roomState.file!=null) {
            var j=new JsonObject();j.addProperty("type","result");j.addProperty("round",roomState.round);
            j.addProperty("tick",w.getGameTime()-roomState.origin);
            j.addProperty("value",clock.surrenderedBy()==0?clock.result.name():"SURRENDER");
            roomState.file.offer(j.toString());
        }
        roomState.active=false;
    }
    static void finish() {
        var roomState=state();
        roomState.active=false;roomState.ids.clear();
        if(roomState.file!=null) {roomState.file.finish();closing.add(roomState.file);roomState.file=null;}
    }
    public static void check() {
        if(state().file!=null && state().file.error()!=null) {state().failed=true;finish();}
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
