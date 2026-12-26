package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * C4 爆炸 demo 引擎。
 *
 * <p>地图破坏半径独立于玩家伤害范围。</p>
 */
public final class ExplosionEngine {

    /** 方块破坏半径（格） */
    public static final int BREAK_RADIUS = 8;
    /** 爆心必碎半径（格）：这个范围内不看硬度，直接碎 */
    public static final double GUARANTEED_BREAK_RADIUS = 5.0;
    /** 每 tick 最多写入的方块数 */
    public static final int BREAK_PER_TICK = 400;

    private static final int MAX_OBSTACLES = 6; // debug ray only
    private static final Random RANDOM = new Random();

    /** 待破坏队列（分批写入，避免一次几千个 setBlock 卡主线程） */
    private static final Deque<BlockPos> PENDING = new ArrayDeque<>();
    /** 会被炸飞的方块（数量受限，避免实体爆炸） */
    private static final List<BlockPos> FLYING = new ArrayList<>();
    private static final int MAX_FLYING = 48;
    private static ServerLevel pendingLevel;
    private static Vec3 pendingCenter;

    /** 正在飞的方块展示实体（不会往世界放方块，落地即消失） */
    private static final List<FlyingDisplay> FLYING_DISPLAYS = new ArrayList<>();
    /** 飞散方块落地后真正留在世界里的方块，restore 时要清掉 */
    private static final java.util.Map<ServerLevel, java.util.Map<BlockPos, BlockState>> LANDED = new java.util.IdentityHashMap<>();

    private static final class FlyingDisplay {
        Display.BlockDisplay entity;
        Vec3 velocity;
        int life;
        BlockState state;
    }

    private ExplosionEngine() {
    }

    /**
     * 执行一次爆炸：结算伤害、生成待破坏队列、播放视觉。
     */
    public static void explode(ServerLevel level, Vec3 center, List<String> log) {
        explode(level, center, log, new C4Wave(center));
    }

    static void explode(ServerLevel level, Vec3 center, List<String> log, C4Wave wave) {
        wave.advance(level, Integer.MAX_VALUE);
        log.add(String.format("[PixelStrike] 爆心 %.1f, %.1f, %.1f  传播上限 %d",
                center.x, center.y, center.z, wave.radius));
        float visualRadius = io.github.scsowo.pixelstrike.network.PixelStrikeNetwork.visualRadius(level, center);
        wave.schedule(level, center, visualRadius);
        RoundLoot.impulse(level,center.add(0,.2,0),Math.min(18,wave.radius),1.1);
        RoundUtility.blast(center);
        damagePlayers(level, center, log, wave);
        Guards.blast(level,wave);
        RoundBodies.impulse(level,center,Math.min(18,wave.radius),1.1);
        int queued = queueBreak(level, center);
        log.add("[PixelStrike] 待破坏方块 " + queued + " 个，快照共 " + BlockSnapshot.size() + " 个");
    }

    /** 推进破坏队列，每 tick 调用。 */
    public static void processPending() {
        if (pendingLevel == null) {
            return;
        }
        int processed = 0;
        while (processed < BREAK_PER_TICK && !PENDING.isEmpty()) {
            BlockPos pos = PENDING.poll();
            if (pos == null) {
                continue;
            }
            if (FLYING.contains(pos)) {
                launchBlock(pendingLevel, pendingCenter, pos);
            }
            BlockSnapshot.breakBlock(pendingLevel,pos);
            processed++;
        }
        if (PENDING.isEmpty()) {
            pendingLevel = null;
            FLYING.clear();
        }
    }

    /** 把一块方块变成飞出去的视觉实体（BlockDisplay 不会落地放方块）。 */
    private static void launchBlock(ServerLevel level, Vec3 center, BlockPos pos) {
        BlockState state = BlockSnapshot.get(level, pos);
        if (state == null || state.isAir()) {
            return;
        }

        Display.BlockDisplay display = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        // DATA_BLOCK_STATE_ID 是 private，只能通过 NBT 写入方块状态
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.put("block_state", net.minecraft.nbt.NbtUtils.writeBlockState(state));
        display.load(tag);
        display.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.addFreshEntity(display);

        Vec3 dir = Vec3.atCenterOf(pos).subtract(center);
        if (dir.lengthSqr() < 0.01) {
            dir = new Vec3(RANDOM.nextDouble() - 0.5, 0.5, RANDOM.nextDouble() - 0.5);
        }
        dir = dir.normalize();
        double horizontal = 0.35 + RANDOM.nextDouble() * 0.35;
        double upward = 0.45 + RANDOM.nextDouble() * 0.45;

        FlyingDisplay flying = new FlyingDisplay();
        flying.entity = display;
        flying.velocity = new Vec3(dir.x * horizontal, upward, dir.z * horizontal);
        flying.life = 60;
        flying.state = state;
        FLYING_DISPLAYS.add(flying);
    }

    /** 每 tick 推进飞散方块；落地时把方块真正放到地上并记录位置。 */
    public static void tickFlying() {
        if (FLYING_DISPLAYS.isEmpty()) {
            return;
        }
        Iterator<FlyingDisplay> it = FLYING_DISPLAYS.iterator();
        while (it.hasNext()) {
            FlyingDisplay flying = it.next();
            if (flying.entity.isRemoved() || --flying.life <= 0) {
                flying.entity.discard();
                it.remove();
                continue;
            }

            flying.velocity = flying.velocity.add(0.0, -0.035, 0.0);
            Vec3 next = flying.entity.position().add(flying.velocity);

            BlockPos landPos = BlockPos.containing(next);
            BlockPos below = landPos.below();
            boolean groundHit = !flying.entity.level().getBlockState(below).isAir();

            if (groundHit || !flying.entity.level().getBlockState(landPos).isAir()) {
                // 落地：把方块留在世界里，并记录落点，供 restore 清理
                if (flying.state != null
                        && flying.entity.level().getBlockState(landPos).isAir()
                        && !flying.entity.level().getBlockState(below).isAir()) {
                    flying.entity.level().setBlock(landPos, flying.state, BlockSnapshot.TEMPORARY);
                    LANDED.computeIfAbsent((ServerLevel) flying.entity.level(), k -> new java.util.LinkedHashMap<>()).put(landPos, flying.state);
                }
                flying.entity.discard();
                it.remove();
                continue;
            }

            flying.entity.setPos(next.x, next.y, next.z);
        }
    }

    /** 清掉所有飞散方块实体和它们落地留下的方块。 */
    public static int clearFlyingDisplays(ServerLevel level) {
        if (pendingLevel == level) {
            PENDING.clear();
            FLYING.clear();
            pendingLevel = null;
        }
        int count = 0;
        var iterator = FLYING_DISPLAYS.iterator();
        while (iterator.hasNext()) {
            var flying = iterator.next();
            if (flying.entity.level() != level) continue;
            flying.entity.discard();
            iterator.remove();
            count++;
        }

        // 清掉落地残留的方块
        for (java.util.Map.Entry<BlockPos, BlockState> entry : LANDED.getOrDefault(level, java.util.Map.of()).entrySet()) {
            BlockState current = level.getBlockState(entry.getKey());
            if (current.getBlock() == entry.getValue().getBlock()) {
                level.setBlock(entry.getKey(), Blocks.AIR.defaultBlockState(), BlockSnapshot.TEMPORARY);
                count++;
            }
        }
        LANDED.remove(level);
        return count;
    }

    static void reset() {
        LANDED.clear();
        FLYING_DISPLAYS.clear();
        FLYING.clear();
        PENDING.clear();
        pendingLevel = null;
        pendingCenter = null;
    }

    public static boolean isBreaking() {
        return pendingLevel != null;
    }

    public static int pendingCount() {
        return PENDING.size();
    }

    // ---------------------------------------------------------------- 伤害

    private static void damagePlayers(ServerLevel level, Vec3 center, List<String> log, C4Wave wave) {
        for (ServerPlayer player : level.players()) {
            var loss = wave.predict(player);
            float damage = loss.total();
            if (damage > loss.base()) GlassRound.hit(player.getUUID(), level.getGameTime());
            if (damage <= 0) continue;
            Vec3 eye = player.getEyePosition();
            double distance = center.distanceTo(eye);
            float healthBefore = player.getHealth();
            if (damage >= healthBefore) {
                player.hurt(level.damageSources().explosion(null, null), 1000.0f);
            } else {
                RoundDemo.recordHit(player,level.damageSources().explosion(null,null),damage);
                player.setHealth(healthBefore - damage);
            }
            float healthAfter = player.getHealth();
            boolean lethal = !player.isAlive();

            // 冲击波击退：越靠近爆心推力越大，近处几乎无法站稳
            double knockback = loss.base() <= 0 ? 0 : Math.pow(Math.max(0, 1.0 - distance / wave.radius), 1.6);
            if (knockback > 0.02 && !lethal) {
                Vec3 away=new Vec3(eye.x-center.x,0,eye.z-center.z);
                if(away.lengthSqr()<.001) away=Vec3.directionFromRotation(0,player.getYRot()).reverse();
                Vec3 dir=away.normalize();
                double power=Math.min(1,Math.sqrt(knockback)*Math.min(1,damage/4.0));
                Vec3 old=player.getDeltaMovement();
                double shove=power*1.25;
                player.setDeltaMovement(old.x*.4+dir.x*shove,Math.min(0,old.y),old.z*.4+dir.z*shove);
                player.hurtMarked=true;
                io.github.scsowo.pixelstrike.network.PixelStrikeNetwork.impact(player,dir,power);
            }

            log.add(String.format(
                    "[PixelStrike] %s  距离 %.1f  预计掉血 %.1f  护甲 %d  实际掉血 %.1f  致死=%b  "
                            + "血 %.1f/%.1f  击退 %.2f",
                    player.getGameProfile().getName(), distance, damage,
                    player.getArmorValue(), healthBefore - healthAfter, lethal,
                    healthBefore, player.getMaxHealth(), knockback));
        }
    }

    /**
     * 沿爆心到目标的射线逐段推进，数出一共穿过几层方块。
     *
     * <p>三个防误判措施：
     * 起点抬高 0.15 格，避免起点卡在脚下地面方块里；
     * 同一个方块只计一次；
     * 命中后推进 0.1 格，推进不足时跳到 0.5 格。</p>
     */
    private static int countObstacles(ServerLevel level, Vec3 from, Vec3 to) {
        int count = 0;
        Vec3 start = from.add(0.0, 0.15, 0.0);
        Vec3 direction = to.subtract(start);
        double total = direction.length();
        if (total < 0.01) {
            return 0;
        }
        Vec3 unit = direction.scale(1.0 / total);
        BlockPos lastPos = null;

        for (int i = 0; i < MAX_OBSTACLES; i++) {
            BlockHitResult hit = level.clip(new ClipContext(
                    start, to,
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    null));

            if (hit.getType() == HitResult.Type.MISS) {
                break;
            }

            BlockPos pos = hit.getBlockPos();
            if (pos.equals(lastPos)) {
                // 同一个方块被反复命中：推进一大步，不重复计数
                start = start.add(unit.scale(0.5));
                if (start.distanceTo(to) < 0.1) {
                    break;
                }
                continue;
            }

            lastPos = pos;
            count++;

            start = hit.getLocation().add(unit.scale(0.1));
            if (start.distanceTo(to) < 0.1) {
                break;
            }
        }
        return count;
    }

    // ---------------------------------------------------------------- 破坏

    private static boolean isProtected(BlockState state) {
        return state.is(Blocks.BEDROCK)
                || state.is(Blocks.BARRIER)
                || state.is(Blocks.COMMAND_BLOCK)
                || state.is(Blocks.CHAIN_COMMAND_BLOCK)
                || state.is(Blocks.REPEATING_COMMAND_BLOCK)
                || state.is(Blocks.STRUCTURE_BLOCK)
                || state.is(Blocks.JIGSAW)
                || state.is(Blocks.END_PORTAL_FRAME);
    }

    /** 扫描球体范围，把要破坏的方块记录快照并入队。 */
    private static int queueBreak(ServerLevel level, Vec3 center) {
        PENDING.clear();
        FLYING.clear();
        pendingLevel = level;
        pendingCenter = center;
        BlockPos origin = BlockPos.containing(center);
        int queued = 0;

        for (BlockPos pos : BlockPos.betweenClosed(
                origin.offset(-BREAK_RADIUS, -BREAK_RADIUS, -BREAK_RADIUS),
                origin.offset(BREAK_RADIUS, BREAK_RADIUS, BREAK_RADIUS))) {

            Vec3 blockCenter = Vec3.atCenterOf(pos);
            double distance = center.distanceTo(blockCenter);
            if (distance > BREAK_RADIUS) {
                continue;
            }

            BlockState state = level.getBlockState(pos);
            if (state.isAir() || GlassRound.glass(state) || isProtected(state)) {
                continue;
            }

            float hardness = state.getDestroySpeed(level, pos);
            if (hardness < 0.0f) {
                continue;
            }

            double distanceChance;
            if (distance <= GUARANTEED_BREAK_RADIUS) {
                // 爆心：不看硬度，必碎
                distanceChance = 1.0;
            } else {
                // 5~8 格：从 100% 线性降到 35%
                double t = (distance - GUARANTEED_BREAK_RADIUS) / (BREAK_RADIUS - GUARANTEED_BREAK_RADIUS);
                distanceChance = 1.0 - t * 0.65;
            }
            double hardnessChance = 1.0 / (1.0 + hardness * 0.15);
            double chance = distance <= GUARANTEED_BREAK_RADIUS ? 1.0 : distanceChance * hardnessChance;

            if (RANDOM.nextDouble() < chance) {
                BlockSnapshot.record(level, pos, state);
                BlockPos immutable = pos.immutable();
                PENDING.add(immutable);
                // 靠近爆心的方块额外标记为「会被炸飞」
                if (distance <= 6.0 && FLYING.size() < MAX_FLYING && !state.hasBlockEntity()
                        && !(state.getBlock() instanceof net.minecraft.world.level.block.FallingBlock)) {
                    FLYING.add(immutable);
                }
                queued++;
            }
        }
        return queued;
    }

    // ---------------------------------------------------------------- 视觉

    /** 蓝白球面粒子：爆炸扩张 + 电火花。 */
    public static void spawnBall(ServerLevel level, Vec3 center, double radius) {
        if (radius <= 0.1) {
            return;
        }
        int points = Math.max(40, (int) (radius * radius * 3.0));
        for (int i = 0; i < points; i++) {
            double u = RANDOM.nextDouble();
            double v = RANDOM.nextDouble();
            double theta = 2.0 * Math.PI * u;
            double phi = Math.acos(2.0 * v - 1.0);
            double sinPhi = Math.sin(phi);

            double x = center.x + sinPhi * Math.cos(theta) * radius;
            double y = center.y + Math.cos(phi) * radius;
            double z = center.z + sinPhi * Math.sin(theta) * radius;

            level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.0, 0.0, 0.0, 0.02);
        }

        // 球面上再撒一层电火花
        int sparks = Math.max(20, points / 4);
        for (int i = 0; i < sparks; i++) {
            double u = RANDOM.nextDouble();
            double v = RANDOM.nextDouble();
            double theta = 2.0 * Math.PI * u;
            double phi = Math.acos(2.0 * v - 1.0);
            double sinPhi = Math.sin(phi);

            double x = center.x + sinPhi * Math.cos(theta) * radius;
            double y = center.y + Math.cos(phi) * radius;
            double z = center.z + sinPhi * Math.sin(theta) * radius;

            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, z, 1, 0.0, 0.0, 0.0, 0.1);
        }
    }

    /** 科技感警告环：蓝火 + 电火花。 */
    public static void spawnRing(ServerLevel level, Vec3 center, double radius) {
        int points = 96;
        for (int i = 0; i < points; i++) {
            double angle = 2.0 * Math.PI * i / points;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, center.y + 0.15, z, 1, 0.0, 0.0, 0.0, 0.0);
            if (i % 3 == 0) {
                level.sendParticles(ParticleTypes.END_ROD, x, center.y + 0.3, z, 1, 0.0, 0.01, 0.0, 0.0);
            }
        }
    }

    /** 爆心闪光。 */
    public static void spawnFlash(ServerLevel level, Vec3 center) {
        level.sendParticles(ParticleTypes.FLASH, center.x, center.y + 0.5, center.z, 12, 0.6, 0.6, 0.6, 0.0);
        level.sendParticles(ParticleTypes.GLOW, center.x, center.y + 0.5, center.z, 40, 1.2, 1.2, 1.2, 0.05);
    }

    public static int debugObstacles(ServerLevel level, Vec3 from, Vec3 to) {
        return countObstacles(level, from, to);
    }

    public static List<String> newLog() {
        return new ArrayList<>();
    }
}
