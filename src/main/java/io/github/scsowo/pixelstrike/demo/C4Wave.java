package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.HitResult;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

final class C4Wave {
    private final Vec3 center;
    private final BlockPos source;
    private final WaveField field;
    final int radius;
    private final Map<BlockPos, Block> windows = new HashMap<>();

    C4Wave(Vec3 center) {
        this.center = center;
        source = BlockPos.containing(center);
        radius = Config.RADIUS.get();
        field = new WaveField(radius, Config.PEAK.get().floatValue());
    }

    void advance(ServerLevel level, int budget) {
        core(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        field.advance(budget, (x, y, z) -> {
            pos.set(source.getX() + x, source.getY() + y, source.getZ() + z);
            if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) return true;
            var state = level.getBlockState(pos);
            if (state.getCollisionShape(level, pos).isEmpty()) return false;
            // First contact with a solid cell occurs at the settled wave frontier.
            double travel = field.frontierDistance() + 1;
            if (travel <= radius && travel <= 32 && GlassRound.eligible(state, GlassRound.facade(level, pos, state), travel))
                windows.put(pos.immutable(), state.getBlock());
            return true;
        });
    }

    // The guaranteed core must also include glass hidden behind another solid block.
    private boolean checkedCore;
    private void core(ServerLevel level) {
        if (checkedCore) return;
        checkedCore = true;
        int r = (int) ExplosionEngine.GUARANTEED_BREAK_RADIUS;
        for (BlockPos p : BlockPos.betweenClosed(source.offset(-r,-r,-r),source.offset(r,r,r))) {
            if (!level.hasChunkAt(p)) continue;
            var state = level.getBlockState(p);
            if (GlassRound.glass(state) && GlassRules.inCore(p.distToCenterSqr(center), r, GlassRound.protectedGlass(state)))
                windows.put(p.immutable(),state.getBlock());
        }
    }

    void schedule(ServerLevel level, Vec3 center, float visualRadius) {
        GlassRound.schedule(level, center, windows, visualRadius);
    }

    record Loss(float base, float total) {}

    float estimate(ServerPlayer player) {
        return predict(player).total();
    }

    Loss predict(ServerPlayer player) {
        if (!RoundDemo.inPlay(player) || !player.isAlive() || player.getAbilities().invulnerable || player.isSpectator())
            return new Loss(0, 0);
        return lossAt(player,player.serverLevel());
    }

    /** Base damage at a position; 0 means outside the wave or behind cover. */
    float lossAt(Vec3 pos,float health) {
        BlockPos p = BlockPos.containing(pos);
        return field.loss(p.getX() - source.getX(), p.getY() - source.getY(),
                p.getZ() - source.getZ(), health);
    }

    Loss lossAt(net.minecraft.world.entity.LivingEntity player,ServerLevel level) {
        BlockPos p = BlockPos.containing(player.getBoundingBox().getCenter());
        float hp = player.getHealth();
        float base = field.loss(p.getX() - source.getX(), p.getY() - source.getY(),
                p.getZ() - source.getZ(), hp);
        if (windows.isEmpty() || hp <= base + 1 || !GlassRound.ready(player.getUUID(), level.getGameTime()))
            return new Loss(base, base);
        int hits = 0;
        Vec3 from = player.getBoundingBox().getCenter();
        for (BlockPos window : BlockPos.betweenClosed(p.offset(-3,-3,-3), p.offset(3,3,3))) {
            Block expected = windows.get(window);
            if (expected == null || !level.hasChunkAt(window)) continue;
            Vec3 to = Vec3.atCenterOf(window);
            int value = GlassRules.hit(from.distanceToSqr(to));
            if (value == 0) continue;
            var state = level.getBlockState(window);
            if (!state.is(expected) || GlassRound.protectedGlass(state)) continue;
            var trace = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            if (trace.getType() == HitResult.Type.BLOCK && !trace.getBlockPos().equals(window)) continue;
            hits += value;
            if (hits >= 4) break;
        }
        return new Loss(base, GlassRules.total(hp, base, hits));
    }
}
