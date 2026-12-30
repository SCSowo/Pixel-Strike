package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Arena;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Browsing a slot is local. Only the editor can commit a different active map. */
final class MapAdminList {
    static final int ROWS=7;
    enum Filter { SAVED, READY, DRAFT, FREE }
    record Entry(int slot,String name,Filter kind,int mask,CompoundTag map) {
        boolean matches(String needle) {
            String id=Integer.toString(slot);
            if(needle.startsWith("#")) return id.equals(needle.substring(1));
            return normalize(name).contains(needle) || id.equals(needle);
        }
    }

    private final List<Entry> all=new ArrayList<>(),shown=new ArrayList<>();
    private Filter filter;
    private String query="";
    private int selected,ready;
    private boolean detailed;

    int capacity() {return all.size();}
    int ready() {return ready;}
    boolean detailed() {return detailed;}
    Filter filter() {return filter;}
    String query() {return query;}
    int size() {return shown.size();}
    int page() {return selected/ROWS;}
    int last() {return Math.max(0,(size()-1)/ROWS);}
    Entry row(int index) {
        int i=page()*ROWS+index;
        return index<0 || index>=ROWS || i>=size()?null:shown.get(i);
    }
    Entry preview() {return shown.isEmpty()?null:shown.get(selected);}
    void select(int index) {if(row(index)!=null) selected=page()*ROWS+index;}
    void move(int delta) {selected=Math.max(0,Math.min(size()-1,selected+delta));}
    void turn(int delta) {
        int page=Math.max(0,Math.min(last(),page()+delta));
        if(page!=page()) selected=page*ROWS;
    }

    private static String normalize(String s) {return s.strip().toLowerCase(Locale.ROOT).replace(" ","");}
    void filter(Filter category,String text) {
        filter=category;
        query=text;
        selected=0;
        rebuild(0);
    }

    /** Returning from an edit can move a slot out of the current tab or rename it. */
    void reveal(int slot) {
        if(slot<1 || slot>capacity()) return;
        var entry=all.get(slot-1);
        if(!included(entry)) filter=entry.kind()==Filter.FREE?Filter.FREE:Filter.SAVED;
        if(!entry.matches(normalize(query))) query="";
        rebuild(slot);
    }

    private boolean included(Entry entry) {
        return filter==Filter.SAVED?entry.kind()!=Filter.FREE:entry.kind()==filter;
    }

    private void rebuild(int keep) {
        shown.clear();
        var needle=normalize(query);
        for(var e:all) {
            if(!included(e)) continue;
            if(!e.matches(needle)) continue;
            if(e.slot()==keep) selected=shown.size();
            shown.add(e);
        }
        move(0);
    }

    void accept(CompoundTag data) {
        int keep=preview()==null?0:preview().slot();
        int active=data.getInt("slot");
        int count=data.getInt("mapSlots");
        count=count>0?Math.min(count,Arena.SLOTS):8;
        detailed=data.contains("mapDrafts",Tag.TAG_LIST);
        var entries=new Entry[count+1];
        for(var tag:data.getList("mapDrafts",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)tag;
            int i=row.getInt("slot");
            if(i>=1 && i<=count) entries[i]=new Entry(i,row.getString("name"),Filter.DRAFT,row.getInt("mask"),null);
        }
        for(var tag:data.getList("maps",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)tag;
            int i=row.getInt("slot");
            if(i>=1 && i<=count) entries[i]=new Entry(i,row.getString("name"),Filter.READY,15,row);
        }
        all.clear();
        ready=0;
        for(int i=1;i<=count;i++) {
            var e=entries[i];
            // Old servers omit unfinished maps. Never label an unknown slot as empty.
            if(e==null) e=new Entry(i,i==active?data.getString("name"):"",detailed?Filter.FREE:Filter.SAVED,0,null);
            if(e.kind()==Filter.READY) ready++;
            all.add(e);
        }
        if(filter==null || !detailed && (filter==Filter.FREE || filter==Filter.DRAFT)) {
            filter=all.stream().anyMatch(e->e.kind()!=Filter.FREE)?Filter.SAVED:Filter.FREE;
            keep=active;
        }
        rebuild(keep);
    }
}
