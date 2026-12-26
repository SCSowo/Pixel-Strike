package io.github.scsowo.pixelstrike.network;

import net.minecraft.nbt.CompoundTag;

/** Compare complete, already visibility-filtered radar frames. Replace lists atomically. */
public final class RadarFrames {
    private CompoundTag previous;
    private long fullAt;

    public void clear() {previous=null;}

    public CompoundTag advance(CompoundTag data,int frame,long now) {
        data.putInt("frame",frame);
        var old=previous;
        previous=data;
        if(old==null || now<fullAt || now-fullAt>=20
                || old.getLong("matchId")!=data.getLong("matchId")
                || old.getInt("replayRound")!=data.getInt("replayRound")
                || old.getBoolean("attack")!=data.getBoolean("attack")
                || old.getBoolean("broadcast")!=data.getBoolean("broadcast")) {
            fullAt=now;
            return null;
        }
        // Dropped optional fields (e.g. pickupC4) require replacement, never a stale merge.
        for(String key:old.getAllKeys()) if(!key.equals("clock") && !data.contains(key)) {
            fullAt=now;
            return null;
        }
        var delta=new CompoundTag();
        delta.putInt("base",old.getInt("frame"));
        for(String key:data.getAllKeys()) {
            if(key.equals("clock") || !data.get(key).equals(old.get(key))) delta.put(key,data.get(key));
        }
        return delta;
    }

    public static CompoundTag restore(CompoundTag old,CompoundTag packet) {
        if(!packet.contains("base")) return packet;
        if(old==null || !old.contains("frame") || old.getInt("frame")!=packet.getInt("base")
                || !packet.contains("frame")) return null;
        // The clock is a new timing sample only when explicitly present in this packet.
        var next=new CompoundTag();
        for(String key:old.getAllKeys()) if(!key.equals("clock")) next.put(key,old.get(key));
        for(String key:packet.getAllKeys()) if(!key.equals("base")) next.put(key,packet.get(key));
        return next;
    }
}
