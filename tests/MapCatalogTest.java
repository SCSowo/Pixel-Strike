package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import java.util.Arrays;
import java.util.Set;

public class MapCatalogTest {
    private static CompoundTag map(String name,int x,int z) {
        var n=new CompoundTag();
        n.putString("name",name);
        n.putIntArray("t",new int[]{x-10,x-10,-50,-50,z,z});
        n.putIntArray("ct",new int[]{x+10,x+10,-50,-50,z,z});
        n.putIntArray("a",new int[]{x-1,x+1,-50,-50,z-5,z-5});
        n.putIntArray("b",new int[]{x,x,-50,-50,z+5,z+5});
        return n;
    }

    private static void drafts() {
        var arena=new Arena();
        assert arena.drafts().isEmpty();
        var named=new CompoundTag();
        named.putString("name","Workshop");
        for(String key:new String[]{"0","01","2147483648","2"}) arena.slots.put(key,named.copy());
        var blank=new CompoundTag();
        blank.putString("name","   ");
        arena.slots.put("3",blank);
        arena.slots.put("4",map("Ready",0,0));
        var partial=map("Incomplete",0,0);
        partial.remove("a");
        partial.putLong("corner",17);
        partial.putFloat("ctYaw",90);
        arena.slots.put("5",partial);
        var outside=map("Outside",0,0);
        outside.putIntArray("bounds",new int[]{-9,10,-52,-48,-5,5});
        arena.slots.put("6",outside);
        var invalid=new CompoundTag();
        invalid.putIntArray("b",new int[]{0,1});
        arena.slots.put("7",invalid);

        // Removing the boundary can leave a slot with only fixed spawns.
        var points=new CompoundTag();
        points.putInt("revision",1);
        var spawnOnly=new CompoundTag();
        spawnOnly.put(SpawnPoints.KEY,points);
        arena.slots.put("8",spawnOnly.copy());
        var ct=new ListTag();
        var position=new CompoundTag();
        position.putDouble("x",52.5);
        ct.add(position);
        points.put("ct",ct);
        arena.slots.put("32",spawnOnly);

        var drafts=arena.drafts();
        assert drafts.size()==5 && arena.playable().size()==1;
        assert arena.selected==0 && !arena.isDirty();
        int[] slots={2,5,6,7,32};
        // A valid boundary may still exclude a zone. All bits set does not imply playable.
        int[] masks={0,0b01011,0b11111,0,0};
        for(int i=0;i<slots.length;i++) {
            var row=drafts.getCompound(i);
            assert row.getAllKeys().equals(Set.of("slot","name","mask"));
            assert row.getInt("slot")==slots[i] && row.getInt("mask")==masks[i] : row;
            assert !arena.selectPlayable(Integer.toString(slots[i]));
        }
        assert drafts.getCompound(0).getString("name").equals("Workshop");
        drafts.getCompound(0).putString("name","Local");
        assert arena.slots.getCompound("2").getString("name").equals("Workshop");
    }

    public static void main(String[] args) {
        drafts();
        var arena=new Arena();
        for(int slot=0;slot<=100;slot++) assert Arena.parseSlot(Integer.toString(slot))==slot;
        for(String bad:new String[]{"","00","-1","+2","033","01","1 "," 8","９","99999999999999999999999","2147483648",null})
            assert Arena.parseSlot(bad)==-1;
        assert arena.playable().isEmpty();
        var first=map("same",0,0);
        first.putLong("corner",17);
        first.put(SpawnPoints.KEY,new CompoundTag());
        var bad=first.copy();
        bad.remove("a");
        var outside=first.copy();
        outside.putIntArray("bounds",new int[]{-9,10,-52,-48,-5,5});
        var broken=first.copy();
        broken.putIntArray("b",new int[]{0,1});
        arena.slots.put("0",first.copy());
        arena.slots.put("8",map("same",-337,-303));
        arena.slots.put("1",first);
        arena.slots.put("3",bad);
        arena.slots.put("4",outside);
        arena.slots.put("5",map("",42,19));
        arena.slots.put("6",broken);
        arena.slots.put("2147483648",first.copy());
        arena.slots.put("01",first.copy());
        var maps=arena.playable();
        assert maps.size()==3 && arena.selected==0 && !arena.isDirty();
        var row=maps.getCompound(0);
        assert row.getAllKeys().equals(Set.of("slot","name","layout","radar","defusalOnly"));
        assert row.getInt("slot")==1 && row.getString("name").equals("same");
        assert row.getInt("radar")==Arena.radarKey(first);
        assert row.getInt("radar")!=maps.getCompound(2).getInt("radar");
        var edited=first.copy();
        edited.putString("name","renamed");
        assert Arena.radarKey(first)==Arena.radarKey(edited);
        edited.putIntArray("bounds",new int[]{-10,10,-52,-48,-5,5});
        assert Arena.radarKey(first)!=Arena.radarKey(edited);
        assert maps.getCompound(1).getInt("slot")==5 && maps.getCompound(1).getString("name").isEmpty();
        assert maps.getCompound(2).getInt("slot")==8;
        assert Arrays.equals(row.getIntArray("layout"),new int[]{-500,0,500,0,0,-250,0,250});
        assert Arrays.equals(row.getIntArray("layout"),maps.getCompound(2).getIntArray("layout"));
        row.putString("name","changed");
        assert first.getString("name").equals("same");
        for(String invalid:new String[]{"","0","2","3","4","6","9","2147483648","-1","01","1 ","+1","2147483648"}) {
            assert !arena.selectPlayable(invalid);
            assert arena.selected==0 && !arena.isDirty();
        }
        assert arena.selectPlayable("8") && arena.selected==8 && arena.isDirty();
        var saved=Arena.load(arena.save(new CompoundTag()));
        assert saved.selected==8 && saved.playable().size()==3;
        saved.slots.getCompound("1").remove("ct");
        assert !saved.selectPlayable("1") && saved.selected==8 && !saved.isDirty();
        assert saved.selectPlayable("5") && saved.current().getString("name").isEmpty();
        assert saved.slots.getCompound("0").equals(first);
        saved.editSlot(9);
        saved.store(map("New",42,19));
        assert saved.selectPlayable("9") && saved.current().getString("name").equals("New");
        saved.editSlot(32);
        saved.store(map("Last",47,10));
        var restored=Arena.load(saved.save(new CompoundTag()));
        assert restored.selected==32 && restored.current().getString("name").equals("Last");
        assert restored.selectPlayable("9") && restored.selectPlayable("32");
        assert restored.freeSlot()==2 && restored.adjacent(true)==0;
        restored.editSlot(Integer.MAX_VALUE);
        restored.store(first.copy());
        restored=Arena.load(restored.save(new CompoundTag()));
        assert restored.selected==Integer.MAX_VALUE && restored.selectPlayable("2147483647");
        assert restored.adjacent(false)==32 && restored.adjacent(true)==0;
        restored.editSlot(-1);
        assert restored.selected==Integer.MAX_VALUE;
        var corrupt=restored.save(new CompoundTag());
        for(int invalid:new int[]{-1,Integer.MIN_VALUE}) {
            corrupt.putInt("selected",invalid);
            var fallback=Arena.load(corrupt);
            assert fallback.selected==0 && fallback.slots.equals(restored.slots);
        }

        var same=map("",0,0);
        for(int i=1;i<4;i++) same.putIntArray(Arena.KEYS[i],same.getIntArray("t"));
        for(int i=1;i<=128;i++) saved.slots.put(Integer.toString(i),same.copy());
        var all=saved.playable();
        assert all.size()==128;
        for(int i=0;i<all.size();i++) {
            assert all.getCompound(i).getInt("slot")==i+1;
            assert Arrays.equals(all.getCompound(i).getIntArray("layout"),new int[8]);
        }
        System.out.println("Sparse map IDs, legacy saves, projection and selection tests passed");
    }
}
