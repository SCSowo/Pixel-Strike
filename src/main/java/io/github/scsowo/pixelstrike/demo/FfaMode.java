package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;

enum FfaMode implements RoomMode {
    INSTANCE;

    public String id() {return "pixelstrike:ffa";}
    public List<Preset> presets() {return List.of(new Preset("ffa",MatchSeats.CASUAL,MatchSeats.CASUAL));}
    public String currentPreset() {return "ffa";}
    public boolean supports(Map<Integer,UUID> seats,Preset preset) {
        return seats.size()>=2 && seats.size()<=capacity()
                && seats.keySet().stream().allMatch(i->i>=0 && i<capacity());
    }
    public boolean acceptsMap(CompoundTag map) {return Arena.allowsFfa(map);}
    public boolean apply(Preset preset) {
        if(!RoundDemo.limits(preset.t(),preset.ct())) return false;
        RoundDemo.selectMode(true);
        return true;
    }
    public boolean busy() {return DemoC4.isActive();}
    public String launch(ServerPlayer player,ServerLevel level) {
        return RoundDemo.launch(player,level,Rooms.rulesForFfa());
    }
    public void tick(MinecraftServer server) {DefusalMode.INSTANCE.tick(server);}
    public void clear() {DefusalMode.INSTANCE.clear();}
}
