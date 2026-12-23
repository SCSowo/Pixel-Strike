package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import java.util.function.IntFunction;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** One chronological archive per server. Only the tail segment changes at match end. */
public final class ServerMatches extends SavedData {
    private static final int PAGE=6, SEGMENT=60;
    private final IntFunction<Segment> segments;
    private int count;

    static final class Segment extends SavedData {
        final ListTag entries;
        Segment(CompoundTag tag) {entries=tag.getList("games",Tag.TAG_COMPOUND);}
        @Override public CompoundTag save(CompoundTag tag) {
            tag.put("games",entries.copy());
            return tag;
        }
    }

    ServerMatches(IntFunction<Segment> segments,int count) {
        this.segments=segments;
        this.count=count;
    }

    public static ServerMatches get(MinecraftServer server) {
        var storage=server.overworld().getDataStorage();
        IntFunction<Segment> segments=i->storage.computeIfAbsent(Segment::new,
                ()->new Segment(new CompoundTag()),"pixelstrike_matches_"+i);
        return storage.computeIfAbsent(tag->new ServerMatches(segments,tag.getInt("count")),()->{
            var archive=new ServerMatches(segments,0);
            var legacy=new ArrayList<CompoundTag>();
            for(var level:server.getAllLevels()) {
                var arena=Arena.get(level);
                for(var game:MatchArchive.review(arena.completed,arena)) legacy.add((CompoundTag)game);
            }
            legacy.sort(Comparator.comparingLong(g->g.getLong("end")));
            legacy.forEach(archive::append);
            return archive;
        },"pixelstrike_matches");
    }

    void append(CompoundTag game) {
        var segment=segments.apply(count/SEGMENT);
        segment.entries.add(game);
        segment.setDirty();
        count++;
        setDirty();
    }

    public void page(CompoundTag menu,int requested,UUID viewer) {
        int pages=(count+PAGE-1)/PAGE;
        int page=Math.max(0,Math.min(requested,pages-1));
        var games=new ListTag();
        for(int i=count-1-page*PAGE;i>=0 && games.size()<PAGE;i--) {
            var game=segments.apply(i/SEGMENT).entries.getCompound(i%SEGMENT).copy();
            var rows=game.getList("rows",Tag.TAG_COMPOUND);
            game.putInt("self",-1);
            for(int j=0;j<rows.size();j++) {
                var row=rows.getCompound(j);
                if(row.hasUUID("id") && viewer.equals(row.getUUID("id"))) game.putInt("self",j);
            }
            games.add(game);
        }
        menu.putInt("page",page);
        menu.putInt("pages",pages);
        menu.put("games",games);
    }

    @Override public CompoundTag save(CompoundTag tag) {
        tag.putInt("count",count);
        return tag;
    }
}
