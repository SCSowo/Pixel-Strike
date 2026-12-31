package io.github.scsowo.pixelstrike.demo;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;

import java.util.List;

/**
 * demo 用的 C4 倒计时与爆炸动画。
 *
 * <p>阶段 1c：科技感配色、分批破坏、闪光与电子音效。</p>
 */
public final class DemoC4 {

    public static final int DEFAULT_SECONDS = 40;

    static final class State {
        ServerLevel level;
        Vec3 center;
        int totalTicks;
        int ticksLeft;
        boolean active;
        C4Wave wave;
        final java.util.Map<ServerPlayer,DamagePreview> previews=new java.util.WeakHashMap<>();
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    private static void clearPreviews() {
        var roomState=state();
        if(roomState.level!=null) for(var p:roomState.level.players()) {
            var preview=roomState.previews.get(p);
            if(preview!=null && preview.value()>0) PixelStrikeNetwork.sendDamage(p,0);
        }
        roomState.previews.clear();
    }

    private DemoC4() {
    }

    public static void plant(ServerPlayer planter, Vec3 pos, int seconds) {
        plant(planter.serverLevel(),planter.getUUID(),pos,seconds);
    }
    static void plant(ServerLevel world,java.util.UUID id,Vec3 pos,int seconds) {
        var roomState=state();
        if (roomState.active) cancel();
        Defuse.clearModel();
        roomState.wave = new C4Wave(pos);
        roomState.level = world;
        roomState.center = pos;
        roomState.totalTicks = Math.max(1, seconds) * 20;
        roomState.ticksLeft = roomState.totalTicks;
        roomState.active = true;
        RoundDemo.planted(world,id);
        Defuse.begin(roomState.level);
        C4Sound.armed(roomState.level,roomState.center);
        C4Sound.fuse(roomState.level,roomState.center,roomState.totalTicks);
    }

    private static void stopFinalTone() {
        var roomState=state();
        if(roomState.active && roomState.level!=null && roomState.ticksLeft<=ObjectiveTime.FINAL_TICKS) C4Sound.stopFinal(roomState.level);
    }

    public static void reset() {
        var roomState=state();
        stopFinalTone();
        Defuse.end();
        roomState.previews.clear();
        RoundDemo.reset();
        roomState.level = null;
        roomState.center = null;
        roomState.active = false;
        roomState.wave = null;
        roomState.ticksLeft = 0;
        GlassRound.reset();
        ExplosionEngine.reset();
        BlockSnapshot.clear();
    }

    public static void cancel() {
        Defuse.end();
        deactivate();
    }

    private static void deactivate() {
        stopFinalTone();
        state().active = false;
        state().wave = null;
        state().ticksLeft = 0;
        clearPreviews();
    }

    public static boolean isActive() {
        return state().active;
    }

    static C4Wave wave() {
        return state().wave;
    }

    static int totalTicks() { return state().totalTicks; }
    static ServerLevel world() { return state().level; }

    public static int ticksLeft() {
        return state().ticksLeft;
    }

    public static Vec3 center() {
        return state().center;
    }

    public static void tick(MinecraftServer server) {
        var roomState=state();
        if (roomState.level == null) {
            return;
        }

        // 分批写入待破坏方块（每 tick 最多 400 个）
        ExplosionEngine.processPending();
        // 推进飞散方块（BlockDisplay，落地即消失）
        ExplosionEngine.tickFlying();

        if (!roomState.active) {
            Defuse.refreshModel();
            return;
        }

        if (RoundDemo.paused()) {
            if (roomState.level.getGameTime()%10==0) Defuse.sync();
            return;
        }
        // Keep the fuse running until the next round. finished() only scores PLANTED.
        boolean decided=RoundDemo.resultPhase();
        if(decided && roomState.level.getGameTime()%5==0) Defuse.sync();
        roomState.ticksLeft--;
        if (!decided && roomState.ticksLeft > 0 && Defuse.tick()) {
            deactivate();
            Defuse.finish();
            C4Sound.disarmed(roomState.level,roomState.center);
            RoundDemo.finished(roomState.level,true);
            return;
        }

        roomState.wave.advance(roomState.level, 12000);
        if (roomState.ticksLeft > 0 && (roomState.ticksLeft % 2 == 0 || roomState.ticksLeft == 1)) {
            for (ServerPlayer player : roomState.level.players()) {
                var preview=roomState.previews.computeIfAbsent(player,p->new DamagePreview());
                if(preview.update(roomState.wave.estimate(player),roomState.level.getGameTime()))
                    PixelStrikeNetwork.sendDamage(player,preview.value());
            }
        }

        C4Sound.fuse(roomState.level,roomState.center,roomState.ticksLeft);

        if (roomState.ticksLeft <= 0) {
            detonate();
        }
    }

    private static void detonate() {
        var roomState=state();
        stopFinalTone();
        PixelStrike.LOGGER.info("C4 detonation afterDecision={}",RoundDemo.resultPhase());
        Defuse.end();
        roomState.active = false;

        List<String> log = ExplosionEngine.newLog();
        ExplosionEngine.explode(roomState.level, roomState.center, log, roomState.wave);
        roomState.wave = null;

        // 回合结束冲击波独立于伤害和方块破坏。
        ExplosionEngine.spawnFlash(roomState.level, roomState.center);
        PixelStrikeNetwork.sendExplosion(roomState.level, roomState.center, ExplosionEngine.BREAK_RADIUS);

        C4Sound.detonate(roomState.level,roomState.center);

        // 爆炸后清掉血条预览
        clearPreviews();

        RoundDemo.finished(roomState.level,false);
        for (String line : log) {
            PixelStrike.LOGGER.info(line);
        }
    }

    public static String status() {
        if (!state().active) {
            return "C4: 未安放";
        }
        return String.format("C4: %.1f 秒后爆炸  待破坏 %d 个  快照 %d 个",
                state().ticksLeft / 20.0, ExplosionEngine.pendingCount(), BlockSnapshot.size());
    }
}
