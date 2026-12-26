package io.github.scsowo.pixelstrike.demo;

import net.minecraft.world.level.ChunkPos;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public class BotChunksTest {
    public static void main(String[] args) {
        var tickets=new BotChunks.Tickets();
        var events=new ArrayList<String>();
        var a=new ChunkPos(-1,0);
        var b=new ChunkPos(0,0);
        Consumer<ChunkPos> add=p->events.add("add "+p.x);
        Consumer<ChunkPos> release=p->events.add("drop "+p.x);
        tickets.sync(Set.of(a),add,release);
        for(int i=1;i<BotChunks.REFRESH-1;i++) tickets.sync(Set.of(a),add,release);
        assert events.equals(List.of("add -1"));
        tickets.sync(Set.of(a),add,release);
        assert events.equals(List.of("add -1","add -1"));
        assert BotChunks.REFRESH<BotChunks.TIMEOUT;
        events.clear();
        tickets.sync(Set.of(b),add,release);
        assert events.equals(List.of("add 0","drop -1"));
        events.clear();
        tickets.sync(Set.of(a,b),add,release);
        tickets.sync(Set.of(b),add,release);
        tickets.sync(Set.of(),add,release);
        tickets.sync(Set.of(),add,release);
        assert events.equals(List.of("add -1","drop -1","drop 0"));
    }
}
