package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** Per-save changes only. Templates are rebuilt from the installed gun packs. */
public final class GunCatalog extends SavedData {
    public static final int MAX_PRICE=16000, MAX_RESERVE=9999, MAX_REWARD=16000, MAX_KEY=128;
    static final int MAX_GUNS=96;
    private final Map<String,Entry> changes=new LinkedHashMap<>();
    // Also consulted when FFA discovers guns directly from the public TaCZ index.
    private final Set<String> removedGuns=new LinkedHashSet<>();

    record Entry(String key,String team,int price,int reserve,int reward,CompoundTag build) {
        Entry {
            build=build.copy();
        }
        @Override public CompoundTag build() {return build.copy();}
        Entry(String key,String team,int price,int reserve,int reward) {
            this(key,team,price,reserve,reward,new CompoundTag());
        }
        Entry(String key,String team,int price,int reserve) {
            this(key,team,price,reserve,Wallet.reward(Shop.gunId(key)));
        }
        boolean valid() {
            return validKey(key) && Set.of("CT","T","").contains(team)
                    && price>0 && price<=MAX_PRICE && reserve>=0 && reserve<=MAX_RESERVE
                    && reward>=0 && reward<=MAX_REWARD;
        }
    }

    enum Pool {
        T_PRIMARY("T",false), T_PISTOL("T",true), CT_PRIMARY("CT",false), CT_PISTOL("CT",true);
        final String team;
        final boolean pistol;
        Pool(String team,boolean pistol) {this.team=team;this.pistol=pistol;}
        static Pool of(boolean t,boolean pistol) {
            return t?(pistol?T_PISTOL:T_PRIMARY):(pistol?CT_PISTOL:CT_PRIMARY);
        }
        boolean accepts(String side,String group) {
            return (side.isEmpty() || team.equals(side)) &&
                    (pistol?group.equals("pistols"):group.equals("smgs") || group.equals("rifles"));
        }
    }
    // Retain the save's four buckets for compatibility. The AI board reads their union per team.
    private final Map<Pool,Set<String>> pools=new EnumMap<>(Pool.class);
    private boolean botAll=true;
    private String legacyOpenTeam="";
    // The save is shared across rooms. Only product edits invalidate a room's compiled templates.
    private int productRevision,selectionRevision;
    int productRevision() {return productRevision;}
    int botRevision() {return productRevision+selectionRevision;}
    boolean botAll() {return botAll;}
    void botAll(boolean enabled) {
        if(botAll==enabled) return;
        botAll=enabled;
        // An explicit choice must also survive a save with no gun pack installed.
        legacyOpenTeam="";
        selectionRevision++;
        setDirty();
    }
    boolean botSelected(boolean t,String key) {
        return pools.getOrDefault(Pool.of(t,false),Set.of()).contains(key)
                || pools.getOrDefault(Pool.of(t,true),Set.of()).contains(key);
    }
    // The caller checks eligibility against the live product catalog, excluding dormant IDs.
    boolean botAllowed(boolean t,String key) {
        return botAll || botSelected(t,key);
    }
    void botSelect(Pool pool,String key,boolean enabled) {
        var entry=changes.get(key);
        if(botAll || enabled && entry!=null && !entry.team.isEmpty() && !pool.team.equals(entry.team)) return;
        boolean t=pool.team.equals("T");
        if(botSelected(t,key)==enabled) return;
        select(pool,key,enabled);
        // A pack can move a saved product between categories.
        if(!enabled) select(Pool.of(t,!pool.pistol),key,false);
    }
    // An entirely unconfigured opponent was unrestricted in the old format. Resolve that team
    // once, after templates are available. Explicit empty selections in new saves stay empty.
    void migrateBotTeam(java.util.function.Function<Pool,List<String>> eligible) {
        if(legacyOpenTeam.isEmpty()) return;
        for(var pool:Pool.values()) if(legacyOpenTeam.equals(pool.team))
            for(String key:eligible.apply(pool)) select(pool,key,true);
        legacyOpenTeam="";
        setDirty();
    }
    // Automatic mode suspends manual choices without destroying the saved list.
    private final Set<Pool> autoBots=EnumSet.noneOf(Pool.class);
    private final Set<Pool> autoStarters=EnumSet.noneOf(Pool.class);
    Set<String> pool(Pool pool) {return autoBots.contains(pool)?Set.of():choices(pool,false);}
    public static int manualPools(ServerLevel level) {
        var catalog=get(level);
        if(catalog.botAll()) return 0;
        int count=0;
        for(var pool:Pool.values()) if(!catalog.choices(pool,false).isEmpty()) count++;
        return count;
    }
    Set<String> choices(Pool pool,boolean starter) {
        return Collections.unmodifiableSet((starter?starters:pools).getOrDefault(pool,Set.of()));
    }
    void mode(Pool pool,boolean starter,boolean automatic) {
        var flags=starter?autoStarters:autoBots;
        boolean suspend=automatic && !choices(pool,starter).isEmpty();
        if(suspend?flags.add(pool):flags.remove(pool)) setDirty();
    }
    void select(Pool pool,String key,boolean enabled) {
        if(!validKey(key) || enabled && removed(key)) return;
        if(!enabled && !pools.containsKey(pool)) return;
        var selected=pools.computeIfAbsent(pool,k->new LinkedHashSet<>());
        if(enabled && selected.size()>=2*MAX_GUNS) return;
        if(enabled?selected.add(key):selected.remove(key)) {
            selectionRevision++;
            setDirty();
        }
    }
    void automatic(Pool pool) {mode(pool,false,true);}

    private final Map<Pool,Set<String>> starters=new EnumMap<>(Pool.class);
    Set<String> starters(Pool pool) {return autoStarters.contains(pool)?Set.of():choices(pool,true);}
    void starter(Pool pool,String key,boolean enabled) {
        if(!validKey(key) || enabled && removed(key)) return;
        var set=starters.computeIfAbsent(pool,k->new LinkedHashSet<>());
        if(enabled && set.size()>=MAX_GUNS*2) return;
        if(enabled?set.add(key):set.remove(key)) setDirty();
    }
    void resetStarter(Pool pool) {mode(pool,true,true);}

    int reward(String weapon) {
        var e=changes.get(weapon.startsWith("tacz:")?weapon.substring(5):weapon);
        return e!=null && Shop.gunId(e.key).equals(weapon)?e.reward:Wallet.reward(weapon);
    }

    static boolean validKey(String key) {
        return !key.isBlank() && key.length()<=MAX_KEY && !key.startsWith("tacz:")
                && !key.startsWith(":") && !key.endsWith(":")
                && ResourceLocation.tryParse(Shop.gunId(key))!=null
                && !Set.of("vest","full","kit","all").contains(key) && !UtilityItem.Kind.reserved(key);
    }

    static String group(String type) {
        return switch(type) {
            case "pistol" -> "pistols";
            case "smg","shotgun","mg" -> "smgs";
            default -> "rifles";
        };
    }

    static GunCatalog get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                GunCatalog::load,GunCatalog::new,"pixelstrike_guns");
    }

    Collection<Entry> entries() { return Collections.unmodifiableCollection(changes.values()); }

    Entry entry(String key) {return changes.get(key);}

    boolean removed(String key) {return removedGuns.contains(key);}

    private void forgetChoice(Pool pool,String key) {
        select(pool,key,false);
        if(choices(pool,true).contains(key)) starter(pool,key,false);
        if(choices(pool,false).isEmpty()) autoBots.remove(pool);
        if(choices(pool,true).isEmpty()) autoStarters.remove(pool);
    }

    boolean remove(String key,boolean preset) {
        if(!validKey(key) || removed(key) || !preset && !changes.containsKey(key)) return false;
        changes.remove(key);
        if(preset) removedGuns.add(key);
        for(var pool:Pool.values()) forgetChoice(pool,key);
        productRevision++;
        setDirty();
        return true;
    }

    boolean restorePreset(String key) {
        if(!removedGuns.remove(key)) return false;
        productRevision++;
        setDirty();
        return true;
    }

    boolean put(Entry e) {
        if(!e.valid() || (changes.size()>=MAX_GUNS && !changes.containsKey(e.key))) return false;
        removedGuns.remove(e.key);
        changes.put(e.key,e);
        for(var pool:Pool.values()) if(!e.team.isEmpty() && !e.team.equals(pool.team)) forgetChoice(pool,e.key);
        productRevision++;
        setDirty();
        return true;
    }

    static GunCatalog load(CompoundTag tag) {
        var saved=new GunCatalog();
        for(var value:tag.getList("guns",Tag.TAG_COMPOUND)) {
            var n=(CompoundTag)value;
            if(!n.contains("team",Tag.TAG_STRING) || !n.contains("reserve",Tag.TAG_INT)) continue;
            String key=CompetitiveGuns.migrate(n.getString("key"));
            int reward=n.contains("reward",Tag.TAG_INT)?n.getInt("reward"):Wallet.reward(Shop.gunId(key));
            saved.put(new Entry(key,n.getString("team"),n.getInt("price"),n.getInt("reserve"),reward,n.getCompound("build")));
        }
        for(var pool:Pool.values()) for(var key:tag.getCompound("starters").getList(pool.name(),Tag.TAG_STRING))
            saved.starter(pool,CompetitiveGuns.migrate(key.getAsString()),true);
        var pools=tag.getCompound("botPools");
        for(var pool:Pool.values()) for(var v:pools.getList(pool.name(),Tag.TAG_STRING)) {
            String key=CompetitiveGuns.migrate(v.getAsString());
            var e=saved.changes.get(key);
            if(e==null || e.team.isEmpty() || e.team.equals(pool.team)) saved.select(pool,key,true);
        }
        for(var pool:Pool.values()) {
            saved.mode(pool,false,tag.getCompound("autoBots").getBoolean(pool.name()));
            saved.mode(pool,true,tag.getCompound("autoStarters").getBoolean(pool.name()));
        }
        for(var key:tag.getList("removedGuns",Tag.TAG_STRING))
            saved.remove(CompetitiveGuns.migrate(key.getAsString()),true);
        if(tag.contains("botAll",Tag.TAG_BYTE)) saved.botAll=tag.getBoolean("botAll");
        else {
            saved.botAll=Arrays.stream(Pool.values()).allMatch(pool->saved.pool(pool).isEmpty());
            if(!saved.botAll) for(String team:List.of("T","CT"))
                if(Arrays.stream(Pool.values()).noneMatch(pool->pool.team.equals(team) && !saved.choices(pool,false).isEmpty()))
                    saved.legacyOpenTeam=team;
        }
        saved.setDirty(false);
        return saved;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        var list=new ListTag();
        for(var e:changes.values()) {
            var n=new CompoundTag();
            n.putString("key",e.key);
            n.putString("team",e.team);
            n.putInt("price",e.price);
            n.putInt("reserve",e.reserve);
            n.putInt("reward",e.reward);
            if(!e.build.isEmpty()) n.put("build",e.build());
            list.add(n);
        }
        tag.put("guns",list);
        var removed=new ListTag();
        for(String key:removedGuns) removed.add(StringTag.valueOf(key));
        tag.put("removedGuns",removed);
        var groups=new CompoundTag();
        pools.forEach((pool,keys)->{
            var choices=new ListTag();
            for(String key:keys) choices.add(StringTag.valueOf(key));
            if(!choices.isEmpty()) groups.put(pool.name(),choices);
        });
        tag.put("botPools",groups);
        if(legacyOpenTeam.isEmpty()) tag.putBoolean("botAll",botAll);
        var defaults=new CompoundTag();
        starters.forEach((pool,keys)->{
            var choices=new ListTag();
            for(String key:keys) choices.add(StringTag.valueOf(key));
            defaults.put(pool.name(),choices);
        });
        tag.put("starters",defaults);
        var bots=new CompoundTag();
        var starts=new CompoundTag();
        for(var pool:autoBots) bots.putBoolean(pool.name(),true);
        for(var pool:autoStarters) starts.putBoolean(pool.name(),true);
        tag.put("autoBots",bots);
        tag.put("autoStarters",starts);
        return tag;
    }
}
