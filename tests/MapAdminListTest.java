package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import static io.github.scsowo.pixelstrike.client.MapAdminList.Filter.*;

public final class MapAdminListTest {
    private static CompoundTag row(int slot,String name) {
        var entry=new CompoundTag();
        entry.putInt("slot",slot);
        entry.putString("name",name);
        return entry;
    }

    private static CompoundTag menu(int slot,ListTag maps,ListTag drafts) {
        var menu=row(slot,"");
        menu.putInt("mapSlots",32);
        menu.put("maps",maps);
        menu.put("mapDrafts",drafts);
        return menu;
    }

    private static void browse() {
        var list=new MapAdminList();
        var maps=new ListTag();
        var drafts=new ListTag();
        var menu=menu(0,maps,drafts);
        list.accept(menu);
        assert list.detailed() && list.filter()==FREE && list.ready()==0;
        assert list.capacity()==32 && list.size()==32 && list.last()==4;
        assert list.row(-1)==null && list.row(7)==null;
        list.turn(99);
        assert list.page()==4 && list.preview().slot()==29 && list.row(4)==null;
        list.select(3);
        list.move(1);
        assert list.preview().slot()==32;
        list.turn(-99);
        list.move(-1);
        assert list.page()==0 && list.preview().slot()==1 && menu.getInt("slot")==0;
        list.filter(SAVED,"");
        list.move(1);
        assert list.page()==0 && list.last()==0 && list.preview()==null;

        // A newly created slot changes category while its editor is open.
        list.filter(FREE,"#10");
        assert list.size()==1 && list.preview().slot()==10;
        var draft=row(10,"North Gate");
        draft.putInt("mask",3);
        drafts.add(draft);
        list.accept(menu);
        assert list.preview()==null;
        list.reveal(10);
        assert list.filter()==SAVED && list.query().equals("#10");
        assert list.preview().slot()==10 && list.preview().kind()==DRAFT;
        assert list.preview().mask()==3 && list.preview().map()==null;
        list.filter(DRAFT,"  north GATE ");
        assert list.size()==1 && list.preview().slot()==10;
        draft.putString("name","东门");
        list.accept(menu);
        list.reveal(10);
        assert list.filter()==DRAFT && list.query().isEmpty() && list.preview().name().equals("东门");
        drafts.clear();
        maps.add(row(10,"东门"));
        list.accept(menu);
        list.reveal(10);
        assert list.filter()==SAVED && list.preview().kind()==READY && list.ready()==1;
        maps.clear();
        list.accept(menu);
        list.reveal(10);
        assert list.filter()==FREE && list.preview().slot()==10 && list.page()==1;
    }

    private static void refresh() {
        var maps=new ListTag();
        for(int i=1;i<=15;i++) maps.add(row(i,"Depot"));
        var drafts=new ListTag();
        drafts.add(row(20,"Depot"));
        var menu=menu(15,maps,drafts);
        var list=new MapAdminList();
        list.accept(menu);
        assert list.filter()==SAVED && list.size()==16 && list.ready()==15;
        assert list.preview().slot()==15 && list.page()==2;
        list.filter(READY,"Depot");
        list.turn(2);
        assert list.row(0).map().equals(maps.getCompound(14)) && list.row(1)==null;
        maps.remove(0);
        list.accept(menu);
        assert list.page()==1 && list.last()==1 && list.preview().slot()==15;
        assert list.query().equals("Depot") && list.filter()==READY;
        list.filter(SAVED,"#1");
        assert list.size()==0;
        list.filter(SAVED,"20");
        assert list.size()==1 && list.preview().kind()==DRAFT;
        list.filter(FREE,"");
        assert list.size()==17;
    }

    private static void boundsOnly() {
        var list=new MapAdminList();
        var maps=new ListTag();
        var drafts=new ListTag();
        var data=menu(3,maps,drafts);
        var ffa=new ListTag();
        data.put("ffaMaps",ffa);
        var draft=row(3,"Courtyard");
        draft.putInt("mask",17);
        drafts.add(draft);
        var bounds=row(3,"Courtyard");
        bounds.putBoolean("ffaOnly",true);
        bounds.putInt("radar",42);
        ffa.add(bounds);
        maps.add(row(7,"Ice"));
        ffa.add(row(7,"Ice"));
        list.accept(data);
        assert list.size()==2 && list.ready()==2;
        assert list.preview().kind()==READY && list.preview().map().getBoolean("ffaOnly");
        assert list.preview().mask()==17 && list.readyMaps().getCompound(0).getInt("radar")==42;
        list.filter(DRAFT,"");
        assert list.size()==0;
        list.filter(READY,"#3");
        assert list.size()==1;
        maps.add(bounds); // Host packets can already include every FFA map.
        list.accept(data);
        assert list.ready()==2 && list.size()==1;
        maps.remove(1);
        ffa.clear();
        list.accept(data);
        assert list.size()==0 && list.ready()==1;
        list.reveal(3);
        assert list.preview().kind()==DRAFT && list.preview().map()==null;
    }

    private static void legacy() {
        var list=new MapAdminList();
        list.accept(menu(0,new ListTag(),new ListTag()));
        var old=row(8,"Legacy");
        var maps=new ListTag();
        maps.add(row(1,"Ready"));
        maps.add(row(0,"Test"));
        maps.add(row(9,"Out of range"));
        old.put("maps",maps);
        list.accept(old);
        assert !list.detailed() && list.capacity()==8 && list.filter()==SAVED;
        assert list.size()==8 && list.ready()==1 && list.page()==1;
        assert list.preview().kind()==SAVED && list.preview().name().equals("Legacy");
        list.filter(READY,"");
        assert list.size()==1 && list.preview().slot()==1;
    }

    public static void main(String[] args) {
        browse();
        refresh();
        boundsOnly();
        legacy();
        var maps=new ListTag();
        maps.add(row(Integer.MAX_VALUE,"Far"));
        var data=menu(0,maps,new ListTag());
        data.putInt("freeSlot",1);
        var sparse=new MapAdminList();
        sparse.accept(data);
        assert sparse.capacity()==2 && sparse.ready()==1 && sparse.preview().slot()==Integer.MAX_VALUE;
        sparse.filter(FREE,"");
        assert sparse.size()==1 && sparse.preview().slot()==1;
        sparse.reveal(Integer.MAX_VALUE);
        assert sparse.filter()==SAVED && sparse.preview().slot()==Integer.MAX_VALUE;
        sparse.reveal(2);
        assert sparse.preview().slot()==Integer.MAX_VALUE;
        System.out.println("Map administration filters, paging, editor return and legacy slots passed");
    }
}
