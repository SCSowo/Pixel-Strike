package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;

enum DefusalMode implements RoomMode {
    INSTANCE;

    private static final List<Preset> PRESETS=List.of(
            new Preset("competitive",MatchSeats.COMPETITIVE,MatchSeats.COMPETITIVE),
            new Preset("casual",MatchSeats.CASUAL,MatchSeats.CASUAL));

    public String id() {return "pixelstrike:defusal";}
    public List<Preset> presets() {return PRESETS;}
    public String currentPreset() {return RoundDemo.casual()?"casual":"competitive";}
    public boolean supports(Map<Integer,UUID> seats,Preset preset) {
        long attackers=seats.keySet().stream().filter(MatchSeats::attacker).count();
        long defenders=seats.size()-attackers;
        return attackers>0 && defenders>0 && attackers<=preset.t() && defenders<=preset.ct();
    }
    public boolean acceptsMap(CompoundTag map) {return Arena.allowsDefusal(map);}
    public boolean apply(Preset preset) {
        if(!RoundDemo.limits(preset.t(),preset.ct())) return false;
        RoundDemo.selectMode("casual".equals(preset.id()));
        return true;
    }
    public boolean busy() {return DemoC4.isActive();}
    public String launch(ServerPlayer player,ServerLevel level) {return RoundDemo.launch(player,level);}
    public void tick(MinecraftServer server) {
        DemoC4.tick(server);
        BehaviorLog.check();
        RoundDemo.tick();
        MatchMovement.tick(server);
        ObjectiveAction.tick();
        RoundLoot.tick();
    }
    public void clear() {
        ObjectiveAction.clear();
        MatchMovement.clear();
    }
}
