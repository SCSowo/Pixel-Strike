package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.*;
import static io.github.scsowo.pixelstrike.demo.RoomFlow.Phase.*;

/** Room 1 is the public F6 room. Additional rooms own separate seats and match state. */
public final class Rooms {
    private static final java.util.regex.Pattern INSTANCE_NAME=java.util.regex.Pattern.compile("match_[1-9][0-9]*");
    private static final RoomMode DEFAULT_MODE=DefusalMode.INSTANCE;
    private static final String RETURN="pixelstrike:room_return";
    private static long sequence;
    private final String instance=Long.toString(++sequence);
    private int preferredMap;

    public static boolean matchesInstance(int id,String instance) {
        var room=rooms.get(id);
        return room!=null && room.instance.equals(instance);
    }
    private static final Map<Integer,Rooms> rooms=new LinkedHashMap<>();
    private static final Map<UUID,Rooms> members=new HashMap<>();
    private static final Set<UUID> watching=new HashSet<>();
    private static final Set<UUID> transferring=new HashSet<>();
    private static final Rooms lobby=new Rooms(1,RoomScope.LOBBY,DEFAULT_MODE);
    static {rooms.put(1,lobby);}

    final int id;
    final RoomScope scope;
    final RoomFlow flow=new RoomFlow();
    final FfaLoadouts loadouts=new FfaLoadouts();
    private RoomMode mode;
    private int minutes=5,killLimit=30;
    private static final List<RoomMode.Preset> OPTIONS=java.util.stream.Stream.of(DEFAULT_MODE,FfaMode.INSTANCE)
            .flatMap(m->m.presets().stream()).toList();
    private boolean configure(String id) {
        RoomMode next=id.equals("ffa")?FfaMode.INSTANCE:DEFAULT_MODE;
        if(!next.configure(id)) return false;
        if(mode!=next) preferredMap=0;
        mode=next;
        return true;
    }
    static FfaRules rulesForFfa() {
        var room=current();
        return new FfaRules(room.minutes*1200,room.killLimit);
    }
    private final Set<UUID> users=new LinkedHashSet<>();
    private UUID owner;
    private ArenaCopy job;
    private CompoundTag template;
    private ServerLevel target;
    private UUID[] lineup;
    private int tLimit,ctLimit;
    private boolean casual;
    private boolean practice;
    private UUID initiator;

    private Rooms(int id,RoomScope scope,RoomMode mode) {
        this.id=id;
        this.scope=scope;
        this.mode=mode;
    }

    static ResourceKey<Level> key(int id) {
        return ResourceKey.create(Registries.DIMENSION,ResourceLocation.fromNamespaceAndPath("pixelstrike","match_"+id));
    }
    static boolean instance(ServerLevel level) {return reserved(level.dimension());}
    public static boolean reserved(ResourceKey<Level> dimension) {
        var name=dimension.location();
        return name.getNamespace().equals("pixelstrike") && INSTANCE_NAME.matcher(name.getPath()).matches();
    }
    // A lease lasts from the host confirmation until release, even while the world is empty.
    private static ServerLevel available(MinecraftServer server) {
        for(var world:server.getAllLevels()) {
            if(!instance(world) || !world.players().isEmpty()) continue;
            if(rooms.values().stream().noneMatch(room->room.target==world)) return world;
        }
        return null;
    }
    static Rooms of(ServerPlayer p) {return members.getOrDefault(p.getUUID(),lobby);}
    static Rooms current() {
        for(var r:rooms.values()) if(r.scope==RoomScope.current()) return r;
        return lobby;
    }
    public static int roomId(ServerPlayer p) {return of(p).id;}
    public static boolean together(ServerPlayer a,ServerPlayer b) {return of(a)==of(b);}
    public static boolean watching(ServerPlayer p) {return watching.contains(p.getUUID());}
    public static boolean transferring(ServerPlayer p) {return transferring.contains(p.getUUID());}

    public static final class Binding implements AutoCloseable {
        private final RoomScope previous;
        private Binding(RoomScope next) {previous=RoomScope.enter(next);}
        public void close(){RoomScope.enter(previous);}
    }
    public static Binding bind(Entity e) {
        if(e instanceof ServerPlayer p) return new Binding(of(p).scope);
        return bindLevel(e==null?null:e.level());
    }
    public static Binding bindLevel(Level level) {
        if(level instanceof ServerLevel) for(var r:rooms.values()) if(r.target==level) return new Binding(r.scope);
        return new Binding(RoomScope.LOBBY);
    }
    public static void run(ServerPlayer p,Runnable task) {
        if(p.isRemoved()) return;
        try(var binding=bind(p)){task.run();}
    }

    private static void teleport(ServerPlayer p,ServerLevel w,double x,double y,double z,float yaw,float pitch) {
        transferring.add(p.getUUID());
        try {
            p.setCamera(p);
            p.teleportTo(w,x,y,z,yaw,pitch);
            p.connection.resetPosition();
            p.fallDistance=0;
        } finally {transferring.remove(p.getUUID());}
    }

    private static CompoundTag persisted(ServerPlayer p) {
        var root=p.getPersistentData();
        if(!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG,new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }
    static void remember(ServerPlayer p) {
        var home=new CompoundTag();
        home.putDouble("x",p.getX());home.putDouble("y",p.getY());home.putDouble("z",p.getZ());
        home.putFloat("yaw",p.getYRot());home.putFloat("pitch",p.getXRot());
        persisted(p).put(RETURN,home);
    }
    static void move(ServerPlayer p,ServerLevel w,SpawnPoints.Spawn s) {
        teleport(p,w,s.pos().x,s.pos().y,s.pos().z,s.yaw(),s.pitch());
    }
    private static void home(ServerPlayer p) {
        if(!p.isAlive()) return;
        var data=persisted(p);
        var world=p.serverLevel().getServer().overworld();
        if(data.contains(RETURN)) {
            var n=data.getCompound(RETURN);
            teleport(p,world,n.getDouble("x"),n.getDouble("y"),n.getDouble("z"),n.getFloat("yaw"),n.getFloat("pitch"));
            if(p.serverLevel()==world) {
                if(homeMode(p,n)) data.remove(RETURN);
                if(watching.remove(p.getUUID()) && !of(p).users.contains(p.getUUID())) members.remove(p.getUUID());
            }
        } else if(instance(p.serverLevel())) {
            var pos=world.getSharedSpawnPos();
            teleport(p,world,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,0,0);
        }
        if(p.serverLevel()==world) RoundLoot.returnOverflow(p);
    }

    private static boolean homeMode(ServerPlayer p,CompoundTag data) {
        if(!data.contains("viewerMode")) return true;
        var mode=net.minecraft.world.level.GameType.byId(data.getInt("viewerMode"));
        return p.gameMode.getGameModeForPlayer()==mode || p.setGameMode(mode);
    }

    private boolean watch(ServerPlayer p,Rooms dest) {
        if(dest==null || dest.target==null || dest.flow.phase()!=PLAYING || dest.practice
                || p.serverLevel()!=p.serverLevel().getServer().overworld() || p.isPassenger()
                || !"-".equals(RoundDemo.team(p)) || RoundDemo.participant(p)
                || this!=dest && this!=lobby || persisted(p).contains(RETURN)) return false;
        try(var binding=new Binding(dest.scope)) {
            if(!RoundDemo.running() || RoundDemo.state().spawns.isEmpty()) return false;
            var spawn=RoundDemo.state().spawns.values().iterator().next();
            remember(p);
            persisted(p).getCompound(RETURN).putInt("viewerMode",p.gameMode.getGameModeForPlayer().getId());
            if(!p.isSpectator() && !p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR)) {
                persisted(p).remove(RETURN);
                return false;
            }
            watching.add(p.getUUID());
            members.put(p.getUUID(),dest);
            move(p,dest.target,spawn);
            if(p.serverLevel()!=dest.target) {home(p);return false;}
            return true;
        }
    }

    /** Called before vanilla inventory restoration on login and respawn. */
    public static void recover(ServerPlayer p) {
        var room=of(p);
        var spawn=RoundDemo.state().spawns.get(p.getUUID());
        if(room.target!=null && RoundDemo.running() && spawn!=null && persisted(p).contains(RETURN)) {
            if(p.serverLevel()!=room.target) move(p,room.target,spawn);
        } else home(p);
    }

    private RoomFlow.Roster roster(MinecraftServer server) {
        Map<Integer,UUID> seats=new HashMap<>();
        Set<UUID> humans=new HashSet<>();
        for(int i=0;i<RoundDemo.teamSize()*2;i++) {
            var uid=RoundDemo.seat(i);
            if(uid==null) continue;
            seats.put(i,uid);
            if(Guards.isBot(uid)) continue;
            var player=server.getPlayerList().getPlayer(uid);
            if(player==null || !player.isAlive() || player.isPassenger() || persisted(player).contains(RETURN) || player.serverLevel()!=server.overworld() || of(player)!=this)
                return new RoomFlow.Roster(Map.of(),Set.of(),rules(Map.of()));
            humans.add(uid);
        }
        return new RoomFlow.Roster(seats,humans,rules(seats));
    }
    private RoomFlow.Rules rules(Map<Integer,UUID> seats) {
        var options=new HashSet<>(DEFAULT_MODE.options(seats));
        options.addAll(FfaMode.INSTANCE.options(seats));
        return new RoomFlow.Rules(mode.id(),mode.currentPreset(),RoundDemo.limit(true),RoundDemo.limit(false),options);
    }

    private void tell(MinecraftServer server,String text) {
        for(var id:flow.players()) {
            var p=server.getPlayerList().getPlayer(id);
            if(p!=null) p.sendSystemMessage(Component.literal(text));
        }
    }
    private void abort(MinecraftServer server,String why) {
        tell(server,"#"+id+" × "+why);
        if(initiator!=null && practice) {
            var p=server.getPlayerList().getPlayer(initiator);
            if(p!=null) p.sendSystemMessage(Component.literal(why));
        }
        release();
    }
    private void release() {
        job=null;template=null;target=null;lineup=null;practice=false;initiator=null;
        flow.reset();
    }

    private boolean prepare(MinecraftServer server,int slot,UUID player,boolean solo,RoomMode requested) {
        var map=Arena.get(server.overworld()).slots.getCompound(Integer.toString(slot));
        var world=available(server);
        if(world==null || !world.players().isEmpty() || !Arena.ffaReady(map) || !requested.acceptsMap(map)
                || requested.busy() || ExplosionEngine.isBreaking() || BlockSnapshot.size()!=0) return false;
        target=world;
        initiator=player;
        practice=solo;
        template=map.copy();
        job=new ArenaCopy(server.overworld(),world,map.getIntArray("bounds"));
        var dest=Arena.get(world);
        dest.slots.put(Integer.toString(slot),template.copy());
        dest.editSlot(slot);
        dest.setDirty();
        return true;
    }

    static String requestStart(ServerPlayer p) {
        var room=of(p);
        if(p.serverLevel()!=p.serverLevel().getServer().overworld() || room.target!=null || RoundDemo.running()) return "failed";
        if(!RoundDemo.state().teams.isEmpty()) return "need";
        if(!p.hasPermissions(2) || p.isPassenger()) return "failed";
        var maps=Arena.get(p.serverLevel());
        int slot=room.preferredMap>0?room.displayMap(maps):maps.selected;
        if(room.preferredMap>0 && slot==0) return "missing";
        // Slot zero is the explicit in-place developer sandbox only.
        if(slot==0) return room==lobby?DEFAULT_MODE.launch(p,p.serverLevel()):"missing";
        return room.prepare(p.serverLevel().getServer(),slot,p.getUUID(),true,DEFAULT_MODE)?"close":"missing";
    }
    boolean ready(ServerPlayer p,boolean value) {
        if(practice || RoundDemo.running()) return false;
        sync(p.serverLevel().getServer());

        boolean changed=flow.setReady(p.getUUID(),value);
        if(changed && !value && target!=null) release();
        return changed;
    }
    private void sync(MinecraftServer server) {
        var current=roster(server);
        if(this==lobby && (owner==null || !current.humans().contains(owner)))
            owner=RoundDemo.state().teams.keySet().stream().filter(current.humans()::contains).findFirst().orElse(null);
        flow.sync(current);
        // The launch roster is deliberately empty if *any* seat is temporarily invalid
        // (e.g. a passenger). Loadouts have the lifetime of a seat, not a ready check.
        var seated=new HashSet<UUID>();
        for(int i=0;i<RoundDemo.teamSize()*2;i++) {
            var id=RoundDemo.seat(i);
            if(id!=null) seated.add(id);
        }
        loadouts.retain(seated);
    }

    private boolean hostCanStart(ServerPlayer p) {
        return p.getUUID().equals(owner) && p.isAlive() && !practice && target==null
                && p.serverLevel()==p.serverLevel().getServer().overworld()
                && flow.phase()==SELECTING && !RoundDemo.running();
    }

    private boolean start(ServerPlayer p,int slot,String preset) {
        if(practice || RoundDemo.running() || flow.locked()) return false;
        var server=p.serverLevel().getServer();
        sync(server);
        if(!hostCanStart(p) || slot<1 || !flow.allowed(preset)) return false;
        if(!prepare(server,slot,flow.players().iterator().next(),false,
                "ffa".equals(preset)?FfaMode.INSTANCE:DEFAULT_MODE)) return false;
        return flow.begin(slot,preset);
    }

    public static boolean locked() {var r=current();return r.practice || r.flow.locked();}

    private void advance(MinecraftServer server) {
        if(RoundDemo.running()) return;
        int now=server.getTickCount();
        if(!practice) {
            if(RoundDemo.state().teams.isEmpty() && flow.phase()==WAITING && flow.players().isEmpty() && target==null) return;
            sync(server);
            if(!flow.locked() && target!=null) {release();return;}
            flow.tick(now);
        }
        if(target==null) return;
        var p=server.getPlayerList().getPlayer(initiator);
        if(p==null || !p.isAlive() || p.serverLevel()!=server.overworld()) {abort(server,"cancelled");return;}
        if(job!=null) {
            if(!job.step(System.nanoTime()+2_000_000L)) return;
            job=null;
            if(!practice) {flow.copied(now);tell(server,"#"+id+"  5s");return;}
        }
        if(!practice && flow.phase()!=PLAYING) return;
        if(p.isPassenger() || persisted(p).contains(RETURN)) {abort(server,"cancelled");return;}
        if(!target.players().isEmpty()) {abort(server,"occupied");return;}
        if(!template.equals(Arena.get(server.overworld()).slots.getCompound(Integer.toString(Arena.get(target).selected)))) {
            abort(server,"map changed");return;
        }
        // Commit the preset after the last roster check. Resizing before then would revoke readiness.
        if(!practice && !configure(flow.preset())) {abort(server,"need");return;}
        lineup=RoundDemo.state().seats.clone();
        tLimit=RoundDemo.limit(true);ctLimit=RoundDemo.limit(false);casual=RoundDemo.casual();
        var result=(practice?DEFAULT_MODE:mode).launch(p,target);
        if(!result.equals("close")) {abort(server,result);return;}
        for(var uid:flow.players()) {
            var member=server.getPlayerList().getPlayer(uid);
            if(member!=null) {
                var n=new CompoundTag();
                n.putString("msg","close");
                ArenaPackets.send(member,new ArenaPackets.Menu(n));
            }
        }
    }

    static void finished(ServerLevel world) {
        var r=current();
        if(world==null || r.target!=world) return;
        var server=world.getServer();
        for(var p:List.copyOf(world.players())) home(p);
        var debris=new ArrayList<Entity>();
        for(var e:world.getAllEntities()) {
            if(e instanceof net.minecraft.world.entity.projectile.Projectile
                    || e instanceof net.minecraft.world.entity.item.ItemEntity
                    || e instanceof net.minecraft.world.entity.ExperienceOrb) debris.add(e);
        }
        debris.forEach(Entity::discard);
        if(r.lineup!=null) {
            var s=RoundDemo.state();
            s.seats=r.lineup;s.tLimit=r.tLimit;s.ctLimit=r.ctLimit;s.casualMode=r.casual;
            for(int i=0;i<s.seats.length;i++) {
                var uid=s.seats[i];
                if(uid==null) continue;
                if(!Guards.isBot(uid) && server.getPlayerList().getPlayer(uid)==null) {
                    s.seats[i]=null;
                    r.remove(uid);
                } else s.teams.put(uid,MatchSeats.attacker(i));
            }
        }
        r.release();
    }

    private void remove(UUID uid) {
        loadouts.remove(uid);
        users.remove(uid);
        members.remove(uid,this);
        if(uid.equals(owner)) owner=users.stream().findFirst().orElse(null);
    }
    public static void logout(ServerPlayer p) {
        var r=of(p);
        watching.remove(p.getUUID());
        if(!RoundDemo.running() || !RoundDemo.state().spawns.containsKey(p.getUUID())) r.remove(p.getUUID());
    }
    public static void tick(MinecraftServer server) {
        for(var r:List.copyOf(rooms.values())) try(var binding=new Binding(r.scope)) {
            if(r!=lobby && r.users.isEmpty() && !RoundDemo.running()) {
                r.release();rooms.remove(r.id);
                continue;
            }
            if(!RoundDemo.running()) {
                try {r.advance(server);}
                catch(RuntimeException e) {
                    PixelStrike.LOGGER.error("Room {} launch failed",r.id,e);
                    if(RoundDemo.state().level!=null) RoundDemo.stop();
                    r.abort(server,"failed");
                }
            }
            r.mode.tick(server);
        }
    }
    public static void shutdown() {
        for(var r:List.copyOf(rooms.values())) try(var binding=new Binding(r.scope)) {
            if(RoundDemo.running()) RoundDemo.stop();
            r.mode.clear();
            r.release();
        }
    }
    public static void reset() {
        members.clear();watching.clear();transferring.clear();rooms.clear();rooms.put(1,lobby);
        lobby.preferredMap=0;
        lobby.owner=null;
        lobby.mode=DEFAULT_MODE; lobby.minutes=5; lobby.killLimit=30;
        lobby.users.clear();lobby.release();lobby.scope.clear();
        lobby.loadouts.clear();
        RoomScope.enter(lobby.scope);
    }

    private String phase() {
        return RoundDemo.running()?PLAYING.name():practice?COPYING.name():flow.phase().name();
    }
    private boolean canEquip(ServerPlayer p) {
        return !RoundDemo.running() && !practice && !flow.locked() && flow.players().contains(p.getUUID())
                && p.isAlive() && p.serverLevel()==p.serverLevel().getServer().overworld();
    }
    public static void ffaKit(ServerPlayer p,int roomId,String request) {
        var room=current();
        if(room!=of(p) || room.id!=roomId || RoundDemo.running() || locked()) return;
        room.sync(p.serverLevel().getServer());
        if(!room.canEquip(p)) return;
        int split=request.indexOf(':');
        if(split<1 || split==request.length()-1) return;
        var data=room.loadouts.request(p,request.substring(0,split),request.substring(split+1));
        if(data==null) return;
        data.putInt("roomId",roomId);
        data.putString("msg","ffaKit");
        ArenaPackets.send(p,new ArenaPackets.Menu(data));
    }

    private int displayMap(Arena maps) {
        if(flow.selected()>0) return flow.selected();
        return preferredMap>0 && mode.acceptsMap(maps.slots.getCompound(Integer.toString(preferredMap)))?preferredMap:0;
    }

    public static void describe(ServerPlayer p,CompoundTag n,Arena maps) {
        var r=of(p);
        var f=r.flow;
        if(!RoundDemo.running() && !r.practice) r.sync(p.serverLevel().getServer());
        n.putInt("roomId",r.id);
        n.putString("modeId",r.mode.id());
        n.putBoolean("watching",watching(p));
        n.putBoolean("participant",RoundDemo.participant(p));
        n.putBoolean("roomActions",true);
        if(r.canEquip(p)) {
            n.putBoolean("ffaKit",true);
            n.putBoolean("ffaEquipped",r.loadouts.equipped(p.getUUID()));
        }
        var directory=new net.minecraft.nbt.ListTag();
        for(var other:rooms.values()) try(var binding=new Binding(other.scope)) {
            if(other==lobby && !RoundDemo.running() && !other.practice
                    && RoundDemo.state().teams.isEmpty()) continue;
            var row=new CompoundTag();
            row.putInt("id",other.id);
            row.putString("instance",other.instance);
            row.putString("modeId",other.mode.id());
            row.putString("phase",other.phase());
            row.putBoolean("full",other.users.size()>=other.mode.capacity());
            row.putBoolean("practice",other.practice);
            if(other.owner!=null) {
                var host=p.serverLevel().getServer().getPlayerList().getPlayer(other.owner);
                if(host!=null) row.putString("ownerName",host.getGameProfile().getName());
            }
            row.putInt("count",RoundDemo.count(true)+RoundDemo.count(false));
            String selected=other.flow.preset();
            row.putString("preset",selected==null?other.mode.currentPreset():selected);
            row.putBoolean("casual","casual".equals(row.getString("preset")));
            int capacity=RoundDemo.limit(true)+RoundDemo.limit(false);
            if(selected!=null) for(var preset:OPTIONS)
                if(preset.id().equals(selected)) capacity=preset.t()+preset.ct();
            row.putInt("capacity",capacity);
            int slot=other.displayMap(maps);
            row.putInt("map",slot);
            if(slot>0) row.putString("mapName",maps.slots.getCompound(Integer.toString(slot)).getString("name"));
            directory.add(row);
        }
        n.put("rooms",directory);
        n.putBoolean("roomOwner",p.getUUID().equals(r.owner));
        n.putString("roomPhase",r.phase());
        n.putBoolean("ready",f.ready(p.getUUID()));
        for(int i=0;i<RoundDemo.teamSize()*2;i++) {
            var uid=RoundDemo.seat(i);
            if(uid!=null) n.putBoolean("ready"+i,Guards.isBot(uid)||f.ready(uid));
        }
        n.putBoolean("canStart",r.hostCanStart(p));
        if(r.owner!=null) n.putUUID("ownerId",r.owner);
        n.putInt("matchMap",r.displayMap(maps));
        String preset=f.preset()==null?r.mode.currentPreset():f.preset();
        n.putString("preset",preset);
        n.putInt("ffaMinutes",r.minutes);
        n.putInt("ffaLimit",r.killLimit);
        n.putBoolean("casual","casual".equals(preset)); // Legacy menu field.
        // The host can still change the preset. Validate the selected mode again before copying.
        java.util.function.Predicate<CompoundTag> anyPool=map->Arena.allowsFfa(map) || Arena.allowsDefusal(map);
        n.put("maps",maps.playable(n.getBoolean("canStart")?anyPool:r.mode::acceptsMap));
        if(p.hasPermissions(2)) n.put("ffaMaps",maps.playable(anyPool));
        if(n.getBoolean("canStart")) {
            var options=new net.minecraft.nbt.ListTag();
            for(var option:OPTIONS) {
                var row=new CompoundTag();
                row.putString("id",option.id());
                row.putInt("t",option.t());
                row.putInt("ct",option.ct());
                row.putBoolean("enabled",f.allowed(option.id()));
                options.add(row);
            }
            n.put("presets",options);
        }
    }

    private boolean switchRoom(ServerPlayer p,Rooms dest) {
        if(dest==null || dest==this || p.serverLevel()!=p.serverLevel().getServer().overworld()
                || (RoundDemo.running() || locked()) && (this!=lobby || !"-".equals(RoundDemo.team(p)) || RoundDemo.participant(p))
                || dest.practice || dest.flow.locked()
                || dest.target!=null || dest.users.size()>=dest.mode.capacity()) return false;
        try(var binding=new Binding(dest.scope)) {if(RoundDemo.running()) return false;}
        detach(p);
        if(dest!=lobby) {
            members.put(p.getUUID(),dest);
            dest.users.add(p.getUUID());
            if(dest.owner==null) dest.owner=p.getUUID();
        }
        return true;
    }

    private void detach(ServerPlayer p) {
        RoundDemo.withdraw(p);
        MatchMovement.disconnect(p);
        remove(p.getUUID());
    }

    public static boolean action(ServerPlayer p,String action,int value) {
        if(p.isRemoved() || !p.isAlive()) return false;
        if(watching(p) && !Set.of("list","leave","stop").contains(action)) return false;
        var r=of(p);
        try(var binding=new Binding(r.scope)) {
            switch(action) {
                case "list" -> {
                    for(var room:rooms.values()) try(var other=new Binding(room.scope)) {
                        p.sendSystemMessage(Component.literal("#"+room.id+"  "+room.phase()+"  T "+
                                RoundDemo.count(true)+" / CT "+RoundDemo.count(false)));
                    }
                    return true;
                }
                case "watch" -> {return r.watch(p,rooms.get(value));}
                case "create" -> {
                    int i=2;
                    while(rooms.containsKey(i)) if(++i<2) return false;
                    var dest=new Rooms(i,new RoomScope(),DEFAULT_MODE);
                    if(!r.switchRoom(p,dest)) return false;
                    rooms.put(i,dest);
                    return true;
                }
                case "join" -> {return r.switchRoom(p,rooms.get(value));}
                case "leave" -> {
                    if(watching(p)) {
                        RoundDemo.endBroadcast(p);
                        home(p);
                        return !watching(p);
                    }
                    if(locked() || RoundDemo.running()) return false;
                    if(r==lobby) RoundDemo.withdraw(p);
                    else {
                        // Leaving restores the default, unseated membership even when #1 is playing.
                        if(p.serverLevel()!=p.serverLevel().getServer().overworld()) return false;
                        r.detach(p);
                    }
                    return true;
                }
                case "ready","unready" -> {return r.ready(p,action.equals("ready"));}
                case "start" -> {return r.start(p,value,r.mode.currentPreset());}
                case "stop" -> {
                    if(!p.hasPermissions(2)) return false;
                    var dest=rooms.get(value);
                    if(dest==null) return false;
                    try(var other=new Binding(dest.scope)) {
                        if(RoundDemo.running()) RoundDemo.stop();
                        else dest.release();
                    }
                    return true;
                }
            }
            if(action.startsWith("start:ffa:")) {
                var parts=action.split(":",-1);
                if(parts.length!=4) return false;
                try {
                    int minutes=Integer.parseInt(parts[2]),kills=Integer.parseInt(parts[3]);
                    if(minutes<1 || minutes>30 || kills<1 || kills>200 || !r.start(p,value,"ffa")) return false;
                    r.minutes=minutes;
                    r.killLimit=kills;
                    return true;
                } catch(NumberFormatException ex) {return false;}
            }
            if(action.startsWith("start:")) return r.start(p,value,action.substring(6));
            if(locked() || RoundDemo.running() || p.serverLevel()!=p.serverLevel().getServer().overworld()) return false;
            if(action.equals("t") || action.equals("ct")) return RoundDemo.assign(p,action.equals("t"))==1;
            r.sync(p.serverLevel().getServer());
            if(!p.getUUID().equals(r.owner) && !p.hasPermissions(2)) return false;
            if(action.equals("roomMap")) {
                if(value<=0 || !r.mode.acceptsMap(Arena.get(p.serverLevel()).slots.getCompound(Integer.toString(value)))) return false;
                r.preferredMap=value;
                return true;
            }
            if(action.equals("ffaLimits")) {
                int time=value/1000,limit=value%1000;
                if(time<1 || time>30 || limit<1 || limit>200 || !r.configure("ffa")) return false;
                r.minutes=time;
                r.killLimit=limit;
            } else if(OPTIONS.stream().anyMatch(option->option.id().equals(action))) {
                if(!r.configure(action)) return false;
            } else if(action.equals("bot") || action.equals("remove")) {
                int slot=value-1;
                if(!MatchSeats.allowed(slot,RoundDemo.limit(true),RoundDemo.limit(false))) return false;
                var uid=RoundDemo.seat(slot);
                boolean add=action.equals("bot");
                if(add?uid!=null:uid==null || !Guards.isBot(uid)) return false;
                RoundDemo.bot(slot,add);
            } else return false;
            r.flow.reset();
            return true;
        }
    }

    public static List<String> presets() {
        return OPTIONS.stream().map(RoomMode.Preset::id).toList();
    }

    public static int command(ServerPlayer p,String action,int value) {
        boolean ok=action(p,action,value);
        var r=of(p);
        p.sendSystemMessage(Component.literal("#"+r.id+"  "+action+"  "+(ok?"✓":"×")+"  "+r.flow.phase()));
        return ok?1:0;
    }
}
