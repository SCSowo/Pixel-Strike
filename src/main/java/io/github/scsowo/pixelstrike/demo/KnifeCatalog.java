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
    static final String LR_MELEE="lrtactical:melee";
    private final Map<String,Entry> entries=new LinkedHashMap<>();

    record Entry(String item,String name,Integer model,String gun,String melee,String display) {
        Entry(String item,String name,Integer model,String gun) {
            this(item,name,model,gun,"","");
        }
        boolean valid() {
            if(!id(item) || item.equals("minecraft:air") || name.length()>128
                    || !gun.isEmpty() && !id(gun)) return false;
            // Older catalogs lost the LR identity. Never offer a model-less placeholder.
            if(!LR_MELEE.equals(item)) return melee.isEmpty() && display.isEmpty();
            return id(melee) && !melee.equals("lrtactical:empty")
                    && (display.isEmpty() || id(display) && !display.equals("lrtactical:empty"));
        }
        private static boolean id(String id) {
            var key=ResourceLocation.tryParse(id);
            return id.length()<=256 && key!=null && !key.getPath().isEmpty() && key.toString().equals(id);
        }
        // Stable across saves, independent of catalog order. The free-form name comes last.
        String key() {
            // Keep the exact pre-existing key for every non-LR design.
            String skin=melee.isEmpty()?"":melee+"|"+display+"|";
            String variant=item+"|"+gun+"|"+model+"|"+skin+name;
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
                    n.contains("model",Tag.TAG_INT)?n.getInt("model"):null,n.getString("gun"),
                    n.getString("melee"),n.getString("display")));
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
            if(!entry.melee.isEmpty()) n.putString("melee",entry.melee);
            if(!entry.display.isEmpty()) n.putString("display",entry.display);
            list.add(n);
        }
        tag.put("knives",list);
        return tag;
    }
}
