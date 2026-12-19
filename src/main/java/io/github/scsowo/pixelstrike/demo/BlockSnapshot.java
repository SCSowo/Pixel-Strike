package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 爆炸前的方块快照。
 *
 * <p>阶段 1b：只记录 BlockState，不记录方块实体 NBT（箱子之类以后补）。
 * 正式版会按回合快照，demo 用命令手动恢复。</p>
 */
public final class BlockSnapshot {

    /** 炸飞方块实体的标记 */
    public static final String FLYING_TAG = "pixelstrike_flying";

    private static final Map<ServerLevel, Map<BlockPos, BlockState>> BLOCKS = new java.util.IdentityHashMap<>();

    private BlockSnapshot() {
    }

    /** 破坏前记录原状态。 */
    public static void record(ServerLevel level, BlockPos pos, BlockState state) {
        BLOCKS.computeIfAbsent(level, key -> new LinkedHashMap<>()).putIfAbsent(pos.immutable(), state);
    }

    /** 取某个方块破坏前的状态，没有则返回 null。 */
    public static BlockState get(ServerLevel level, BlockPos pos) {
        return BLOCKS.getOrDefault(level, Map.of()).get(pos);
    }

    /** 把记录过的方块全部放回去，同时清掉还在飞/已落地的飞散方块实体。 */
    public static int restore(ServerLevel level) {
        GlassRound.restore(level);
        int flying = clearFlyingEntities(level);
        int count = 0;
        for (Map.Entry<BlockPos, BlockState> entry : BLOCKS.getOrDefault(level, Map.of()).entrySet()) {
            level.setBlock(entry.getKey(), entry.getValue(), 3);
            count++;
        }
        BLOCKS.remove(level);
        return count + flying;
    }

    /** 清掉所有带标记的 FallingBlockEntity，返回清理数量。 */
    public static int clearFlyingEntities(ServerLevel level) {
        int removed = 0;
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof FallingBlockEntity falling
                    && (falling.getTags().contains(FLYING_TAG))) {
                entity.discard();
                removed++;
            }
        }
        return removed;
    }

    public static int size() {
        return BLOCKS.values().stream().mapToInt(Map::size).sum();
    }

    public static void clear() {
        BLOCKS.clear();
    }
}
