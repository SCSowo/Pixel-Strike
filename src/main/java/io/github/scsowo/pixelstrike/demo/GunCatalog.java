package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** Per-save changes only. Templates are rebuilt from the installed gun packs. */
public final class GunCatalog extends SavedData {
    public static final int MAX_PRICE=16000, MAX_RESERVE=9999, MAX_KEY=128;
    static final int MAX_GUNS=96;
    private final Map<String,Entry> changes=new LinkedHashMap<>();

    record Entry(String key,String team,int price,int reserve) {
        boolean valid() {
            return validKey(key) && Set.of("CT","T","").contains(team)
                    && price>0 && price<=MAX_PRICE && reserve>=0 && reserve<=MAX_RESERVE;
        }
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

    boolean put(Entry e) {
        if(!e.valid() || (changes.size()>=MAX_GUNS && !changes.containsKey(e.key))) return false;
        changes.put(e.key,e);
        setDirty();
        return true;
    }

    static GunCatalog load(CompoundTag tag) {
        var saved=new GunCatalog();
        for(var value:tag.getList("guns",Tag.TAG_COMPOUND)) {
            var n=(CompoundTag)value;
            if(!n.contains("team",Tag.TAG_STRING) || !n.contains("reserve",Tag.TAG_INT)) continue;
            saved.put(new Entry(n.getString("key"),n.getString("team"),n.getInt("price"),n.getInt("reserve")));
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
            list.add(n);
        }
        tag.put("guns",list);
        return tag;
    }
}
