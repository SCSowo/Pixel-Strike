package io.github.scsowo.pixelstrike.network;

import io.github.scsowo.pixelstrike.client.ArenaScreen;
import io.github.scsowo.pixelstrike.client.RadarView;
import io.github.scsowo.pixelstrike.demo.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import java.util.*;

public final class ArenaPackets {
    // Codes 0..59 belong to the legacy team/slot editor.
    public static final int GUN_ADMIN_CODE=60;
    public record Request(String action,int slot,String value) {}
    public record MotionKeys(int token,int sequence,int buttons) {}
    public record GunEdit(int code,boolean adding,String key,String team,int price,int reserve,Integer reward) {
        public GunEdit(int code,boolean adding,String key,String team,int price,int reserve) {
            this(code,adding,key,team,price,reserve,null);
        }
    }
    public record Menu(CompoundTag data) {}
    public record Watch(int target,CompoundTag frame) {
        public Watch(int target) { this(target,null); }
    }
    public record Music(String track) {}
    public record Store(CompoundTag data) {}
    public record Radar(CompoundTag data) {}

    // Protocol 16 clients that predate partial snapshots ignore this overlay. Only
    // opt in the replying connection, never another player logging in with its UUID.
    public static final int COMPACT_FEATURES=1|2|4|8|16;
    private static final Map<net.minecraft.server.network.ServerGamePacketListenerImpl,Integer> compact=new WeakHashMap<>();
    public static void offerCompact(ServerPlayer p) {
        var tag=new CompoundTag();
        tag.putString("overlay","compact1");
        send(p,new Radar(tag));
    }
    public static boolean compact(ServerPlayer p) {return compact.containsKey(p.connection);}
    static boolean localSparks(ServerPlayer p) {return (compact.getOrDefault(p.connection,0)&1)!=0;}
    public static boolean radarDeltas(ServerPlayer p) {return (compact.getOrDefault(p.connection,0)&2)!=0;}
    public static boolean utilityDeltas(ServerPlayer p) {return (compact.getOrDefault(p.connection,0)&4)!=0;}
    public static boolean movement(ServerPlayer p) {return (compact.getOrDefault(p.connection,0)&8)!=0;}
    public static boolean airStrafe(ServerPlayer p) {return (compact.getOrDefault(p.connection,0)&16)!=0;}
    public static void forget(ServerPlayer p) {compact.remove(p.connection);}

    public static void register() {
        var c=PixelStrikeNetwork.CHANNEL;
        c.registerMessage(16,MotionKeys.class,(m,b)->b.writeVarInt(m.token).writeVarInt(m.sequence).writeByte(m.buttons),
                b->new MotionKeys(b.readVarInt(),b.readVarInt(),b.readUnsignedByte()),(m,s)->{
            var ctx=s.get(); var p=ctx.getSender();
            if(p!=null) ctx.enqueueWork(()->io.github.scsowo.pixelstrike.demo.Rooms.run(p,()->MatchMovement.keys(p,m)));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        c.registerMessage(13,Watch.class,(m,b)->{
            b.writeInt(m.target);
            if(m.frame!=null) b.writeNbt(m.frame);
        },b->new Watch(b.readInt(),b.isReadable()?b.readNbt():null),(m,s)->{
            var ctx=s.get();
            ctx.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->
                    io.github.scsowo.pixelstrike.client.WatchView.accept(m.target,m.frame)));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        c.registerMessage(12,Music.class,(m,b)->b.writeUtf(m.track,24),b->new Music(b.readUtf(24)),(m,s)->{
            var ctx=s.get();
            ctx.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->
                    io.github.scsowo.pixelstrike.client.RecordPlayer.play(m.track)));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        c.registerMessage(11,Store.class,(m,b)->b.writeNbt(m.data),b->new Store(b.readNbt()),(m,s)->{
            var ctx=s.get();
            ctx.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->
                    io.github.scsowo.pixelstrike.client.ShopScreen.accept(m.data)));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        c.registerMessage(15,GunEdit.class,(m,b)->{
            b.writeInt(m.code); b.writeBoolean(m.adding); b.writeUtf(m.key,GunCatalog.MAX_KEY);
            b.writeUtf(m.team,2); b.writeInt(m.price); b.writeInt(m.reserve);
            // Older editors omit the reward. A missing value must never reset a saved override.
            if(m.reward!=null) b.writeInt(m.reward);
        },b->new GunEdit(b.readInt(),b.readBoolean(),b.readUtf(GunCatalog.MAX_KEY),b.readUtf(2),
                b.readInt(),b.readInt(),b.isReadable()?b.readInt():null),(m,s)->{
            var ctx=s.get(); var p=ctx.getSender();
            if(p!=null) ctx.enqueueWork(()->io.github.scsowo.pixelstrike.demo.Rooms.run(p,()->Shop.editGun(p,m)));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        c.registerMessage(7,Request.class,(m,b)->{
            b.writeUtf(m.action,24); b.writeInt(m.slot); b.writeUtf(m.value,valueLimit(m.action));
        },b->{
            String action=b.readUtf(24);
            return new Request(action,b.readInt(),b.readUtf(valueLimit(action)));
        },(m,s)->{
            var ctx=s.get(); var p=ctx.getSender();
            if(p!=null) ctx.enqueueWork(()->io.github.scsowo.pixelstrike.demo.Rooms.run(p,()->handle(p,m)));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        c.registerMessage(8,Menu.class,(m,b)->b.writeNbt(m.data),b->new Menu(b.readNbt()),(m,s)->{
            var ctx=s.get();
            ctx.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->ArenaScreen.open(m.data)));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        c.registerMessage(9,Radar.class,(m,b)->b.writeNbt(m.data),b->new Radar(b.readNbt()),(m,s)->{
            var ctx=s.get();
            ctx.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->RadarView.accept(m.data)));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    private static int valueLimit(String action) {
        return switch(action) {
            case "loadout","gunRemove","roomSet","roomStart","buy","buyDrop","refund","starter","startAllow","startBlock",
                    "botAllow","botBlock","botAdd","botDrop" -> GunCatalog.MAX_KEY;
            case "botName" -> 32+BotRoster.NAME_LIMIT;
            case "botPro" -> 32+BotRoster.TEAM_LIMIT;
            case "aiSave","aiUse","aiDelete","aiOverwrite" -> 15+BotRoster.TEAM_LIMIT;
            default -> 32;
        };
    }
    public static void send(ServerPlayer p,Object packet) {
        PixelStrikeNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(()->p),packet);
    }
    public static int open(ServerPlayer p,String msg) {
        try(var binding=Rooms.bind(p)) {return open(p,msg,false);}
    }
    // Validate all four legacy regions before showing the import action or changing a map.
    private static CompoundTag legacyZones(ServerPlayer p) {
        var old=p.getServer().getCommandStorage().get(ResourceLocation.fromNamespaceAndPath("cs2d","tmp")).getList("z",3);
        if(old.size()!=28) return null;
        var zones=new CompoundTag();
        for(int i=0;i<4;i++) {
            int[] q=new int[6];
            for(int j=0;j<6;j++) q[j]=old.getInt(i*6+j);
            if(old.getInt(24+i)!=1 || !Arena.valid(q,false)) return null;
            zones.putIntArray(Arena.KEYS[i],q);
        }
        return zones;
    }
    private static boolean editSpawns(ServerPlayer p,Arena arena) {
        return arena.selected!=0 && p.hasPermissions(2) && !RoundDemo.running();
    }
    private static void poll(ServerPlayer p,Request m) {
        if(m.value.startsWith("spawn:")) {
            var a=Arena.get(p.serverLevel());
            if(m.slot==a.selected && editSpawns(p,a)) {
                // While walking the map, don't send the whole lobby or reopen the editor.
                var n=new CompoundTag();
                n.putString("msg","spawnPoll");
                n.putInt("slot",a.selected);
                n.putBoolean("editSpawns",true);
                var data=a.current().getCompound(SpawnPoints.KEY);
                if(!m.value.equals("spawn:"+data.getInt("revision"))) n.put(SpawnPoints.KEY,data.copy());
                send(p,new Menu(n));
                return;
            }
        }
        open(p,"poll");
    }
    private static int open(ServerPlayer p,String msg,boolean showSpawns) {
        return open(p,msg,showSpawns,false);
    }
    private static int open(ServerPlayer p,String msg,boolean showSpawns,boolean showProfiles) {
        send(p,new Menu(menu(p,msg,showSpawns,showProfiles)));
        return 1;
    }
    private static CompoundTag menu(ServerPlayer p,String msg,boolean showSpawns,boolean showProfiles) {
        Arena a=Arena.get(p.serverLevel());
        var n=a.current().copy();
        n.remove("corner");
        var corner=a.corner(p);
        if(editSpawns(p,a) && corner!=null) {
            n.putLong("corner",corner.first().asLong());
            n.putString("cornerKey",corner.zone());
        } else if(corner!=null) a.cancelCorner(p);
        if(editSpawns(p,a)) n.putBoolean("editSpawns",true);
        if(showSpawns && n.getBoolean("editSpawns")) n.put(SpawnPoints.KEY,n.getCompound(SpawnPoints.KEY));
        else n.remove(SpawnPoints.KEY);
        n.putBoolean("records",!RoundDemo.participant(p) && !Rooms.watching(p));
        n.putBoolean("roomStock",true);
        n.putBoolean("casual",RoundDemo.casual());
        n.putString("serverBuild",io.github.scsowo.pixelstrike.PixelStrike.BUILD);
        n.putInt("slot",a.selected);
        n.putBoolean("op",p.hasPermissions(2));
        if(movement(p)) n.putBoolean("csMovement",MatchMovement.enabled(p));
        n.putBoolean("active",RoundDemo.running());
        RoundDemo.describeSurrender(p,n);
        if(!showSpawns) {
            Rooms.describe(p,n,a);
        }
        if(!RoundDemo.participant(p)) MusicKit.selected(p).write(n);
        n.putString("msg",msg);
        n.putString("team",RoundDemo.team(p));
        n.putInt("nt",RoundDemo.count(true));
        n.putInt("nc",RoundDemo.count(false));

        n.putBoolean("swapped",RoundDemo.switched());
        n.putInt("teamSize",RoundDemo.teamSize());
        n.putInt("tLimit",RoundDemo.limit(true));
        n.putInt("ctLimit",RoundDemo.limit(false));
        for(int i=0;i<RoundDemo.teamSize()*2;i++) {
            var id=RoundDemo.seat(i);
            if(id==null) continue;
            if(id.equals(p.getUUID())) n.putInt("seat",i);
            n.putUUID("u"+i,id);
            if(Guards.isBot(id)) {
                n.putBoolean("bot"+i,true);
                n.putByte("botSkin"+i,Guards.skin(id));
                n.putString("p"+i,Guards.nickname(id));
                n.putInt("number"+i,Guards.number(id));
                n.putInt("skill"+i,Guards.skill(id));
                continue;
            }
            var who=p.getServer().getPlayerList().getPlayer(id);
            if(who!=null) n.putString("p"+i,who.getGameProfile().getName());
        }
        if(n.getBoolean("op") && !n.getBoolean("active")) {
            if(!showSpawns && !showProfiles) {
                n.putInt("freeSlot",a.freeSlot());
                n.put("mapDrafts",a.drafts());
                if(a.selected>0 && Arrays.stream(Arena.KEYS).noneMatch(n::contains) && legacyZones(p)!=null)
                    n.putBoolean("canImport",true);
            }
            n.putBoolean("botPools",true);
            n.putBoolean("botMenu",true);
            n.putBoolean("gunAdmin",true);
            n.putInt("gunCount",Shop.gunCount(p.serverLevel()));
            n.putInt("manualPools",GunCatalog.manualPools(p.serverLevel()));
            Shop.botSummary(p.serverLevel(),n);
            var teams=new net.minecraft.nbt.ListTag();
            BotRoster.lineups(io.github.scsowo.pixelstrike.Config.BOT_PRO_TEAMS.get()).forEach((name,players)->{
                var team=new CompoundTag();
                team.putString("name",name);
                for(int i=0;i<5;i++) team.putString("p"+i,players.get(i));
                teams.add(team);
            });
            n.put("lineups",teams);
            var profiles=BotProfiles.get(p.serverLevel());
            n.putInt("profileRevision",profiles.revision());
            if(showProfiles) n.put("aiProfiles",profiles.save(new CompoundTag()));
        }
        var waiting=new net.minecraft.nbt.ListTag();
        var viewers=new net.minecraft.nbt.ListTag();
        for(var who:p.serverLevel().players()) if(Rooms.together(p,who) && !RoundDemo.participant(who) && "-".equals(RoundDemo.team(who))) {
            waiting.add(net.minecraft.nbt.StringTag.valueOf(who.getGameProfile().getName()));
            viewers.add(net.minecraft.nbt.NbtUtils.createUUID(who.getUUID()));
        }
        n.put("benchIds",viewers);
        n.put("bench",waiting);
        return n;
    }
    private static void handle(ServerPlayer p,Request m) {
        if (p.isRemoved()) return;
        if(m.action.equals("ffaKit")) {Rooms.ffaKit(p,m.slot,m.value);return;}
        if(Set.of("ready","unready","create","join","roomLeave","roomWatch").contains(m.action)) {
            boolean target=m.action.equals("join") || m.action.equals("roomWatch");
            boolean ok=(!target || m.value.isEmpty() || Rooms.matchesInstance(m.slot,m.value))
                    && Rooms.action(p,m.action.equals("roomLeave")?"leave":m.action.equals("roomWatch")?"watch":m.action,m.slot);
            // Joining or watching can change the scope. Reply from the destination, never the old room.
            Rooms.run(p,()->{
                var reply=menu(p,"poll",false,false);
                reply.putString("roomAction",m.action);
                reply.putBoolean("roomSuccess",ok);
                send(p,new Menu(reply));
            });
            return;
        }
        if(m.action.equals("roomPreset") || m.action.equals("roomMap")) {
            boolean ok=false;
            if(m.slot==Rooms.roomId(p)) {
                if(m.action.equals("roomMap")) ok=Rooms.action(p,"roomMap",Arena.parseSlot(m.value));
                else if(Rooms.presets().contains(m.value)) ok=Rooms.action(p,m.value,0);
            }
            open(p,ok?"":"refresh");
            return;
        }
        if(m.action.equals("hostStart")) {
            String prefix=Rooms.roomId(p)+":";
            boolean ok=m.value.startsWith(prefix)
                    && Rooms.action(p,"start:"+m.value.substring(prefix.length()),m.slot);
            open(p,ok?"":"refresh");
            return;
        }
        if (m.action.equals("compact1")) { compact.put(p.connection,m.slot & COMPACT_FEATURES); return; }
        if (m.action.equals("csMovement")) {
            if(!movement(p) || !("1".equals(m.value) || "0".equals(m.value))) return;
            MatchMovement.setEnabled(p,"1".equals(m.value));
            open(p,"poll");
            return;
        }
        if (m.action.equals("watch")) { RoundDemo.cycle(p,m.slot); return; }
        if (m.action.equals("throw")) { UtilityItem.release(p,m.slot,m.value); return; }
        if (m.action.equals("refund")) { Shop.refund(p,m.slot,m.value); return; }
        if (m.action.equals("shop") || m.action.equals("buy") || m.action.equals("buyDrop")) {
            Shop.request(p,m.action.equals("shop"),m.action.equals("buyDrop"),m.slot,m.value);
            return;
        }
        if (m.action.equals("open")) { open(p,""); return; }
        if (m.action.equals("manage")) {
            if(p.hasPermissions(2)) open(p,"manage");
            return;
        }
        if(m.action.equals("poll")) {poll(p,m); return;}
        if(m.action.equals("surrender")) {
            RoundDemo.surrender(p,m.slot,m.value);
            open(p,"poll");
            return;
        }
        if(m.action.equals("mapRadar")) {RadarPreviews.request(p,m.slot,m.value);return;}
        if(m.action.equals("music")) {
            var kit=Soundtrack.named(m.value);
            if(kit==null) return;
            if(!RoundDemo.participant(p) && kit!=MusicKit.selected(p)) MusicKit.select(p,kit);
            open(p,"poll");
            return;
        }
        // A public room in play must not lock the server-wide archive for everyone in the lobby.
        if(Set.of("records","roomRecords","historyPage").contains(m.action)) {
            if(RoundDemo.participant(p) || Rooms.watching(p)) return;
            var tag=new CompoundTag();
            tag.putString("msg","records");
            var archive=ServerMatches.get(p.serverLevel().getServer());
            if(!m.action.equals("records") || !"rank".equals(m.value))
                archive.page(tag,m.action.equals("historyPage")?m.slot:0,p.getUUID());
            if(!m.action.equals("historyPage"))
                archive.rankings(tag,m.action.equals("records")?m.slot:0,p.getUUID());
            tag.putBoolean("last",m.value.equals("last"));
            send(p,new Menu(tag));
            return;
        }
        if(Rooms.locked() && !RoundDemo.running()) return;
        if (RoundDemo.running()) {
            if (m.action.equals("stop")) {
                if(!p.hasPermissions(2)) return;
                RoundDemo.stopFromMenu(p);
                // Restoring a participant's inventory can close the current client screen.
                open(p,"manage");
                return;
            }
            open(p,""); return;
        }
        switch(m.action) {
            case "starter","startPool","startAllow","startBlock","startReset","startManual" -> { Shop.starter(p,m.action,m.slot,m.value); return; }
            case "botPool","botAllow","botBlock","botAuto","botManual" -> { Shop.botPool(p,m.action,m.slot,m.value); return; }
            case "botBoard","botAdd","botDrop","botAll" -> { Shop.botBoard(p,m.action,m.slot,m.value); return; }
            case "loadout" -> { Shop.loadout(p,m.slot,m.value); return; }
            case "gunAdmin" -> {
                if(m.slot==0 && m.value.isEmpty()) Shop.gunAdmin(p,"");
                return;
            }
            case "gunRemove" -> { Shop.removeGun(p,m.slot,m.value); return; }
            case "roomStock","roomSet","roomStart","roomKnife" -> {
                Shop.roomStock(p,m.action,m.slot,m.value);return;
            }
            case "knives","knifeAdd","knifeRemove" -> { KnifeLoadout.request(p,m.action,m.slot,m.value); return; }
            case "seat" -> {
                if(!RoundDemo.move(p,m.slot)) {open(p,"refresh");return;}
                MusicKit.team(p); open(p,""); return;
            }
            case "join_t","join_ct" -> { RoundDemo.assign(p,m.action.equals("join_t")); MusicKit.team(p); open(p,""); return; }
            case "leave" -> { RoundDemo.withdraw(p); open(p,""); return; }
        }
        if (!p.hasPermissions(2)) return;
        var world=p.serverLevel();
        Arena a=Arena.get(world);
        if (m.slot!=a.selected) { open(p,"refresh"); return; }
        var n=a.current().copy();
        n.remove("corner");
        switch(m.action) {
            case "aiProfiles" -> {open(p,"",false,true);return;}
            case "aiSave","aiOverwrite","aiUse","aiDelete" -> {
                boolean done=RoundDemo.editProfile(p,m.action,m.value);
                open(p,done?"saved":"",false,true);
                return;
            }
            case "editSlot" -> {
                a.editSlot(Arena.parseSlot(m.value));
                open(p,"");return;
            }
            case "mode" -> {
                if(m.value.equals("casual") || m.value.equals("competitive"))
                    RoundDemo.selectMode(m.value.equals("casual"));
                open(p,"");return;
            }
            case "teamLimit" -> {
                if(m.value.matches("(t|ct):([1-9]|10)")) {
                    int value=Integer.parseInt(m.value.substring(m.value.indexOf(':')+1));
                    boolean t=m.value.startsWith("t:");
                    RoundDemo.limits(t?value:RoundDemo.limit(true),t?RoundDemo.limit(false):value);
                }
                open(p,"");return;
            }
            case "teamSize" -> {
                if(m.value.equals("5") || m.value.equals("10")) RoundDemo.teamSize(Integer.parseInt(m.value));
                open(p,"");return;
            }
            case "botName","botRandom","botPro","botReset" -> {
                open(p,RoundDemo.nameBots(p,m.action,m.value)?"saved":"");
                return;
            }
            case "swap" -> RoundDemo.swap();
            case "skill" -> Guards.cycleSkill(m.value);
            case "botSkill0","botSkill1","botSkill2","botSkill3","botRemove" -> {
                RoundDemo.editBot(m.value,m.action.equals("botRemove")?-1:m.action.charAt(8)-'0');
                open(p,"");return;
            }
            case "bot" -> {
                if(m.value.matches("[+-][0-9]{1,2}")) RoundDemo.bot(Integer.parseInt(m.value.substring(1)),m.value.startsWith("+"));
            }
            case "selectMap" -> { open(p,a.selectPlayable(m.value)?"":"refresh"); return; }
            case "prev","next" -> {
                a.editSlot(a.adjacent(m.action.equals("next")));
                open(p,""); return;
            }
            case "start","practice" -> {
                boolean empty=RoundDemo.count(true)+RoundDemo.count(false)==0;
                if(m.action.equals("practice")?!empty:RoundDemo.count(true)==0 || RoundDemo.count(false)==0) {open(p,"need");return;}
                // requestStart checks the room selection, independent of the editor slot.
                open(p,RoundDemo.startFromMenu(p));
                return;
            }
        }
        if(Set.of("swap","skill","bot").contains(m.action)) {open(p,"");return;}
        if (a.selected==0) return;
        switch(m.action) {
            case "mapPool" -> {
                if(!Set.of("ffa","both","defusal").contains(m.value) || !Arena.ffaReady(n)) return;
                n.putString("pool",m.value);
            }
            case "spawnList" -> { open(p,"",true); return; }
            case "wandFirst" -> {
                var point=Arena.wandPoint(p);
                var corner=a.corner(p);
                if(point!=null && Arrays.asList(Arena.KEYS).contains(m.value)
                        && (corner==null || corner.zone().equals(m.value)))
                    a.startCorner(p,m.value,point);
                open(p,"poll");return;
            }
            case "spawnAdd","spawnUpdate","spawnRemove","wandSpawn","wandUpdate" -> {
                var here=new SpawnPoints.Spawn(p.position(),p.getYRot(),p.getXRot());
                boolean wand=m.action.equals("wandSpawn") || m.action.equals("wandUpdate");
                if(wand) {
                    var point=Arena.wandPoint(p);
                    if(point==null) {open(p,"spawn_invalid",true);return;}
                    here=new SpawnPoints.Spawn(net.minecraft.world.phys.Vec3.atBottomCenterOf(point),p.getYRot(),0);
                }
                String operation=wand?(m.action.equals("wandUpdate")?"spawnUpdate":"spawnAdd"):m.action;
                String result=SpawnPoints.edit(world,n,operation,m.value,here);
                if(result.equals("saved")) a.store(n);
                open(p,result,true);
                return;
            }
            case "name" -> n.putString("name",net.minecraft.SharedConstants.filterText(m.value).strip());
            case "import" -> {
                if (Arrays.stream(Arena.KEYS).anyMatch(n::contains)) { open(p,"occupied"); return; }
                var zones=legacyZones(p);
                if(zones==null) { open(p,"absent"); return; }
                n.merge(zones);
            }
            case "corner" -> {
                if(!m.value.isEmpty() && !Arrays.asList(Arena.KEYS).contains(m.value)) return;
                a.startCorner(p,m.value);
                open(p,m.value.isEmpty()?"saved":"zoneWalk");return;
            }
            case "cancelCorner" -> {a.cancelCorner(p);open(p,"");return;}
            case "unbound" -> n.remove("bounds");
            case "set","finish","wandFinish","wandQuick" -> {
                if (!Arrays.asList(Arena.KEYS).contains(m.value)) return;
                var here=p.blockPosition();
                boolean bounds=m.value.equals("bounds");
                int[] q;
                if(!m.action.equals("set") && !m.action.equals("wandQuick")) {
                    if(m.action.equals("wandFinish")) {
                        here=Arena.wandPoint(p);
                        if(here==null) {open(p,"first");return;}
                    }
                    var corner=a.corner(p);
                    if(corner==null || !corner.zone().isEmpty() && !m.value.equals(corner.zone())) {
                        open(p,"first");return;
                    }
                    q=Arena.zone(corner.first(),here);
                } else {
                    if(bounds) return;
                    if(m.action.equals("wandQuick")) {
                        here=Arena.wandPoint(p);
                        if(here==null || a.corner(p)!=null) {open(p,"refresh");return;}
                    }
                    q=Arena.zone(here.offset(-3,-1,-3),here.offset(3,3,3));
                }
                if(!Arena.valid(q,bounds)) { open(p,"large"); return; }
                a.cancelCorner(p);
                n.putIntArray(m.value,q);
                if(m.value.equals("ct") || m.value.equals("t")) n.putFloat(m.value+"Yaw",p.getYRot());
            }
            default -> {return;}
        }
        a.store(n); open(p,"saved");
    }
}
