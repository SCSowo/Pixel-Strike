package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

/** 每个维度保留原位置的首次快照，直到回合结束或手动恢复。 */
public final class BlockSnapshot {
    // Temporary holes must not detach signs, recalculate walls or wake unsupported gravity blocks.
    static final int TEMPORARY=Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private record Saved(BlockState state,CompoundTag data) {}

    /** 炸飞方块实体的标记 */
    public static final String FLYING_TAG = "pixelstrike_flying";

    static final class State {
        final Map<ServerLevel, Map<BlockPos, Saved>> BLOCKS = new java.util.IdentityHashMap<>();
        final Map<ServerLevel,RestoreQueue<BlockPos>> QUEUES=new java.util.IdentityHashMap<>();
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    private BlockSnapshot() {
    }

    /** 破坏前记录原状态。 */
    public static void record(ServerLevel level, BlockPos pos, BlockState state) {
        var map=state().BLOCKS.computeIfAbsent(level,key->new LinkedHashMap<>());
        map.computeIfAbsent(pos.immutable(),key->{
            var entity=state.hasBlockEntity()?level.getBlockEntity(key):null;
            var saved=new Saved(state,entity==null?null:entity.saveWithFullMetadata());
            state().QUEUES.computeIfAbsent(level,l->new RestoreQueue<>()).add(key,entity!=null);
            return saved;
        });
    }

    /** 取某个方块破坏前的状态，没有则返回 null。 */
    public static BlockState get(ServerLevel level, BlockPos pos) {
        var saved=state().BLOCKS.getOrDefault(level, Map.of()).get(pos);
        return saved==null?null:saved.state;
    }

    static boolean breakBlock(ServerLevel level,BlockPos pos) {
        // Container onRemove callbacks can eject inventory even with UPDATE_SUPPRESS_DROPS.
        // Its contents have already been saved, so detach it before replacing the block.
        if(level.getBlockState(pos).hasBlockEntity()) level.removeBlockEntity(pos);
        return level.setBlock(pos,Blocks.AIR.defaultBlockState(),TEMPORARY);
    }

    /** 把记录过的方块全部放回去，同时清掉还在飞/已落地的飞散方块实体。 */
    public static int restore(ServerLevel level) {
        GlassRound.restore(level);
        int flying = clearFlyingEntities(level);
        int count=state().BLOCKS.getOrDefault(level,Map.of()).size();
        while(!restoreBatch(level,Integer.MAX_VALUE,Long.MAX_VALUE)) {}
        return count+flying;
    }

    // Only the server thread edits blocks. A forced stop drains the same queue synchronously.
    static boolean restoreBatch(ServerLevel level,int limit,long deadline) {
        var roomState=state();
        var queue=roomState.QUEUES.get(level);
        if(queue==null) return true;
        var saved=roomState.BLOCKS.get(level);
        boolean done=queue.drain(limit,deadline,pos->{
            level.setBlock(pos,saved.get(pos).state,TEMPORARY);
        },pos->{
            var original=saved.get(pos);
            var entity=level.getBlockEntity(pos);
            if(entity!=null && entity.getType().isValid(original.state)) {
                entity.load(original.data);
                entity.setChanged();
                level.sendBlockUpdated(pos,original.state,original.state,Block.UPDATE_CLIENTS);
            }
        });
        if(done) {
            roomState.QUEUES.remove(level);
            roomState.BLOCKS.remove(level);
        }
        return done;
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
        return state().BLOCKS.values().stream().mapToInt(Map::size).sum();
    }

    public static void clear() {
        state().QUEUES.clear();
        state().BLOCKS.clear();
    }
}
