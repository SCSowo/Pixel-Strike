package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Server-owned knife designs. No inventory tags or player session data are persisted here. */
final class KnifeCatalog extends SavedData {
    static final int MAX_KNIVES=96;
    private final Map<String,Entry> entries=new LinkedHashMap<>();

    record Entry(String item,String name,Integer model,String gun) {
        boolean valid() {
            return id(item) && !item.equals("minecraft:air") && name.length()<=128
                    && (gun.isEmpty() || id(gun));
        }
        private static boolean id(String id) {
            var key=ResourceLocation.tryParse(id);
            return id.length()<=256 && key!=null && !key.getPath().isEmpty() && key.toString().equals(id);
        }
        // Stable across saves, independent of catalog order. The free-form name comes last.
        String key() {
            String variant=item+"|"+gun+"|"+model+"|"+name;
            return UUID.nameUUIDFromBytes(variant.getBytes(StandardCharsets.UTF_8)).toString().replace("-","");
        }
    }

    static KnifeCatalog get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                KnifeCatalog::load,KnifeCatalog::new,"pixelstrike_knives");
    }

    Collection<Entry> entries() { return Collections.unmodifiableCollection(entries.values()); }
    Entry find(String key) { return entries.get(key); }
    boolean add(Entry entry) {
        if(entries.size()>=MAX_KNIVES || !entry.valid() || entries.putIfAbsent(entry.key(),entry)!=null) return false;
        setDirty();
        return true;
    }
    boolean remove(String key) {
        if(entries.remove(key)==null) return false;
        setDirty();
        return true;
    }

    static String profileKey(boolean ct) {return ct?"pixelstrike:CT_knife":"pixelstrike:T_knife";}
    void select(CompoundTag profile,boolean ct,String key) {
        if("reset".equals(key)) profile.remove(profileKey(ct));
        else if(entries.containsKey(key)) profile.putString(profileKey(ct),key);
    }

    static KnifeCatalog load(CompoundTag tag) {
        var result=new KnifeCatalog();
        for(var value:tag.getList("knives",Tag.TAG_COMPOUND)) {
            var n=(CompoundTag)value;
            result.add(new Entry(n.getString("item"),n.getString("name"),
                    n.contains("model",Tag.TAG_INT)?n.getInt("model"):null,n.getString("gun")));
        }
        result.setDirty(false);
        return result;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        var list=new ListTag();
        for(var entry:entries.values()) {
            var n=new CompoundTag();
            n.putString("item",entry.item);
            n.putString("name",entry.name);
            if(entry.model!=null) n.putInt("model",entry.model);
            if(!entry.gun.isEmpty()) n.putString("gun",entry.gun);
            list.add(n);
        }
        tag.put("knives",list);
        return tag;
    }
}
