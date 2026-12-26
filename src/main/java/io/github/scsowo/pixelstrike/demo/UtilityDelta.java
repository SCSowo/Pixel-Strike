package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Shared, read-only utility snapshots. Camera-specific flash is attached after encoding. */
public final class UtilityDelta {
    private static final int PERIOD=20;
    private static final String[] FIELDS={"fire","fireY","throws"};

    static CompoundTag withFlash(CompoundTag frame,int flash) {
        if(flash<=0) return frame;
        var data=new CompoundTag();
        for(String key:frame.getAllKeys()) data.put(key,frame.get(key));
        data.putInt("flash",flash);
        return data;
    }

    static final class Sender<T> {
        private final Map<T,CompoundTag> previous=new WeakHashMap<>();
        private final Map<CompoundTag,CompoundTag> patches=new IdentityHashMap<>();
        private CompoundTag source,full;

        void forget(T viewer) {previous.remove(viewer);}
        void clear() {previous.clear();patches.clear();source=full=null;}

        CompoundTag next(T viewer,CompoundTag data,int now,boolean enabled) {
            if(!enabled) {forget(viewer);return data;}
            // Generate one patch per distinct baseline, even when several cameras have different flash.
            if(source!=data || full.getInt("frame")!=now) {
                patches.clear();
                source=data;
                full=new CompoundTag();
                for(String k:data.getAllKeys()) full.put(k,data.get(k));
                full.putInt("frame",now);
            }
            var old=previous.put(viewer,full);
            if(old==null || old.getInt("frame")>=now || old.getInt("frame")/PERIOD!=now/PERIOD) return full;
            return patches.computeIfAbsent(old,base->diff(base,full));
        }
    }

    private static CompoundTag diff(CompoundTag old,CompoundTag full) {
        var out=new CompoundTag();
        out.putString("overlay","utility");
        out.putInt("frame",full.getInt("frame"));
        out.putInt("base",old.getInt("frame"));
        for(String k:FIELDS) if(!full.get(k).equals(old.get(k))) out.put(k,full.get(k));
        var before=old.getList("clouds",Tag.TAG_COMPOUND);
        var after=full.getList("clouds",Tag.TAG_COMPOUND);
        var patches=new ListTag();
        boolean changed=before.size()!=after.size();
        int elapsed=full.getInt("frame")-old.getInt("frame");
        // Smoke is appended and expires in place. Match in order even for coincident origins.
        int cursor=0;
        for(int i=0;i<after.size();i++) {
            var cloud=after.getCompound(i);
            int j=cursor;
            while(j<before.size() && !sameCloud(before.getCompound(j),cloud,elapsed)) j++;
            if(j==before.size()) {
                patches.add(cloud);
                changed=true;
                continue;
            }
            cursor=j+1;
            var patch=cuts(before.getCompound(j).getList("cuts",Tag.TAG_INT_ARRAY),
                    cloud.getList("cuts",Tag.TAG_INT_ARRAY));
            if(j!=i) patch.putByte("from",(byte)j);
            changed|=!patch.isEmpty();
            patches.add(patch);
        }
        if(changed) out.put("clouds",patches);
        return out;
    }

    private static boolean sameCloud(CompoundTag old,CompoundTag cloud,int elapsed) {
        return old.getLong("origin")==cloud.getLong("origin") && old.getInt("age")+elapsed==cloud.getInt("age")
                && old.get("cells").equals(cloud.get("cells"));
    }

    // Up to twenty persistent holes, in insertion order. Eviction may skip an older HE opening.
    private static CompoundTag cuts(ListTag before,ListTag after) {
        var patch=new CompoundTag();
        if(before.equals(after)) return patch;
        int keep=0,next=0;
        for(int i=0;i<before.size() && next<after.size();i++) {
            if(before.get(i).equals(after.get(next))) {
                keep|=1<<i;
                next++;
            }
        }
        patch.putInt("keep",keep);
        if(next<after.size()) {
            var added=new ListTag();
            while(next<after.size()) added.add(after.get(next++));
            patch.put("cuts",added);
        }
        return patch;
    }

    public static final class Receiver {
        private CompoundTag previous;
        public void clear() {previous=null;}

        public CompoundTag apply(CompoundTag packet) {
            if(!packet.contains("base")) {
                previous=packet.contains("frame")?packet:null;
                return packet;
            }
            if(previous==null || previous.getInt("frame")!=packet.getInt("base")) return null;
            int elapsed=packet.getInt("frame")-packet.getInt("base");
            if(elapsed<=0 || elapsed>=PERIOD) return null;
            var old=previous.getList("clouds",Tag.TAG_COMPOUND);
            var patches=packet.getList("clouds",Tag.TAG_COMPOUND);
            int count=packet.contains("clouds")?patches.size():old.size();
            if(count>12) return null;
            var clouds=new ListTag();
            for(int i=0;i<count;i++) {
                var patch=patches.isEmpty()?null:patches.getCompound(i);
                if(patch!=null && patch.contains("origin")) {
                    clouds.add(patch);
                    continue;
                }
                int from=patch!=null && patch.contains("from")?patch.getByte("from"):i;
                if(from<0 || from>=old.size()) return null;
                var base=old.getCompound(from);
                if(!base.contains("origin") || !base.contains("cells")) return null;
                var cloud=new CompoundTag();
                cloud.put("origin",base.get("origin"));
                cloud.put("cells",base.get("cells"));
                cloud.putInt("age",base.getInt("age")+elapsed);
                var cuts=base.getList("cuts",Tag.TAG_INT_ARRAY);
                if(patch!=null && patch.contains("keep")) {
                    int keep=patch.getInt("keep");
                    if(cuts.size()>20 || keep>>>cuts.size()!=0) return null;
                    var updated=new ListTag();
                    for(int j=0;j<cuts.size();j++) if((keep&(1<<j))!=0) updated.add(cuts.get(j));
                    updated.addAll(patch.getList("cuts",Tag.TAG_INT_ARRAY));
                    if(updated.size()>20) return null;
                    cuts=updated;
                }
                cloud.put("cuts",cuts);
                clouds.add(cloud);
            }
            var full=new CompoundTag();
            full.putString("overlay","utility");
            full.putInt("frame",packet.getInt("frame"));
            if(packet.contains("flash")) full.put("flash",packet.get("flash"));
            full.put("clouds",clouds);
            for(String k:FIELDS) {
                var field=packet.contains(k)?packet.get(k):previous.get(k);
                if(field==null) return null;
                full.put(k,field);
            }
            previous=full;
            return full;
        }
    }
}
