package io.github.scsowo.pixelstrike.demo;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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

    private static ServerLevel level;
    private static Vec3 center;
    private static int totalTicks;
    private static int ticksLeft;
    private static boolean active;
    private static C4Wave wave;
    private static final java.util.Map<ServerPlayer,DamagePreview> previews=new java.util.WeakHashMap<>();

    private static void clearPreviews() {
        if(level!=null) for(var p:level.players()) {
            var preview=previews.get(p);
            if(preview!=null && preview.value()>0) PixelStrikeNetwork.sendDamage(p,0);
        }
        previews.clear();
    }

    /** 爆炸球扩张动画剩余 tick */
    private static int animTicks;
    private static final int ANIM_TOTAL = 16;

    private DemoC4() {
    }

    public static void plant(ServerPlayer planter, Vec3 pos, int seconds) {
        plant(planter.serverLevel(),planter.getUUID(),pos,seconds);
    }
    static void plant(ServerLevel world,java.util.UUID id,Vec3 pos,int seconds) {
        if (active) cancel();
        Defuse.clearModel();
        wave = new C4Wave(pos);
        level = world;
        center = pos;
        totalTicks = Math.max(1, seconds) * 20;
        ticksLeft = totalTicks;
        active = true;
        RoundDemo.planted(world,id);
        Defuse.begin(level);
        C4Sound.armed(level,center);
        animTicks = 0;
    }

    private static void stopFinalTone() {
        if(active && level!=null && ticksLeft<=ObjectiveTime.FINAL_TICKS) C4Sound.stopFinal(level);
    }

    public static void reset() {
        stopFinalTone();
        Defuse.end();
        previews.clear();
        RoundDemo.reset();
        level = null;
        center = null;
        active = false;
        wave = null;
        ticksLeft = animTicks = 0;
        GlassRound.reset();
        ExplosionEngine.reset();
        BlockSnapshot.clear();
    }

    static void endAnimation() {animTicks=0;}

    public static void cancel() {
        endAnimation();
        Defuse.end();
        deactivate();
    }

    private static void deactivate() {
        stopFinalTone();
        active = false;
        wave = null;
        ticksLeft = 0;
        clearPreviews();
    }

    public static boolean isActive() {
        return active;
    }

    static C4Wave wave() {
        return wave;
    }

    static int totalTicks() { return totalTicks; }
    static ServerLevel world() { return level; }

    public static int ticksLeft() {
        return ticksLeft;
    }

    public static Vec3 center() {
        return center;
    }

    public static void tick(MinecraftServer server) {
        if (level == null) {
            return;
        }

        // 分批写入待破坏方块（每 tick 最多 400 个）
        ExplosionEngine.processPending();
        // 推进飞散方块（BlockDisplay，落地即消失）
        ExplosionEngine.tickFlying();

        // 爆炸球由小到大扩散
        if (animTicks > 0) {
            animTicks--;
            float progress = 1.0f - (float) animTicks / ANIM_TOTAL;
            ExplosionEngine.spawnBall(level, center, ExplosionEngine.BREAK_RADIUS * progress);
        }

        if (!active) {
            Defuse.refreshModel();
            return;
        }

        if (RoundDemo.paused()) {
            if (level.getGameTime()%10==0) Defuse.sync();
            return;
        }
        // Keep the fuse running until the next round. finished() only scores PLANTED.
        boolean decided=RoundDemo.resultPhase();
        if(decided && level.getGameTime()%5==0) Defuse.sync();
        ticksLeft--;
        if (!decided && ticksLeft > 0 && Defuse.tick()) {
            deactivate();
            Defuse.finish();
            C4Sound.disarmed(level,center);
            RoundDemo.finished(level,true);
            return;
        }

        wave.advance(level, 12000);
        if (ticksLeft > 0 && (ticksLeft % 2 == 0 || ticksLeft == 1)) {
            for (ServerPlayer player : level.players()) {
                var preview=previews.computeIfAbsent(player,p->new DamagePreview());
                if(preview.update(wave.estimate(player),level.getGameTime()))
                    PixelStrikeNetwork.sendDamage(player,preview.value());
            }
        }

        C4Sound.fuse(level,center,ticksLeft);

        if (ticksLeft <= 0) {
            detonate();
        }
    }

    private static void detonate() {
        stopFinalTone();
        PixelStrike.LOGGER.info("C4 detonation afterDecision={}",RoundDemo.resultPhase());
        Defuse.end();
        active = false;
        animTicks = ANIM_TOTAL;

        List<String> log = ExplosionEngine.newLog();
        ExplosionEngine.explode(level, center, log, wave);
        wave = null;

        // 回合结束冲击波独立于伤害和方块破坏。
        ExplosionEngine.spawnFlash(level, center);
        ExplosionEngine.spawnBall(level, center, 1.5);
        PixelStrikeNetwork.sendExplosion(level, center, ExplosionEngine.BREAK_RADIUS);

        // 爆炸音效：爆炸 + 导管激活
        level.playSound(null, center.x, center.y, center.z,
                SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 6.0f, 1.35f);
        level.playSound(null, center.x, center.y, center.z,
                SoundEvents.CONDUIT_ACTIVATE, SoundSource.BLOCKS, 4.0f, 0.8f);

        // 爆炸后清掉血条预览
        clearPreviews();

        RoundDemo.finished(level,false);
        for (String line : log) {
            PixelStrike.LOGGER.info(line);
        }
    }

    public static String status() {
        if (!active) {
            return "C4: 未安放";
        }
        return String.format("C4: %.1f 秒后爆炸  待破坏 %d 个  快照 %d 个",
                ticksLeft / 20.0, ExplosionEngine.pendingCount(), BlockSnapshot.size());
    }
}
