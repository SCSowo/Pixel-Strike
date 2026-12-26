package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.ArenaPackets;
import java.util.*;
import net.minecraft.nbt.*;

/** One stream per visibility group. Filter before comparing, including the empty case. */
final class BodyFrames {
    private Map<UUID,CompoundTag> previous=Map.of();
    private ArenaPackets.Radar full,partial;
    private boolean changed;

    static ArenaPackets.Radar packet(Collection<CompoundTag> entries,boolean delta) {
        var list=new ListTag();
        list.addAll(entries);
        var tag=new CompoundTag();
        tag.putString("overlay","corpses");
        tag.put("bodies",list);
        if(delta) tag.putBoolean("delta",true);
        return new ArenaPackets.Radar(tag);
    }

    // Frames are immutable once published. Sleeping bodies share their cached tags.
    void prepare(Map<UUID,CompoundTag> visible) {
        var updates=new ArrayList<CompoundTag>();
        visible.forEach((id,tag)->{
            if(!tag.equals(previous.get(id))) updates.add(tag);
        });
        boolean removed=!visible.keySet().containsAll(previous.keySet());
        changed=removed || !updates.isEmpty();
        full=packet(visible.values(),false);
        partial=removed || updates.size()==visible.size()?full:packet(updates,true);
        previous=visible;
    }

    ArenaPackets.Radar next(boolean fresh,boolean compact,boolean heartbeat) {
        if(fresh) return full;
        if(previous.isEmpty() && !changed) return null;
        if(heartbeat) return full;
        if(!changed) return null;
        return compact?partial:full;
    }

    void clear() {
        previous=Map.of();
        full=partial=null;
    }
}
