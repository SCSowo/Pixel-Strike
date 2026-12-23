package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class StartVote {
    private static StartVote active;
    private final ServerLevel world;
    private final Room room;
    private final int deadline;
    private final Map<UUID,Integer> votes=new HashMap<>();

    record Room(Map<Integer,UUID> seats,Set<UUID> voters) {
        int required() { return voters.size()/2+1; }
    }

    StartVote(ServerLevel world,Room room,int now) {
        this.world=world;
        this.room=room;
        deadline=now+45*20;
    }

    private static Room eligible(ServerLevel world) {
        if(RoundDemo.running() || RoundDemo.count(true)==0 || RoundDemo.count(false)==0) return null;
        var players=world.getServer().getPlayerList();
        for(var player:players.getPlayers()) if(player.hasPermissions(2)) return null;
        var seats=new HashMap<Integer,UUID>();
        var voters=new HashSet<UUID>();
        for(int i=0;i<RoundDemo.teamSize()*2;i++) {
            var id=RoundDemo.seat(i);
            if(id==null) continue;
            seats.put(i,id);
            if(Guards.isBot(id)) continue;
            var player=players.getPlayer(id);
            if(player==null || player.serverLevel()!=world || !player.isAlive()) return null;
            voters.add(id);
        }
        return voters.isEmpty()?null:new Room(seats,voters);
    }

    private void announce(Component message) {
        for(var id:room.voters) {
            var player=world.getServer().getPlayerList().getPlayer(id);
            if(player!=null) player.sendSystemMessage(message);
        }
    }

    boolean expired(int now) {return deadline-now<=0;}
    int count(int slot) {return Collections.frequency(votes.values(),slot);}
    boolean vote(UUID id,int slot) {
        if(!room.voters.contains(id) || slot<1 || slot>Arena.SLOTS) return false;
        votes.put(id,slot);
        return count(slot)>=room.required();
    }

    public static void clear() {active=null;}

    public static void tick(MinecraftServer server) {
        if(active==null) return;
        if(active.world.getServer()!=server || RoundDemo.running()) {active=null;return;}
        if(active.expired(server.getTickCount()) || !active.room.equals(eligible(active.world))) {
            active.announce(Component.translatableWithFallback("pixelstrike.vote.end","开赛投票已结束，未开赛。"));
            active=null;
        }
    }

    public static void describe(ServerPlayer player,CompoundTag menu) {
        var world=player.serverLevel();
        var room=eligible(world);
        if(room==null || !room.voters.contains(player.getUUID())) return;
        menu.putInt("voteNeed",room.required());
        if(active==null || active.world!=world || !active.room.equals(room)) return;
        menu.putInt("voteTime",Math.max(0,(active.deadline-world.getServer().getTickCount()+19)/20));
        menu.putInt("voteMine",active.votes.getOrDefault(player.getUUID(),0));
        for(int i=1;i<=Arena.SLOTS;i++) menu.putInt("votes"+i,active.count(i));
    }

    public static String cast(ServerPlayer player,int selected,String target) {
        var world=player.serverLevel();
        var maps=Arena.get(world);
        if(selected!=maps.selected || !target.matches("[1-8]") || !Arena.ready(maps.slots.getCompound(target))) return "poll";
        var room=eligible(world);
        if(room==null || !room.voters.contains(player.getUUID())) return "poll";
        tick(world.getServer());
        int slot=Integer.parseInt(target);
        boolean first=active==null;
        if(first) active=new StartVote(world,room,world.getServer().getTickCount());
        if(active.world!=world || !active.room.equals(room)) return "poll";
        if(!active.vote(player.getUUID(),slot)) {
            if(first) active.announce(Component.translatableWithFallback("pixelstrike.vote.begin",
                    "%s 发起开赛投票（#%s %s）。45 秒内打开 F6 → 地图选择投票，同图达到 %s 票即开赛。",
                    player.getDisplayName(),target,maps.slots.getCompound(target).getString("name"),room.required()));
            return "poll";
        }
        var passed=active;
        active=null;
        if(!maps.selectPlayable(target)) return "refresh";
        var result=RoundDemo.startFromMenu(player);
        if(!"close".equals(result)) {
            maps.editSlot(selected);
            passed.announce(Component.translatableWithFallback("pixelstrike.vote.failed","投票通过，但开赛失败，请检查地图和出生点。"));
        }
        return result;
    }
}
