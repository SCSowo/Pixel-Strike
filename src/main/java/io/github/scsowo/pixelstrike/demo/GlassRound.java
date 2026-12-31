package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;

import java.util.*;

public final class GlassRound {
    private static final TagKey<Block> PROTECTED = tag("protected_glass");
    private static final TagKey<Block> FRAGILE = tag("fragile_glass");
    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID, name));
    }

    public static boolean pane(BlockState s) {
        return s.is(Tags.Blocks.GLASS_PANES) || s.is(Blocks.GLASS_PANE)
                || s.getBlock() instanceof StainedGlassPaneBlock;
    }

    public static boolean glass(BlockState s) {
        return pane(s) || s.is(Tags.Blocks.GLASS) || s.getBlock() instanceof GlassBlock
                || s.is(Blocks.TINTED_GLASS) || s.is(PROTECTED) || s.is(FRAGILE);
    }

    private static boolean full(ServerLevel level, BlockPos p) {
        if (!level.hasChunkAt(p)) return false;
        var s = level.getBlockState(p);
        return glass(s) && !pane(s);
    }

    // Inspect the intact wall once. Removing its lower row must not protect the upper row.
    static boolean facade(ServerLevel level, BlockPos p, BlockState state) {
        if (!glass(state) || pane(state)) return false;
        return GlassRules.facade(full(level,p.above()) || full(level,p.below()),
                full(level,p.east()) || full(level,p.west()),
                full(level,p.north()) || full(level,p.south()));
    }

    static boolean protectedGlass(BlockState s) {
        return s.is(PROTECTED) || s.is(Blocks.TINTED_GLASS) || s.hasBlockEntity()
                || !s.getFluidState().isEmpty();
    }

    static boolean eligible(BlockState s, boolean facade, double travel) {
        return GlassRules.breaks(pane(s) || facade, s.is(FRAGILE), protectedGlass(s), travel);
    }

    private record Window(BlockPos pos, BlockState original, long due) {}
    private static final Map<ServerLevel, PriorityQueue<Window>> pending = new IdentityHashMap<>();
    private static final Map<ServerLevel, Map<BlockPos, Vec3>> history = new IdentityHashMap<>();

    public static void sync(net.minecraft.server.level.ServerPlayer player) {
        var centers = history.get(player.serverLevel());
        if (centers != null) centers.values().forEach(c -> PixelStrikeNetwork.replayGlass(player, c));
    }

    private static final RoomScope.Local<Map<UUID,Long>> cooldown=new RoomScope.Local<>(HashMap::new);

    static boolean ready(UUID id, long now) {
        return now >= cooldown.get().getOrDefault(id, Long.MIN_VALUE);
    }

    static void hit(UUID id, long now) {
        cooldown.get().put(id, now + 10);
    }

    static void schedule(ServerLevel level, Vec3 center, Map<BlockPos, Block> panes, float radius) {
        history.computeIfAbsent(level, k -> new HashMap<>()).putIfAbsent(BlockPos.containing(center), center);
        var queue = pending.computeIfAbsent(level, k -> new PriorityQueue<>(Comparator.comparingLong(Window::due)));
        panes.forEach((pos, block) -> {
            if (!level.hasChunkAt(pos)) return;
            var original = level.getBlockState(pos);
            if (!original.is(block) || protectedGlass(original)) return;
            int delay = GlassRules.arrival(center.distanceTo(Vec3.atCenterOf(pos)), radius, GlassRules.duration(radius));
            queue.add(new Window(pos, original, level.getGameTime() + Math.max(1, delay)));
        });
    }

    public static void tick() {
        var it = pending.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            var level = entry.getKey();
            var queue = entry.getValue();
            var broken = new ArrayList<BlockPos>();
            var states = new ArrayList<Integer>();
            for (int budget = 256; budget > 0 && !queue.isEmpty()
                    && queue.peek().due <= level.getGameTime(); budget--) {
                var window = queue.remove();
                var p = window.pos;
                if (!level.hasChunkAt(p)) continue;
                var state = level.getBlockState(p);
                if (!state.is(window.original.getBlock()) || protectedGlass(state)) continue;
                try(var binding=Rooms.bindLevel(level)) {
                    BlockSnapshot.record(level, p, window.original);
                }
                if (BlockSnapshot.breakBlock(level,p)) {
                    broken.add(p);
                    states.add(Block.getId(state));
                }
            }
            if (!broken.isEmpty()) PixelStrikeNetwork.sendGlass(level, broken, states);
            if (queue.isEmpty()) it.remove();
        }
    }

    public static void restore(ServerLevel level) {
        history.remove(level);
        pending.remove(level);
        cooldown.get().clear();
        PixelStrikeNetwork.sendGlass(level, List.of(), List.of());
    }

    static void reset() {
        history.clear();
        pending.clear();
        cooldown.get().clear();
    }

    private GlassRound() {}
}
