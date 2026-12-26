package io.github.scsowo.pixelstrike.demo;

import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/** One short-lived entity-ticking ticket per occupied bot chunk, owned by the current round. */
final class BotChunks {
    static final int REFRESH=20, TIMEOUT=60;
    private static final int DISTANCE=ChunkLevel.byStatus(FullChunkStatus.FULL)
            -ChunkLevel.byStatus(FullChunkStatus.ENTITY_TICKING);
    private static final TicketType<ChunkPos> TYPE=TicketType.create("pixelstrike_bot",
            Comparator.comparingLong(ChunkPos::toLong),TIMEOUT);
    private static ServerLevel arena;
    private static final Tickets tickets=new Tickets();

    static void enter(ServerLevel level,ChunkPos pos) {
        if(arena!=level) clear();
        arena=level;
        if(tickets.held.add(pos)) add(pos);
    }

    private static void add(ChunkPos pos) {arena.getChunkSource().addRegionTicket(TYPE,pos,DISTANCE,pos);}
    private static void release(ChunkPos pos) {arena.getChunkSource().removeRegionTicket(TYPE,pos,DISTANCE,pos);}

    // The server tick must observe crossings even when the destination hasn't started ticking entities yet.
    static void tick(ServerLevel level) {
        if(arena==null) return;
        if(arena!=level) {clear();return;}
        var occupied=new HashSet<ChunkPos>();
        for(var id:Guards.ids) {
            var bot=Guards.body(id);
            if(bot!=null && bot.isAlive() && bot.level()==level) occupied.add(bot.chunkPosition());
        }
        if(occupied.isEmpty()) {clear();return;}
        tickets.sync(occupied,BotChunks::add,BotChunks::release);
        if(tickets.age==0 && level.players().isEmpty()) level.resetEmptyTime();
    }

    static void clear() {
        tickets.held.forEach(BotChunks::release);
        tickets.held.clear();
        tickets.age=0;
        arena=null;
    }

    static final class Tickets {
        private final Set<ChunkPos> held=new HashSet<>();
        private int age;

        void sync(Set<ChunkPos> occupied,Consumer<ChunkPos> add,Consumer<ChunkPos> release) {
            age=(age+1)%REFRESH;
            for(var pos:occupied) if(held.add(pos) || age==0) add.accept(pos);
            held.removeIf(pos->{
                if(occupied.contains(pos)) return false;
                release.accept(pos);
                return true;
            });
        }
    }
}
