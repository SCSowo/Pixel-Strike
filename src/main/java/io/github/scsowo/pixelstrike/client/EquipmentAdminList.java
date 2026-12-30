package io.github.scsowo.pixelstrike.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** Server-wide equipment choices. Selection here is only a local preview. */
final class EquipmentAdminList {
    static final int ROWS=7;
    record Entry(String key,String name,String detail,boolean allowed,ItemStack stack,int price) {
        static Entry from(CompoundTag data,boolean knives) {
            var item=data.getCompound("stack");
            var stack=ItemStack.of(item);
            var tag=item.getCompound("tag");
            String key=data.getString("key");
            String id=key.contains(":")?key:"tacz:"+key;
            if(knives) {
                id=item.getString("id");
                if(!tag.getString("GunId").isEmpty()) id=tag.getString("GunId");
                if(!tag.getString("MeleeWeaponId").isEmpty()) id=tag.getString("MeleeWeaponId");
                if(!tag.getString("DisplayId").isEmpty()) id+="  /  "+tag.getString("DisplayId");
                if(tag.contains("CustomModelData",Tag.TAG_INT)) id+="  #"+tag.getInt("CustomModelData");
            }
            return new Entry(key,stack.getHoverName().getString(),id,data.getBoolean("allowed"),stack,data.getInt("price"));
        }
        boolean matches(String needle) {
            return needle.isEmpty() || normalize(name).contains(needle) || normalize(detail).contains(needle);
        }
        boolean standard() {return key.equals("reset");}
    }

    private List<Entry> entries=List.of();
    private final List<Entry> shown=new ArrayList<>();
    private int page,selected,count;
    private boolean onlyAllowed;
    private String query="";

    int total() {return entries.size();}
    int count() {return count;}
    int size() {return shown.size();}
    String query() {return query;}
    boolean onlyAllowed() {return onlyAllowed;}
    int page() {return page;}
    int last() {return Math.max(0,(size()-1)/ROWS);}
    Entry row(int row) {
        if(row<0 || row>=ROWS) return null;
        int i=page*ROWS+row;
        return i<size()?shown.get(i):null;
    }
    Entry preview() {return row(selected);}
    void select(int index) {if(row(index)!=null) selected=index;}
    void turn(int by) {
        int next=Math.max(0,Math.min(last(),page+by));
        if(next!=page) selected=0;
        page=next;
    }
    void filter(String query,boolean onlyAllowed) {
        this.query=query;
        this.onlyAllowed=onlyAllowed;
        page=selected=0;
        refresh();
    }
    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace(" ","").replace("_","").replace("-","");
    }
    private void refresh() {
        shown.clear();
        String needle=normalize(query);
        for(var e:entries) if((!onlyAllowed || e.allowed()) && e.matches(needle)) shown.add(e);
        page=Math.min(page,last());
        selected=Math.max(0,Math.min(selected,size()-page*ROWS-1));
    }
    // Only a new knife gets a forced reveal. Removing or toggling an entry keeps
    // the current filters and clamps the cursor when the last page disappears.
    void accept(List<Entry> entries,String added) {
        this.entries=entries;
        count=0;
        for(var e:entries) if(e.allowed()) count++;
        refresh();
        if(added.isEmpty()) return;
        for(var e:entries) if(e.key().equals(added)) {
            if(!shown.contains(e)) filter("",false);
            int index=shown.indexOf(e);
            page=index/ROWS;
            selected=index%ROWS;
            return;
        }
    }
}
