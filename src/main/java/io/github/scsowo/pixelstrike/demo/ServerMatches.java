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
    private final Map<UUID,CompoundTag> players=new HashMap<>();
    private List<CompoundTag> order;
    private int indexed;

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

    ServerMatches(IntFunction<Segment> segments,CompoundTag tag) {
        this(segments,tag.getInt("count"));
        if(!tag.contains("leaders",Tag.TAG_LIST) || tag.getInt("indexed")<=0 || tag.getInt("indexed")>count) return;
        indexed=tag.getInt("indexed");
        for(var entry:tag.getList("leaders",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)entry;
            if(!row.hasUUID("id")) {
                players.clear();
                indexed=0;
                return;
            }
            players.put(row.getUUID("id"),row);
        }
    }

    public static ServerMatches get(MinecraftServer server) {
        var storage=server.overworld().getDataStorage();
        IntFunction<Segment> segments=i->storage.computeIfAbsent(Segment::new,
                ()->new Segment(new CompoundTag()),"pixelstrike_matches_"+i);
        return storage.computeIfAbsent(tag->new ServerMatches(segments,tag),()->{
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
        if(indexed==count) index(game);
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

    // The archive stores final T/CT scores and final sides. Surrender instead names
    // the losing original team, even if the score at the time was in its favour.
    private void index(CompoundTag game) {
        int loser=game.getInt("surrenderedBy");
        for(var entry:game.getList("rows",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)entry;
            var totals=row.getIntArray("total");
            if(row.getBoolean("bot") || !row.hasUUID("id") || totals.length<2) continue;
            UUID id=row.getUUID("id");
            var stats=players.computeIfAbsent(id,key->{
                var result=new CompoundTag();
                result.putUUID("id",key);
                return result;
            });
            boolean attack=row.getBoolean("attack");
            int team=attack!=game.getBoolean("swapped")?1:2;
            boolean won=loser!=0 ? loser!=team
                    : game.getInt(attack?"t":"ct")>game.getInt(attack?"ct":"t");
            stats.putString("name",row.getString("name"));
            stats.putInt("played",stats.getInt("played")+1);
            stats.putInt("wins",stats.getInt("wins")+(won?1:0));
            stats.putInt("kills",stats.getInt("kills")+totals[0]);
            stats.putInt("deaths",stats.getInt("deaths")+totals[1]);
        }
        indexed++;
        order=null;
    }

    public void rankings(CompoundTag menu,int requested,UUID viewer) {
        // Upgrade unindexed archives once. Subsequent visits do not read old segments.
        if(indexed<count) {
            while(indexed<count) index(segments.apply(indexed/SEGMENT).entries.getCompound(indexed%SEGMENT));
            setDirty();
        }
        if(order==null) {
            order=new ArrayList<>(players.values());
            order.sort(Comparator.<CompoundTag>comparingInt(r->r.getInt("kills")).reversed()
                    .thenComparingInt(r->r.getInt("deaths")).thenComparing(r->r.getUUID("id")));
        }
        int pages=(order.size()+PAGE-1)/PAGE;
        int page=Math.max(0,Math.min(requested,pages-1));
        var leaders=new ListTag();
        for(int i=page*PAGE;i<order.size() && leaders.size()<PAGE;i++) {
            var person=order.get(i).copy();
            if(viewer.equals(person.getUUID("id"))) person.putBoolean("self",true);
            leaders.add(person);
        }
        menu.put("leaders",leaders);
        menu.putInt("rankPage",page);
        menu.putInt("rankPages",pages);
        menu.putInt("playerCount",players.size());
        menu.putInt("matchCount",count);
    }

    @Override public CompoundTag save(CompoundTag tag) {
        tag.putInt("count",count);
        var leaders=new ListTag();
        for(var person:players.values()) leaders.add(person.copy());
        tag.put("leaders",leaders);
        tag.putInt("indexed",indexed);
        return tag;
    }
}
