package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;

/** A mode owns its admission rules and match runtime. RoomFlow only sees allowed preset IDs. */
interface RoomMode {
    record Preset(String id,int t,int ct) {}
    String id();
    List<Preset> presets();
    String currentPreset();
    boolean supports(Map<Integer,UUID> seats,Preset preset);
    boolean acceptsMap(CompoundTag map);
    boolean apply(Preset preset);
    boolean busy();
    String launch(ServerPlayer player,ServerLevel level);
    void tick(MinecraftServer server);
    void clear();

    default int capacity() {
        return presets().stream().mapToInt(p->p.t()+p.ct()).max().orElse(0);
    }
    default Set<String> options(Map<Integer,UUID> seats) {
        var ids=new HashSet<String>();
        for(var preset:presets()) if(supports(seats,preset)) ids.add(preset.id());
        return Set.copyOf(ids);
    }
    default boolean configure(String id) {
        for(var preset:presets()) if(preset.id().equals(id)) return apply(preset);
        return false;
    }
}
