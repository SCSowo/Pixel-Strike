package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.SpawnPoints.Spawn;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import io.github.scsowo.pixelstrike.demo.KitScore.Cue;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import io.github.scsowo.pixelstrike.demo.RoundHighlights.Tier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.github.scsowo.pixelstrike.network.MatchBoard;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.network.chat.Component;
import io.github.scsowo.pixelstrike.network.ObjectivePackets.*;
import static io.github.scsowo.pixelstrike.demo.RoundClock.Phase.*;
import static io.github.scsowo.pixelstrike.demo.RoundClock.Outcome.*;

/** Opt-in test arena. Only explicitly enrolled players are reset and teleported. */
public final class RoundDemo {
    static final class State {
        CompoundTag spawnPoints=new CompoundTag();
        SpawnPoints available=SpawnPoints.EMPTY;
        final Map<UUID, Boolean> teams = new LinkedHashMap<>();
        final Map<UUID, Spawn> spawns = new LinkedHashMap<>();
        final Map<UUID,Spawn> afterHalf = new LinkedHashMap<>();
        final Set<UUID> out = new HashSet<>();
        RoundClock clock = new RoundClock();
        final SurrenderVote teamA=new SurrenderVote(),teamB=new SurrenderVote();
        ServerLevel level;
        boolean solo, restored, restoring;
        CompoundTag arena=new CompoundTag();
        final Map<UUID,Vec3> previous=new HashMap<>();
        UUID[] seats=new UUID[MatchSeats.PAGE];
        int tLimit=MatchSeats.COMPETITIVE,ctLimit=MatchSeats.COMPETITIVE;
        Boolean casualMode;
        final Map<UUID,String> names = new HashMap<>();
        final Map<UUID,Integer> kills = new LinkedHashMap<>();
        UUID planterId, defuserId;
        final Map<UUID,Integer> carrierKills=new LinkedHashMap<>();
        boolean cleanPlant, clutchDefuse;
        int defuseTicks;
        FfaMatch ffa;
        MatchStats stats=new MatchStats();
        RoundFacts events=new RoundFacts();
        AceEasterEgg aceEgg=new AceEasterEgg();
        boolean changed;
        Soundtrack anthem;
        final Map<Soundtrack,Integer> anthemCounts=new EnumMap<>(Soundtrack.class);
        MatchPause pause=new MatchPause();
        final Map<UUID,GameType> playModes=new HashMap<>();
        final Map<UUID,UUID> watching=new HashMap<>();
        final Map<UUID,Integer> steps=new HashMap<>();
        final Set<UUID> viewers=new HashSet<>();
        final Map<net.minecraft.server.network.ServerGamePacketListenerImpl,HudSnapshot> broadcasts=new WeakHashMap<>();
        final Map<UUID,Vec3> halfPositions=new HashMap<>();
        ServerBossEvent bar;
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    public static String team(ServerPlayer p) {
        Boolean t=state().teams.get(p.getUUID());
        return t==null ? "-" : t ? "T" : "CT";
    }
    public static int count(boolean t) { return (int)state().teams.values().stream().filter(v->v==t).count(); }
    public static int limit(boolean t) {return t?state().tLimit:state().ctLimit;}
    public static int teamSize() {return state().seats.length/2;}
    // Before an explicit selection, keep the legacy capacity-based room label.
    public static boolean casual() {return state().casualMode!=null?state().casualMode:teamSize()==MatchSeats.CASUAL;}
    public static void selectMode(boolean casual) {if(!running()) state().casualMode=casual;}
    public static boolean teamSize(int size) {
        return limits(size,size);
    }
    public static boolean limits(int t,int ct) {
        var roomState=state();
        if(running()) return false;
        var next=MatchSeats.resize(roomState.seats,t,ct);
        if(next==null) return false;
        roomState.seats=next;
        roomState.tLimit=t;
        roomState.ctLimit=ct;
        return true;
    }
    public static UUID seat(int i) {
        return state().seats[i];
    }
    public static void withdraw(ServerPlayer p) {
        var roomState=state();
        if(running()) return;
        roomState.teams.remove(p.getUUID());
        for(int i=0;i<roomState.seats.length;i++) if(p.getUUID().equals(roomState.seats[i])) roomState.seats[i]=null;
    }
    public static boolean move(ServerPlayer p,int i) {
        var roomState=state();
        if(running() || !MatchSeats.allowed(i,roomState.tLimit,roomState.ctLimit) || roomState.seats[i]!=null) return false;
        withdraw(p);
        roomState.seats[i]=p.getUUID();
        roomState.teams.put(roomState.seats[i],MatchSeats.attacker(i));
        return true;
    }
    public static void bot(int i,boolean add) {
        var roomState=state();
        if(running() || !MatchSeats.allowed(i,roomState.tLimit,roomState.ctLimit)) return;
        if(add && roomState.seats[i]==null) {
            roomState.seats[i]=UUID.randomUUID();
            Guards.state().roster.add(roomState.seats[i]);
            roomState.teams.put(roomState.seats[i],MatchSeats.attacker(i));
        } else if(!add && Guards.state().ids.remove(roomState.seats[i])) {
            roomState.teams.remove(roomState.seats[i]);
            roomState.seats[i]=null;
        } else return;
        Guards.state().roster.balanceStyles(roomState.teams,MatchSeats.attacker(i));
    }
    public static void editBot(String key,int level) {
        if(running()) return;
        if(level!=-1) {Guards.state().roster.setSkill(key,level);return;}
        UUID id=Guards.state().roster.find(key);
        if(id!=null) for(int i=0;i<state().seats.length;i++) if(id.equals(state().seats[i])) {
            bot(i,false);
            return;
        }
    }
    public static boolean nameBots(ServerPlayer op,String action,String value) {
        if(running() || !op.hasPermissions(2) || value.length()<32) return false;
        String key=value.substring(0,32),name=value.substring(32);
        if(action.equals("botName")) return Guards.state().roster.rename(key,name);
        var lineup=action.equals("botPro")?BotRoster.lineups(
                io.github.scsowo.pixelstrike.Config.BOT_PRO_TEAMS.get()).get(name):null;
        var players=new ArrayList<String>();
        for(var id:state().seats) if(id!=null && !Guards.isBot(id)) {
            var p=op.getServer().getPlayerList().getPlayer(id);
            if(p!=null) players.add(p.getGameProfile().getName());
        }
        return Guards.state().roster.assign(state().seats,key,action,lineup,players);
    }
    public static boolean editProfile(ServerPlayer op,String action,String value) {
        if(running() || !op.hasPermissions(2)) return false;
        String[] parts=value.split(":",3);
        if(parts.length!=3 || !(parts[0].equals("t") || parts[0].equals("ct"))) return false;
        int revision;
        try {revision=Integer.parseInt(parts[1]);}
        catch(NumberFormatException invalid) {return false;}
        return BotProfiles.get(op.serverLevel()).edit(action,parts[2],revision,parts[0].equals("t"),Guards.state().roster,state().seats);
    }
    public static void swap() {
        if(!running()) switchTeams();
    }
    private static void switchTeams() {
        var roomState=state();
        MatchSeats.swap(roomState.seats);
        int previous=roomState.tLimit;roomState.tLimit=roomState.ctLimit;roomState.ctLimit=previous;
        roomState.teams.replaceAll((id,t)->!t);
    }
    static boolean arenaGlass(ServerLevel world,BlockPos pos) {
        return running() && world==state().level && (!state().arena.contains("bounds")
                || Arena.inside(state().arena.getIntArray("bounds"),pos,true));
    }
    public static boolean protectedAt(ServerPlayer p,BlockPos pos) {
        return participant(p) || state().arena.contains("bounds") && arenaGlass(p.serverLevel(),pos);
    }
    public static boolean atSite(BlockPos pos) {
        return !running() || state().arena.isEmpty() || Arena.inside(state().arena.getIntArray("a"),pos,false)
                || Arena.inside(state().arena.getIntArray("b"),pos,false);
    }

    static void attempt(ServerPlayer p) {
        if (running() && inPlay(p)) state().events.defuseAttempt(p.getUUID());
    }
    public static void jump(ServerPlayer p) {
        BehaviorLog.event(p,"jump","");
        if (running() && inPlay(p)) state().events.jump(p.getUUID());
    }
    public static void fall(ServerPlayer p,float amount) {
        if (running() && inPlay(p)) state().events.fall(p.getUUID(),amount);
    }
    private static void music(Cue cue) {
        for(var p:state().level.players()) if(enrolled(p)) MusicKit.play(p,cue);
    }
    public static boolean paused() { return state().pause.active(); }

    private static boolean voter(ServerPlayer p) {
        if(ffa()) return false;
        var roomState=state();
        // The dead use spectator mode too. Membership, not game mode, decides who can vote.
        return !roomState.solo && !roomState.clock.finished() && participant(p) && roomState.teams.containsKey(p.getUUID())
                && !roomState.pause.absent(p.getUUID()) && !Guards.isBot(p.getUUID())
                && !(p instanceof net.minecraftforge.common.util.FakePlayer);
    }
    private static SurrenderVote ballot(boolean attack) {
        return attack!=state().clock.switched()?state().teamA:state().teamB;
    }
    private static Set<UUID> voters(boolean attack) {
        var ids=new HashSet<UUID>();
        for(var p:state().level.players()) if(voter(p) && attacker(p)==attack) ids.add(p.getUUID());
        return ids;
    }
    public static void describeSurrender(ServerPlayer p,CompoundTag menu) {
        if(!voter(p)) return;
        var vote=ballot(attacker(p));
        var view=vote.view(p.getUUID(),state().level.getGameTime());
        menu.putInt("surrenderId",vote.revision());
        menu.putInt("surrenderNeed",view==null?SurrenderVote.required(voters(attacker(p)).size()):view.need());
        if(view!=null) {
            menu.putInt("surrenderTime",ObjectiveTime.seconds(view.ticks()));
            menu.putInt("surrenderYes",view.yes());
            menu.putBoolean("surrenderVoted",view.voted());
        }
    }

    private static void surrenderHud(ServerPlayer p,CompoundTag tag) {
        if(!(state().teamA.active() || state().teamB.active()) || !voter(p)) return;
        var view=ballot(attacker(p)).view(p.getUUID(),state().level.getGameTime());
        if(view==null) return;
        var hud=new CompoundTag();
        hud.putInt("id",view.id());
        hud.putInt("yes",view.yes());
        hud.putInt("need",view.need());
        hud.putInt("total",view.total());
        hud.putInt("ticks",view.ticks());
        hud.putInt("duration",SurrenderVote.DURATION);
        hud.putBoolean("mine",view.mine());
        hud.putBoolean("voted",view.voted());
        tag.put("surrender",hud);
    }

    public static void surrender(ServerPlayer p,int revision,String action) {
        if(!voter(p)) return;
        boolean attack=attacker(p);
        var vote=ballot(attack);
        var online=voters(attack);
        long now=state().level.getGameTime();
        if(!vote.cast(p.getUUID(),online,now,revision,action)) return;
        if(vote.update(online,now)) finishSurrender(attack);
        else state().changed=true;
    }

    // Disconnects, reconnects and votes mark the next Store sync dirty. Check the
    // deadline even between regular HUD snapshots so an expired ballot disappears immediately.
    private static boolean updateSurrender(SurrenderVote vote,boolean attack,long now) {
        if(!vote.active() || (!state().changed && now%10!=0 && vote.remaining(now)>0)) return false;
        if(vote.update(voters(attack),now)) return true;
        if(!vote.active()) state().changed=true;
        return false;
    }

    private static void finishSurrender(boolean attack) {
        var roomState=state();
        if(!roomState.clock.surrender(attack)) return;
        roomState.teamA.clear();
        roomState.teamB.clear();
        roomState.pause=new MatchPause();
        roomState.anthem=null;
        roomState.aceEgg.take();
        DemoC4.cancel();
        RoundUtility.clear(roomState.level);
        ObjectiveAction.clear();
        RoundLoot.consume();
        BehaviorLog.result(roomState.clock,roomState.level);
        var detail=Component.literal((attack?"T":"CT")+"  ").append(Component.translatable("pixelstrike.menu.surrender"));
        var close=new CompoundTag();
        close.putString("msg","close");
        for(var p:roomState.level.players()) {
            if(enrolled(p)) {
                p.stopUsingItem();
                ArenaPackets.send(p,new ArenaPackets.Menu(close));
                boolean won=roomState.clock.won(false,attacker(p));
                new Notice(ui(won?"match_win":"match_loss"),won?detail:ui("surrender_loss"),RoundClock.END,won?Kind.WIN:Kind.LOSS,
                        attacker(p)?Team.T:Team.CT,null).send(p);
                MusicKit.play(p,won?Cue.WIN:Cue.LOSS);
            } else if(watchingArena(p)) {
                new Notice(ui(attack?"ct_win":"t_win"),detail,RoundClock.END,Kind.WIN,attack?Team.CT:Team.T,null).send(p);
            }
        }
        // Use the regular final board, archive and restore path without awarding an extra round or MVP.
        roomState.changed=true;
        Shop.syncAll(roomState.level);
        syncBoard();
    }

    // The death camera returns to the in-match mode. The lobby mode must also survive offline stops.
    private static final String ORIGINAL_MODE="pixelstrike:original_game_mode";
    private static final String FFA_HEALTH="pixelstrike:ffa_health";
    private static boolean enterMatchMode(ServerPlayer player,boolean deathmatch) {
        var original=player.gameMode.getGameModeForPlayer();
        var mode=state().solo && original!=GameType.SPECTATOR?original:GameType.ADVENTURE;
        if(original!=mode) {
            player.setCamera(player);
            if(!player.setGameMode(mode)) return false;
        }
        // A deathmatch can stop while a player is waiting in spectator mode,
        // even if their original mode was already adventure.
        if(original!=mode || deathmatch) {
            var root=player.getPersistentData();
            var saved=root.getCompound(Player.PERSISTED_NBT_TAG);
            saved.putInt(ORIGINAL_MODE,original.getId());
            if(deathmatch) saved.putBoolean(FFA_HEALTH,true);
            root.put(Player.PERSISTED_NBT_TAG,saved);
        }
        state().playModes.put(player.getUUID(),mode);
        return true;
    }
    private static void restoreMode(ServerPlayer player) {
        FfaEffects.restore(player);
        var saved=player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        // An offline participant can miss stop(). Restore once on the first
        // return to the lobby, never when resuming the same match.
        if(saved.getBoolean(FFA_HEALTH) && player.isAlive()) {
            player.setHealth(player.getMaxHealth());
            saved.remove(FFA_HEALTH);
        }
        if(!saved.contains(ORIGINAL_MODE)) return;
        var original=GameType.byId(saved.getInt(ORIGINAL_MODE));
        if(player.gameMode.getGameModeForPlayer()==original || player.setGameMode(original))
            saved.remove(ORIGINAL_MODE);
    }
    public static boolean blockManualSpectator(ServerPlayer p) {
        return participant(p) && !state().out.contains(p.getUUID());
    }
    private static final String MODE="pixelstrike:watch_mode";
    // Watch packet: -1 auto-respawn, -2 release, 0 no surviving teammate.
    public static void deathView(ServerPlayer p) {
        if(participant(p)) ArenaPackets.send(p,new ArenaPackets.Watch(-1));
    }
    public static void cycle(ServerPlayer p,int direction) {
        if(!ffa() && participant(p) && state().out.contains(p.getUUID()) && p.isSpectator())
            state().steps.put(p.getUUID(),Integer.signum(direction));
    }
    public static void exitWatch(ServerPlayer p) {
        var roomState=state();
        var id=p.getUUID();
        roomState.watching.remove(id);
        Director.resetViewer(id);
        roomState.steps.remove(id);
        var data=p.getPersistentData();
        if(!data.contains(MODE)) return;
        p.setCamera(p);
        var spawn=roomState.spawns.get(id);
        if(spawn!=null && p.serverLevel()==roomState.level) {
            p.teleportTo(roomState.level,spawn.pos().x,spawn.pos().y,spawn.pos().z,spawn.yaw(),spawn.pitch());
            p.connection.resetPosition();
        }
        var restore=net.minecraft.world.level.GameType.byId(data.getInt(MODE));
        if(restore==net.minecraft.world.level.GameType.SPECTATOR)
            restore=roomState.playModes.getOrDefault(id,net.minecraft.world.level.GameType.SURVIVAL);
        p.setGameMode(restore);
        data.remove(MODE);
        ArenaPackets.send(p,new ArenaPackets.Watch(-2));
    }
    private static void observers() {
        var roomState=state();
        if(roomState.out.isEmpty()) return;
        var alive=new HashSet<UUID>();
        for(var id:roomState.spawns.keySet()) {
            var p=player(id);
            if(Guards.alive(id)) alive.add(id);
            if(!roomState.out.contains(id) && enrolled(p) && p.isAlive() && !p.isSpectator()) alive.add(id);
        }
        for(var id:List.copyOf(roomState.out)) {
            var p=player(id);
            if(!enrolled(p)) continue;
            if(!p.isAlive()) {
                if(roomState.level.getGameTime()%10==0) deathView(p);
                continue;
            }
            var data=p.getPersistentData();
            if(!data.contains(MODE)) data.putInt(MODE,roomState.playModes.getOrDefault(id,p.gameMode.getGameModeForPlayer()).getId());
            if(!p.isSpectator()) p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            UUID next=WatchRules.choose(id,roomState.watching.get(id),roomState.steps.getOrDefault(id,0),roomState.teams,alive);
            roomState.steps.remove(id);
            var target=next==null?p:Guards.isBot(next)?Guards.body(next):player(next);
            boolean update=!roomState.watching.containsKey(id) || !Objects.equals(roomState.watching.get(id),next) || p.getCamera()!=target;
            if(p.getCamera()!=target) p.setCamera(target);
            if(next==null) {
                Director.focus(p,roomState.teams.get(id),roomState.spawns.get(id).pos());
            } else Director.resetViewer(id);
            p.setDeltaMovement(Vec3.ZERO);
            roomState.watching.put(id,next);
            if(next!=null) WatchFrame.send(p,target,false,update);
            else if(update || roomState.level.getGameTime()%10==0) ArenaPackets.send(p,new ArenaPackets.Watch(0));
        }
    }
    private static void releaseViews() {
        for(var id:List.copyOf(state().watching.keySet())) {
            var p=player(id);
            if(p!=null) exitWatch(p);
        }
        WatchFrame.clear();
        state().watching.clear();
        state().steps.clear();
    }

    public static void disconnect(ServerPlayer p) {
        var roomState=state();
        roomState.viewers.remove(p.getUUID());
        roomState.broadcasts.remove(p.connection);
        WatchFrame.forget(p);
        exitWatch(p);
        if (ffa() || !participant(p) || roomState.clock.finished()) {
            if(ffa() && participant(p)) roomState.ffa.disconnect(p);
            RoundLoot.disconnect(p);
            withdraw(p);
            leave(p);
            return;
        }
        if(roomState.solo) {
            roomState.previous.put(p.getUUID(),p.position());
            roomState.pause.soloDisconnect(p.getUUID());
            Defuse.leave(p);
            roomState.changed=true;
            return;
        }
        boolean before=paused();
        roomState.pause.disconnect(p.getUUID(),attacker(p),roomState.clock.switched(),roomState.clock.phase);
        if(!before && paused()) for(var listener:roomState.level.players())
            if(listener!=p && enrolled(listener)) MusicKit.stop(listener);
        RoundLoot.disconnect(p);
        if(roomState.clock.phase!=READY) {
            boolean newlyOut=roomState.out.add(p.getUUID());
            if(newlyOut && roomState.clock.phase!=RESULT) Shop.died(p);
        }
        Defuse.leave(p);
        roomState.changed=true;
    }

    public static void reconnect(ServerPlayer p) {
        var roomState=state();
        Shop.forget(p);
        roomState.broadcasts.remove(p.connection);
        TeamRadar.forget(p);
        RoundUtility.forget(p);
        if(!participant(p) || !roomState.out.contains(p.getUUID())) exitWatch(p);
        else { roomState.watching.remove(p.getUUID()); roomState.changed=true; }
        if(!participant(p)) restoreMode(p);
        else if(!roomState.out.contains(p.getUUID())) p.setGameMode(roomState.playModes.get(p.getUUID()));
        if(ffa() && participant(p)) {roomState.ffa.rejoin(p);return;}
        if(participant(p) && roomState.pause.reconnect(p.getUUID())) {
            var id=p.getUUID();
            if(!roomState.solo && roomState.clock.phase==READY) {
                boolean missedStart=!roomState.previous.containsKey(id);
                roomState.out.remove(id);
                exitWatch(p);
                p.setGameMode(roomState.playModes.get(id));
                spawnPlayer(p,roomState.spawns.get(id));
                if(missedStart) Shop.prepare(p);
                RoundLoot.issuePending(p);
            }
            roomState.changed=true;
        }
    }

    private static void pauseTick() {
        var roomState=state();
        for(var p:roomState.level.players()) if(enrolled(p) && !roomState.out.contains(p.getUUID())) {
            Vec3 pos=roomState.solo?roomState.previous.getOrDefault(p.getUUID(),p.position()):roomState.spawns.get(p.getUUID()).pos();
            if(p.position().distanceToSqr(pos)>.0001) p.teleportTo(pos.x,pos.y,pos.z);
            p.setDeltaMovement(Vec3.ZERO);
            p.stopUsingItem();
            if(!roomState.solo && p.containerMenu==p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty()
                    && roomState.level.getGameTime()%5==0) RoundLoot.arrange(p);
        }
        if(roomState.solo) {
            if(roomState.clock.phase==LIVE || roomState.clock.phase==PLANTED) roomState.events.pauseTick();
            roomState.pause.soloTick();
            if(!paused() && roomState.pause.absent(roomState.spawns.keySet().iterator().next())) {stop();return;}
        } else roomState.pause.tick();
        if(!paused()) {
            roomState.changed=true;
            if(DemoC4.isActive()) Defuse.sync();
            if(roomState.clock.phase==READY) music(Cue.READY);
        }
        if(roomState.changed || roomState.pause.left()%10==0) Shop.syncAll(roomState.level);
        // The round score and clock are frozen. Keep outlines alive (60 tick
        // expiry) without resending all rows on each pause timer update.
        if(roomState.changed || roomState.pause.left()%40==0) {
            roomState.changed=true;
            syncBoard();
        }
        if(roomState.level.getGameTime()%4==0) syncRadar();
        int t=0,ct=0;
        for(var e:roomState.teams.entrySet()) if(!roomState.out.contains(e.getKey())) {
            if(e.getValue()) t++; else ct++;
        }
        updateBar(t,ct);
    }

    record ShopAccess(boolean inZone,int ticks) {
        private static final ShopAccess CLOSED=new ShopAccess(false,0);
    }
    static ShopAccess shopAccess(ServerPlayer p) {
        if(ffa()) return ShopAccess.CLOSED;
        var roomState=state();
        if (!participant(p) || roomState.clock.finished() || !p.isAlive() || p.isSpectator() || roomState.out.contains(p.getUUID()))
            return ShopAccess.CLOSED;
        if (paused() && (roomState.solo || roomState.clock.phase!=READY)) return ShopAccess.CLOSED;
        boolean home=roomState.arena.isEmpty() ? p.position().distanceToSqr(roomState.spawns.get(p.getUUID()).pos())<=25
                : roomState.available.canBuy(roomState.arena,attacker(p)?"t":"ct",p.position());
        return home?new ShopAccess(true,Wallet.window(roomState.clock)):ShopAccess.CLOSED;
    }
    static int buyTime(ServerPlayer p) {return shopAccess(p).ticks();}
    static boolean soloMode() { return state().solo; }

    private static boolean enemy(ServerPlayer source,ServerPlayer victim) {
        return !state().solo && enrolled(source) && !state().teams.get(source.getUUID()).equals(state().teams.get(victim.getUUID()));
    }

    public static void recordBotDamage(Guards.Guard bot,net.minecraft.world.damagesource.DamageSource source,float hp) {
        if(source.getEntity() instanceof net.minecraft.world.entity.LivingEntity)
            DamageReport.hit(bot,source,100*Math.min(hp,bot.getHealth())/Math.max(1,bot.getMaxHealth()));
    }
    public static void recordHit(ServerPlayer p,net.minecraft.world.damagesource.DamageSource source,float hp) {
        if(Guards.id(source.getEntity())!=null) botHit(Guards.id(source.getEntity()),p.getUUID(),hp);
        if(hp>0) BehaviorLog.event(p,"hurt",Float.toString(hp));
        DamageReport.hit(p,source,hp*100f/Math.max(1,p.getMaxHealth()));
    }
    static boolean livingAlly(ServerPlayer p,UUID id) {
        if(ffa()) return false;
        var roomState=state();
        return !roomState.solo && !id.equals(p.getUUID()) && !roomState.out.contains(id) && roomState.teams.containsKey(id)
                && roomState.teams.get(id).equals(roomState.teams.get(p.getUUID()));
    }
    static void radarClock(CompoundTag radar,boolean tv) {
        var roomState=state();
        // At most 8/10 ticks between samples. HudCountdown stops extrapolating at 14.
        if(roomState.level.getGameTime()%(tv?10:8)!=0) return;
        boolean planted=DemoC4.isActive() && roomState.clock.phase!=RESULT;
        new HudClock(planted?DemoC4.ticksLeft():roomState.clock.remaining,timerTotal(planted),
                paused()?roomState.pause.left():0,paused()?(roomState.pause.waiting()?MatchPause.LIMIT:MatchPause.RESUME):0,
                tv?0:Wallet.window(roomState.clock)).write(radar);
    }

    static CompoundTag boardInfo(ServerPlayer viewer) {
        var roomState=state();
        var info=new CompoundTag();
        MatchArchive.putMap(info,roomState.arena);
        var skins=new CompoundTag();
        for(var id:Guards.state().ids) skins.putByte(id.toString(),Guards.skin(id));
        if(!skins.isEmpty()) info.put("botSkins",skins);
        boolean planted=DemoC4.isActive() && roomState.clock.phase!=RESULT;
        info.putInt("timerTicks",planted?DemoC4.ticksLeft():roomState.clock.remaining);
        info.putInt("timerTotal",ffa()?roomState.ffa.rules.duration:timerTotal(planted));
        if(ffa()) {
            roomState.ffa.board(info,viewer);
            return info;
        }
        if(DemoC4.isActive() && (paused() || !enrolled(viewer))) info.putFloat("fuseFraction",(float)DemoC4.ticksLeft()/DemoC4.totalTicks());
        if(paused()) {
            info.putInt("pauseTicks",roomState.pause.left());
            info.putInt("pauseTotal",roomState.pause.waiting()?MatchPause.LIMIT:MatchPause.RESUME);
            if(roomState.pause.waiting()) info.putString("missingPlayer",roomState.names.getOrDefault(roomState.pause.first(),"?"));
        }
        if(roomState.bar!=null && enrolled(viewer)) {
            info.putUUID("matchBar",roomState.bar.getId());
            info.putBoolean("swapped",roomState.clock.switched());
        }
        MusicKit.selected(viewer).write(info);
        if(!roomState.solo) {
            Shop.lossLevels(info,roomState.teams);
            info.putInt("teamSize",teamSize());
        }
        info.put("cash",Shop.boardCash(roomState.teams,viewer.getUUID(),watchingArena(viewer)));
        return info;
    }

    static void report(ServerPlayer p,CompoundTag tag) {
        if(ffa()) return;
        var roomState=state();
        surrenderHud(p,tag);
        if(roomState.clock.phase==READY || roomState.clock.phase==RESULT || roomState.out.contains(p.getUUID()))
            tag.put("report",DamageReport.rows(p.getUUID()));
        if(roomState.clock.phase==READY) tag.putBoolean("previous",true);
    }
    public static void damage(ServerPlayer source,ServerPlayer victim,float amount) {
        if (running() && state().clock.phase!=RESULT && inPlay(victim) && enemy(source,victim)) {
            state().stats.hit(source.getUUID(),victim.getUUID(),amount*100f/Math.max(1,victim.getMaxHealth()));
            state().events.hit(source.getUUID(),victim.getUUID(),amount);
        }
    }

    private static void reinforce(UUID killer,UUID victim,net.minecraft.world.entity.Entity body) {
        var roomState=state();
        if(!roomState.solo && roomState.clock.phase==LIVE && !paused() && body!=null
                && Boolean.TRUE.equals(roomState.teams.get(killer)) && Boolean.FALSE.equals(roomState.teams.get(victim)))
            Guards.reinforce(body.blockPosition());
    }
    public static void elimination(net.minecraft.world.entity.Entity source,ServerPlayer victim) {
        var roomState=state();
        if (!running() || !inPlay(victim)) return;
        ServerPlayer killer=source instanceof ServerPlayer p?p:null;
        BehaviorLog.event(victim,"death","");
        boolean seen=TeamRadar.died(roomState.level.players(),victim,attacker(victim));
        RoundBodies.died(roomState.level,victim,attacker(victim),source==null?null:source.position(),seen);
        Shop.died(victim);
        if(roomState.clock.phase==LIVE && roomState.clock.remaining>200 || roomState.clock.phase==PLANTED && DemoC4.ticksLeft()>200)
            MusicKit.play(victim,Cue.DEATH);
        if(roomState.clock.phase==RESULT) return;
        UUID id=enemy(killer,victim) ? killer.getUUID() : Guards.id(source);
        if (id!=null) {
            Director.cut(roomState.teams.get(victim.getUUID()),id);
            reinforce(id,victim.getUUID(),victim);
            roomState.kills.merge(id,1,Integer::sum);
            String weapon=DamageReport.last(victim.getUUID());
            income(id,Shop.killReward(weapon),"击败敌人");
            sendFrag(id,victim.getUUID(),weapon);
            if (RoundLoot.carries(victim)) roomState.carrierKills.merge(id,1,Integer::sum);
        }
        if(id==null && killer!=victim && enrolled(killer) && !roomState.solo) income(killer.getUUID(),-300,"击败队友");
        roomState.events.death(victim.getUUID(),id,roomState.level.getGameTime(),Defuse.working(victim),roomState.teams);
        DamageReport.death(id,victim.getUUID());
        roomState.stats.death(victim.getUUID(),id);
        Guards.alertNear(roomState.level,victim.position(),Boolean.TRUE.equals(roomState.teams.get(victim.getUUID())),
                source!=null?source.position():null);
    }

    static boolean watchingArena(ServerPlayer p) {
        return running() && !state().solo && !enrolled(p) && p.serverLevel()==state().level
                && Arena.inside(state().arena.getIntArray("bounds"),p.blockPosition(),true);
    }
    static void endBroadcast(ServerPlayer p) {
        state().viewers.remove(p.getUUID());
        state().broadcasts.remove(p.connection);
        if(p.serverLevel()!=state().level) {
            WatchFrame.forget(p);
            return;
        }
        WatchFrame.endPassive(p);
        TeamRadar.forget(p);
        RoundUtility.forget(p);
        MatchBoard.EMPTY.send(p);
        ArenaPackets.send(p,new ArenaPackets.Radar(new CompoundTag()));
    }

    // Passive spectators use the camera they picked. Never run the defusal
    // teammate chooser for an FFA participant who is waiting to respawn.
    static void spectators() {
        var s=state();
        for(var viewer:s.level.players()) {
            if(enrolled(viewer)) continue;
            var camera=viewer.getCamera();
            if(viewer.isSpectator() && watchingArena(viewer) && camera!=viewer
                    && camera instanceof net.minecraft.world.entity.LivingEntity subject
                    && subject.level()==s.level && subject.isAlive() && !subject.isSpectator()
                    && !s.out.contains(subject.getUUID())
                    && (subject instanceof Guards.Guard bot ? Guards.body(bot.key)==bot :
                        subject instanceof ServerPlayer human && enrolled(human))) {
                WatchFrame.send(viewer,subject,true,false);
            } else WatchFrame.endPassive(viewer);
        }
        if(s.level.getGameTime()%5==0) broadcastView();
    }
    static void broadcastView() {
        var roomState=state();
        var audience=roomState.level.players().stream().filter(RoundDemo::watchingArena).toList();
        var current=new HashSet<UUID>();
        for(var p:audience) current.add(p.getUUID());
        for(var id:List.copyOf(roomState.viewers)) if(!current.contains(id)) {
            var p=player(id);
            if(p!=null && !enrolled(p)) endBroadcast(p);
        }
        if(!current.equals(roomState.viewers)) roomState.changed=true;
        roomState.viewers.clear();roomState.viewers.addAll(current);
        if(current.isEmpty()) return;
        var data=new CompoundTag();
        data.putString("overlay","tv");
        data.putString("map",roomState.arena.getString("name"));
        data.putBoolean("swapped",roomState.clock.switched());
        data.putBoolean("paused",paused());
        if(roomState.clock.phase==PLANTED) data.putInt("fuseSeconds",ObjectiveTime.seconds(DemoC4.totalTicks()));
        var dots=new net.minecraft.nbt.ListTag();
        // Keep lobby order even when TAB re-sorts by damage or a player is eliminated.
        int tPosition=0,ctPosition=0,carrier=0;
        for(int i=0;i<roomState.seats.length;i++) {
            UUID id=roomState.seats[i];
            if(id==null || !roomState.spawns.containsKey(id)) continue;
            var row=new CompoundTag();
            row.putInt("position",MatchSeats.attacker(i)?tPosition++:ctPosition++);
            data.put(id.toString(),row);
            net.minecraft.world.entity.LivingEntity e=Guards.isBot(id)?Guards.body(id):player(id);
            if(e==null || e.level()!=roomState.level || !e.isAlive() || roomState.out.contains(id)) continue;
            row.putInt("hp",Math.max(1,Math.round(100*e.getHealth()/Math.max(1,e.getMaxHealth()))));
            TeamRadar.add(dots,e.getId(),e.position(),roomState.teams.get(id)?1:0);
            var hand=e.getMainHandItem();
            String gun=RoundLoot.blade(hand)?"knife":BehaviorLog.item(hand);
            row.putString("gun",gun);
            Shop.putIcon(row,"",gun,KnifeLoadout.icon(hand));
            row.putBoolean("carrier",e instanceof Guards.Guard g?RoundLoot.current(g.pack):RoundLoot.carries((ServerPlayer)e));
            if(row.getBoolean("carrier")) carrier=e.getId();
            Shop.balance(id,row);
            broadcastGear(row,e);
        }
        TeamRadar.broadcast(roomState.arena,audience,dots,roomState.clock.tScore+roomState.clock.ctScore,carrier);
        for(var p:audience) {
            var info=boardInfo(p);
            if(!roomState.broadcasts.computeIfAbsent(p.connection,k->new HudSnapshot()).due(
                    data,info,roomState.level.getGameTime(),ArenaPackets.compact(p),true)) continue;
            var packet=data.copy();
            packet.put("board",info);
            ArenaPackets.send(p,new ArenaPackets.Radar(packet));
        }
    }
    // This inventory is private to the arena broadcast. Never attach it to MatchBoard.
    private static void broadcastGear(CompoundTag row,net.minecraft.world.entity.LivingEntity entity) {
        if(entity instanceof Guards.Guard bot) {
            for(var kind:bot.loadout.utilities()) row.putBoolean(kind.key,true);
        } else if(entity instanceof ServerPlayer player) {
            var inventory=player.getInventory();
            for(int i=0;i<inventory.getContainerSize();i++) {
                var stack=inventory.getItem(i);
                if(!stack.isEmpty() && stack.getItem() instanceof UtilityItem item)
                    row.putBoolean(item.kind.key,true);
            }
        }
        var tag=entity.getMainHandItem().getTag();
        if(tag!=null && tag.contains("GunCurrentAmmoCount")) {
            row.putInt("magazine",tag.getInt("GunCurrentAmmoCount")+(tag.getBoolean("HasBulletInBarrel")?1:0));
            if(tag.contains("DummyAmmo")) row.putInt("reserve",tag.getInt("DummyAmmo"));
        }
    }

    private static void income(UUID id,int value,String reason) {
        int paid=Shop.credit(id,value);
        var p=player(id);
        if(p==null || paid==0) return;
        var note=Component.literal((paid>0?"+$":"-$")+Math.abs(paid)).withStyle(paid>0?
                net.minecraft.ChatFormatting.GREEN:net.minecraft.ChatFormatting.RED);
        note.append(Component.literal("  "+reason).withStyle(net.minecraft.ChatFormatting.GRAY));
        p.sendSystemMessage(note);
    }
    static void syncBoard() {
        var roomState=state();
        int left=roomState.clock.phase==PLANTED ? DemoC4.ticksLeft() : roomState.clock.remaining;
        if (!roomState.changed && (left==0 ? roomState.level.getGameTime()%20!=0 : left%20!=0)) return;
        roomState.changed=false;
        var rows=new ArrayList<MatchBoard.Row>();
        for (var id:roomState.spawns.keySet()) {
            var r=roomState.stats.row(id);
            rows.add(new MatchBoard.Row(id,roomState.names.get(id),Boolean.TRUE.equals(roomState.teams.get(id)),!roomState.out.contains(id),
                    r.kills,r.deaths,r.assists,(int)Math.round(r.damage),r.awards));
        }
        if(ffa()) rows.sort(MatchBoard.FFA_ORDER.thenComparing(MatchBoard.Row::name));
        else rows.sort(Comparator.comparingInt(MatchBoard.Row::damage).reversed()
                .thenComparing(Comparator.comparingInt(MatchBoard.Row::kills).reversed())
                .thenComparing(Comparator.comparingInt(MatchBoard.Row::assists).reversed())
                .thenComparing(MatchBoard.Row::name));
        boolean planted=roomState.clock.phase==PLANTED;
        if(!ffa() && !roomState.solo && roomState.clock.phase==RESULT && (roomState.clock.finished() || roomState.clock.halftime(false)))
            MatchArchive.snapshot(roomState.level,roomState.arena,rows,roomState.clock);
        var board=new MatchBoard(roomState.clock.ctScore,roomState.clock.tScore,
                ObjectiveTime.seconds(left),roomState.clock.phase==RESULT,planted,roomState.solo,roomState.stats.history(),rows,
                roomState.clock.surrenderedBy(),(roomState.clock.overtime() || roomState.clock.surrenderedBy()!=0) && roomState.clock.switched());
        for (var p:roomState.level.players()) if (enrolled(p) || roomState.viewers.contains(p.getUUID())) board.send(p);
    }

    static void defuser(ServerPlayer p) {
        var roomState=state();
        if (!running()) return;
        BehaviorLog.event(p,"defused","");
        roomState.defuserId=p.getUUID();
        income(roomState.defuserId,300,"拆除炸弹");
        roomState.defuseTicks=DemoC4.ticksLeft();
        roomState.clutchDefuse=roomState.defuseTicks<20 || (!roomState.solo && count(false)>1 && roomState.teams.entrySet().stream()
                .noneMatch(e -> !e.getValue() && !e.getKey().equals(roomState.defuserId) && !roomState.out.contains(e.getKey())));
    }

    private static Mvp award(boolean t) {
        var roomState=state();
        UUID objective=roomState.clock.result==DEFUSED ? roomState.defuserId : roomState.clock.result==EXPLODED ? roomState.planterId : null;
        var winners=new HashSet<UUID>();
        for(UUID id:roomState.spawns.keySet()) if(roomState.solo || roomState.teams.get(id)==t) winners.add(id);
        UUID id=roomState.stats.mvp(roomState.kills,winners,objective,roomState.clock.result==DEFUSED);
        if(id==null) return null;
        int count=roomState.kills.getOrDefault(id,0);
        String key=MatchStats.badge(count,id.equals(objective),t,roomState.clutchDefuse);
        var feat=ui(key);
        var star=player(id);
        // Count once per awarded round, before sending a notice to each participant.
        long total=star==null ? roomState.stats.row(id).awards+1L : MatchArchive.awardMvp(MatchArchive.profile(star),id);
        var kit=star!=null ? MusicKit.selected(star) :
                Guards.isBot(id) ? Soundtrack.botAnthem(Guards.skill(id)) : Soundtrack.WINDWARD;
        return new Mvp(id,roomState.names.get(id),feat,kit,total);
    }

    private static Component highlight() {
        var roomState=state();
        var facts=new RoundHighlights<Component>();
        if (!roomState.solo) for (var fact:roomState.events.finish(roomState.level.getGameTime(),roomState.clock.result,roomState.teams,roomState.out,roomState.kills)) {
            String key="fact_"+fact.key()+(fact.value()==1 ? "_one" : "");
            facts.add(fact.tier(),ui(key,fact.args(roomState.names)));
        }
        for(var entry:roomState.carrierKills.entrySet()) {
            int total=entry.getValue();
            if(total>=2) facts.add(total>=3 ? Tier.EXCEPTIONAL : Tier.RARE,
                    ui("fact_carriers",roomState.names.get(entry.getKey()),total));
        }
        if(roomState.defuserId!=null && roomState.defuseTicks>0 && roomState.defuseTicks<20) {
            int hundredths=roomState.defuseTicks*5;
            facts.add(roomState.defuseTicks<=2 ? Tier.EXCEPTIONAL : Tier.RARE,
                    ui(hundredths<10 ? "fact_close_short" : "fact_close",roomState.names.get(roomState.defuserId),hundredths));
        }
        for(var entry:roomState.kills.entrySet()) {
            UUID id=entry.getKey();
            Boolean side=roomState.teams.get(id);
            if(side==null || !AceEasterEgg.ace(entry.getValue(),count(!side))) continue;
            var detail=ui("fact_ace",roomState.names.get(id));
            if(enrolled(player(id)) && roomState.aceEgg.roll(roomState.clock,roomState.solo,id,roomState.level.getRandom()::nextInt)) return detail;
            facts.add(Tier.EXCEPTIONAL,detail);
        }
        if(roomState.cleanPlant && !roomState.solo) facts.add(Tier.COMMON,ui("fact_plant"));
        return facts.choose(roomState.level.getRandom()::nextInt,Component.empty());
    }

    private static void showAce() {
        UUID id=state().aceEgg.take();
        if(id==null) return;
        var tag=new CompoundTag();
        tag.putString("overlay","ace");
        tag.putUUID("player",id);
        var packet=new ArenaPackets.Radar(tag);
        for(var p:state().level.players()) if(enrolled(p) || watchingArena(p)) ArenaPackets.send(p,packet);
    }

    public static boolean ffa() {return state().ffa!=null;}
    public static boolean running() { return state().clock.phase != OFF; }
    public static boolean switched() {return running() && state().clock.switched();}
    public static int assign(ServerPlayer p, boolean attacker) {
        if (running() || Rooms.locked() || Rooms.current()!=Rooms.of(p)) return 0;
        if(Objects.equals(state().teams.get(p.getUUID()),attacker)) return 1;
        for(int i=0;i<state().seats.length;i++) if(MatchSeats.attacker(i)==attacker && move(p,i)) return 1;
        return 0;
    }

    public static int start(ServerPlayer admin) {
        try(var binding=Rooms.bind(admin)) {
            return Set.of("close","poll").contains(startFromMenu(admin)) ? 1 : 0;
        }
    }

    public static String startFromMenu(ServerPlayer admin) {
        return Rooms.requestStart(admin);
    }

    static String launch(ServerPlayer admin,ServerLevel world) {
        return launch(admin,world,null);
    }
    static String launch(ServerPlayer admin,ServerLevel world,FfaRules rules) {
        var roomState=state();
        if (running() || DemoC4.isActive() || ExplosionEngine.isBreaking() || BlockSnapshot.size()!=0) return "failed";

        roomState.solo = roomState.teams.isEmpty();
        if (rules==null && !roomState.solo && (!roomState.teams.containsValue(true) || !roomState.teams.containsValue(false))) return "failed";
        var maps=Arena.get(world);
        roomState.arena=maps.current().copy();
        if (maps.selected!=0 && !(rules==null?Arena.ready(roomState.arena):Arena.ffaReady(roomState.arena))) return "failed";
        roomState.spawnPoints=roomState.arena.getCompound(SpawnPoints.KEY);
        roomState.arena.remove(SpawnPoints.KEY);
        boolean fixed=rules!=null || SpawnPoints.configured(roomState.spawnPoints);
        roomState.available=fixed && rules==null ? SpawnPoints.available(world,roomState.arena,roomState.spawnPoints) : SpawnPoints.EMPTY;
        var roster=roomState.solo ? Map.of(admin.getUUID(),true) : roomState.teams;
        var used=new HashSet<BlockPos>();
        roomState.spawns.clear();
        for (UUID id : roster.keySet()) {
            if(Guards.state().ids.contains(id)) {
                roomState.names.put(id,BotRoster.label(Guards.nickname(id),Guards.number(id)));
                if(fixed) continue;
                boolean attack=roomState.teams.get(id);
                var anchor=admin.blockPosition().offset(attack?-6:6,0,0);
                var zone=roomState.arena.isEmpty()?Arena.zone(anchor.offset(-4,-3,-4),anchor.offset(4,4,4)):roomState.arena.getIntArray(attack?"t":"ct");
                var point=Arena.spawn(world,zone,used);
                if(point==null) { roomState.spawns.clear(); return "failed"; }
                roomState.spawns.put(id,new Spawn(point,0,0));
                continue;
            }
            ServerPlayer p = world.getServer().getPlayerList().getPlayer(id);
            if (p==null || !p.isAlive() || p.serverLevel()!=world.getServer().overworld()) {
                roomState.spawns.clear();
                return "failed";
            }
            roomState.names.put(id,p.getGameProfile().getName());
            if(fixed) continue;
            String key=roster.get(id) ? "t" : "ct";
            Vec3 point=roomState.arena.isEmpty() ? p.position() : Arena.spawn(world,roomState.arena.getIntArray(key),used);
            if (point==null) { roomState.spawns.clear(); return "failed"; }
            float yaw=roomState.arena.isEmpty() ? p.getYRot() : roomState.arena.contains(key+"Yaw") ? roomState.arena.getFloat(key+"Yaw") : key.equals("t") ? 180 : 0;
            roomState.spawns.put(id,new Spawn(point,yaw,roomState.arena.isEmpty() ? p.getXRot() : 0));
        }
        roomState.afterHalf.clear();
        FfaMatch match=null;
        if(rules!=null) {
            match=new FfaMatch(rules);
            if(roomState.solo || roster.size()<2) return "spawn_short";
            if(!match.prepare(world,roster.keySet())) {
                admin.sendSystemMessage(Component.translatableWithFallback("pixelstrike.ffa.capacity",
                        "地图安全出生位不足，建议最多 %s 人，当前 %s 人",match.capacity(),roster.size()));
                return "spawn_short";
            }
        } else if(fixed) {
            // Check both rosters before touching inventories, scores or game modes.
            var first=roomState.available.draw(world,roomState.arena,roster,false);
            if(first.isEmpty() || (!roomState.solo && roomState.available.draw(world,roomState.arena,roster,true).isEmpty()))
                return "spawn_short";
            roomState.spawns.putAll(first);
        } else if (!roomState.solo) {
            // Check both halves up front, including uneven rosters.
            used.clear();
            for (boolean attacker:new boolean[]{false,true}) {
                var opposite=roomState.spawns.entrySet().stream().filter(e->roomState.teams.get(e.getKey())!=attacker)
                        .map(Map.Entry::getValue).toList();
                int index=0;
                for (UUID id:roomState.spawns.keySet()) {
                    if (roomState.teams.get(id)!=attacker) continue;
                    Spawn home=opposite.get(index%opposite.size());
                    if (index>=opposite.size()) {
                        int[] zone;
                        if (roomState.arena.isEmpty()) {
                            BlockPos pos=BlockPos.containing(home.pos());
                            zone=Arena.zone(pos.offset(-3,-1,-3),pos.offset(3,2,3));
                        } else zone=roomState.arena.getIntArray(attacker ? "ct" : "t");
                        var point=Arena.spawn(world,zone,used);
                        if (point==null) { roomState.afterHalf.clear(); roomState.spawns.clear(); return "failed"; }
                        home=new Spawn(point,home.yaw(),home.pitch());
                    }
                    used.add(BlockPos.containing(home.pos().x,Math.ceil(home.pos().y),home.pos().z));
                    roomState.afterHalf.put(id,home);
                    index++;
                }
            }
        }
        roomState.level = world;
        for(var id:roomState.spawns.keySet()) if(!Guards.state().ids.contains(id)) {
            if(!enterMatchMode(player(id),match!=null)) {
                for(var changed:roomState.playModes.keySet()) restoreMode(player(changed));
                roomState.playModes.clear();
                roomState.spawns.clear();
                roomState.afterHalf.clear();
                roomState.level=null;
                return "failed";
            }
        }
        if(!roomState.solo) for(var id:roomState.playModes.keySet()) {
            var participant=player(id);
            if(match!=null) FfaEffects.stash(participant);
            RoundLoot.stash(participant);
        }
        if(Rooms.instance(world)) for(var id:roomState.playModes.keySet()) {
            var p=player(id);
            Rooms.remember(p);
            Rooms.move(p,world,roomState.spawns.get(id));
            if(p.serverLevel()!=world) {
                for(var changed:roomState.playModes.keySet()) {
                    RoundLoot.unlock(player(changed));
                    restoreMode(player(changed));
                }
                reset();
                return "failed";
            }
        }
        maps.clearCorners();
        BehaviorLog.start(world,maps.selected,roomState.solo);
        roomState.clock = new RoundClock(roomState.solo);
        if(match!=null) {
            roomState.ffa=match;
            match.start();
            return "close";
        }
        MatchArchive.begin(maps.selected);
        return begin() ? "close" : "spawn_short";
    }

    static BotMarket.Stock stock(UUID id,boolean t) {return Shop.stock(state().level,state().teams,id,t);}
    private static ServerPlayer player(UUID id) {
        return state().level.getServer().getPlayerList().getPlayer(id);
    }

    static void spawnPlayer(ServerPlayer p,SpawnPoints.Spawn s) {
        var roomState=state();
        var id=p.getUUID();
        roomState.previous.put(id,s.pos());
        double moved=p.position().distanceTo(s.pos());
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance=0;
        p.teleportTo(roomState.level,s.pos().x,s.pos().y,s.pos().z,s.yaw(),s.pitch());
        p.connection.resetPosition();
        PixelStrike.LOGGER.info("Round start round={} player={} team={} moved={} spawn={}",roomState.clock.tScore+roomState.clock.ctScore+1,p.getGameProfile().getName(),team(p),Math.round(moved),p.blockPosition());
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.clearFire();
    }

    private static boolean begin() {
        var roomState=state();
        RoundBodies.clear();
        RoundUtility.clear(roomState.level);
        if(DemoC4.isActive()) DemoC4.cancel();
        Director.clear();
        releaseViews();
        roomState.halfPositions.clear();
        if(roomState.clock.phase==RESULT && SpawnPoints.configured(roomState.spawnPoints)) {
            var roster=roomState.solo ? Map.of(roomState.spawns.keySet().iterator().next(),true) : roomState.teams;
            roomState.available=SpawnPoints.available(roomState.level,roomState.arena,roomState.spawnPoints);
            var next=roomState.available.draw(roomState.level,roomState.arena,roster,roomState.clock.halftime(roomState.solo));
            if(next.isEmpty()) {
                for(var p:roomState.level.players()) if(enrolled(p) || p.hasPermissions(2))
                    p.sendSystemMessage(Component.translatable("pixelstrike.menu.spawn_short"));
                stop();
                return false;
            }
            roomState.spawns.clear();
            roomState.spawns.putAll(next);
        }
        boolean swap=!roomState.solo && roomState.clock.switchSides();
        if(swap) Guards.halftimeMinds();
        if (swap) {
            switchTeams();
            if(!roomState.afterHalf.isEmpty()) {
                // Preserve the original homes for the second swap after round 27.
                var before=new LinkedHashMap<>(roomState.spawns);
                roomState.spawns.clear();
                roomState.spawns.putAll(roomState.afterHalf);
                roomState.afterHalf.clear();
                roomState.afterHalf.putAll(before);
            }
        }
        Guards.clear();
        Defuse.clearModel();
        roomState.out.clear();
        roomState.kills.clear();
        TeamRadar.clear();
        Shop.nextRound();
        roomState.carrierKills.clear();
        roomState.cleanPlant=roomState.clutchDefuse=false;
        roomState.defuseTicks=0;
        roomState.planterId=roomState.defuserId=null;
        roomState.restored = roomState.restoring = false;
        roomState.previous.clear();
        roomState.clock.begin();
        roomState.pause.freeze();
        BehaviorLog.begin(roomState.clock.tScore+roomState.clock.ctScore+1);
        roomState.anthem=null;
        if(!paused()) music(roomState.clock.tScore+roomState.clock.ctScore==0 ? Cue.INTRO : Cue.READY);
        roomState.stats.begin();
        roomState.changed=true;
        int played=roomState.clock.tScore+roomState.clock.ctScore;
        boolean startOvertime=roomState.clock.overtime() && played==RoundClock.REGULATION;
        if (swap) {
            for (var p:roomState.level.players()) if (enrolled(p)) {
                boolean t=roomState.teams.get(p.getUUID());
                new Notice(ui("halftime"),ui(t ? "now_t" : "now_ct"),80,Kind.PHASE,
                        t ? Team.T : Team.CT,null).send(p);
            }
        } else announce(roomState.level,new Notice(ui(startOvertime ? "overtime" : "freeze"),
                Component.empty(),startOvertime ? 80 : 30));
        roomState.spawns.forEach((id,s) -> {
            ServerPlayer p = player(id);
            if (p==null) {if(!Guards.isBot(id)) roomState.out.add(id);return;}
            spawnPlayer(p,s);
        });
        boolean newHalf=played==0 || swap || startOvertime;
        if(newHalf) Shop.beginHalf(roomState.level,roomState.spawns.keySet(),roomState.clock.overtime());
        if(played==0) Guards.map(roomState.level,roomState.arena,Arena.get(roomState.level).selected);
        boolean pistol=newHalf && !roomState.clock.overtime();
        boolean decisive=roomState.solo || roomState.clock.lastBeforeSwap() || roomState.clock.matchPoint();
        Guards.plan(roomState.level,roomState.arena,newHalf);
        Guards.planBuy(roomState.teams,pistol,decisive);
        Guards.assignRoles(roomState.teams);
        for(var id:Guards.state().ids) Guards.spawn(roomState.level,id,roomState.teams.get(id),roomState.spawns.get(id),roomState.arena,roomState.names.get(id));
        if(roomState.solo && played==0) for(var p:roomState.level.players()) if(enrolled(p)) Shop.storeRetiredRifles(p);
        RoundLoot.start(roomState.level);
        for(var p:roomState.level.players()) if(enrolled(p)) Shop.prepare(p);
        Guards.deploy(roomState.level,roomState.clock.matchPoint());
        Shop.syncAll(roomState.level);
        syncRadar();
        return true;
    }

    private static boolean enrolled(ServerPlayer p) {
        return p!=null && p.serverLevel()==state().level && state().spawns.containsKey(p.getUUID());
    }

    static boolean canTakeLoot(ServerPlayer p,boolean equipment) {
        if(ffa()) return false;
        return participant(p) && !paused() && !state().out.contains(p.getUUID()) && !ObjectiveAction.busy(p) && p.isAlive()
                && !p.isSpectator() && state().clock.pickupWindow(state().solo,equipment);
    }

    public static boolean halftime() { return state().clock.halftime(state().solo); }

    public static boolean inPlay(ServerPlayer p) {
        if(ffa() && state().clock.phase!=LIVE) return false;
        return !running() || (!paused() && enrolled(p) && !state().out.contains(p.getUUID())
                && state().clock.combat(state().solo));
    }

    public static boolean isolated(ServerPlayer p) {
        return running() && enrolled(p) && !inPlay(p);
    }

    static boolean eliminated(ServerPlayer p) { return state().out.contains(p.getUUID()); }
    public static boolean participant(ServerPlayer p) { return running() && enrolled(p); }
    public static boolean attacker(ServerPlayer p) {
        return participant(p) && (state().solo || Boolean.TRUE.equals(state().teams.get(p.getUUID())));
    }
    public static boolean canPlant(ServerPlayer p) {
        if(ffa()) return false;
        if (!running()) return !DemoC4.isActive() && !p.isSpectator() && p.isAlive();
        return !paused() && state().clock.plantWindow(state().solo) && !DemoC4.isActive() && attacker(p) && !state().out.contains(p.getUUID()) && RoundLoot.carries(p);
    }

    public static boolean canDefuse(ServerPlayer p) {
        var roomState=state();
        return !running() || (!paused() && roomState.clock.phase==PLANTED && enrolled(p) && !roomState.out.contains(p.getUUID())
                && (roomState.solo || Boolean.FALSE.equals(roomState.teams.get(p.getUUID()))));
    }

    public static void leave(ServerPlayer p) {
        Defuse.leave(p);
        if (running() && state().spawns.containsKey(p.getUUID())) state().changed |= state().out.add(p.getUUID());
    }

    private static Component ui(String key, Object... args) {
        return Component.translatable("pixelstrike.ui."+key,args);
    }

    private static void announce(ServerLevel world, Notice notice) {
        for (var p : world.players()) {
            if (running() && !enrolled(p)) {
                if(watchingArena(p)) notice.send(p);
                continue;
            }
            if (notice.kind()==Kind.PHASE && running() && !state().solo) {
                var team=state().teams.get(p.getUUID()) ? Team.T : Team.CT;
                new Notice(notice.title(),notice.detail(),notice.duration(),Kind.PHASE,team,null).send(p);
            } else notice.send(p);
        }
    }

    private static void clearBar() {
        if (state().bar!=null) state().bar.removeAllPlayers();
        state().bar=null;
    }

    private static String alive(int count) {
        return count>5 ? "×"+count : "▪".repeat(count);
    }

    private static int timerTotal(boolean planted) {
        return planted ? DemoC4.totalTicks() : switch(state().clock.phase) {
            case READY -> RoundClock.PREP;
            case LIVE -> RoundClock.PLAY;
            default -> RoundClock.END;
        };
    }

    private static void updateBar(int t,int ct) {
        var roomState=state();
        boolean planted = DemoC4.isActive() && roomState.clock.phase!=RESULT;
        if (!running() && !planted) { clearBar(); return; }
        var world = running() ? roomState.level : DemoC4.world();
        if (roomState.bar==null) roomState.bar=new ServerBossEvent(Component.empty(),BossBarColor.WHITE,BossBarOverlay.PROGRESS);
        for (var p : List.copyOf(roomState.bar.getPlayers())) {
            if (p.serverLevel()!=world || world.getServer().getPlayerList().getPlayer(p.getUUID())!=p || (running() && !enrolled(p)))
                roomState.bar.removePlayer(p);
        }
        for (var p : world.players()) {
            if ((!running() || enrolled(p)) && !roomState.bar.getPlayers().contains(p)) roomState.bar.addPlayer(p);
        }
        if (paused()) {
            boolean entering=roomState.bar.getColor()!=BossBarColor.YELLOW;
            roomState.bar.setColor(BossBarColor.YELLOW);
            if(entering || roomState.pause.left()%10==0 || roomState.pause.left()==MatchPause.LIMIT-1)
                roomState.bar.setProgress((float)roomState.pause.left()/(roomState.pause.waiting()?MatchPause.LIMIT:MatchPause.RESUME));
            var label=Component.translatable("pixelstrike.shop.pause");
            if (roomState.pause.waiting()) label.append("   "+roomState.names.get(roomState.pause.first()));
            label.append("   "+ObjectiveTime.display(ObjectiveTime.seconds(roomState.pause.left())));
            if(!roomState.solo) label.append("   T "+t+"   CT "+ct);
            roomState.bar.setName(label);
            return;
        }
        int ticks = planted ? DemoC4.ticksLeft() : roomState.clock.remaining;
        int total=timerTotal(planted);
        var color = planted ? BossBarColor.RED : roomState.clock.phase==READY ? BossBarColor.BLUE
                : roomState.clock.phase==LIVE ? BossBarColor.GREEN : BossBarColor.WHITE;
        boolean transition=roomState.bar.getColor()!=color;
        roomState.bar.setColor(color);
        // Keep the closing seconds precise, throttle ordinary progress packets.
        if(transition || ticks<=20 || ticks==total || ticks%(planted?4:10)==0 || roomState.bar.getProgress()<(float)ticks/total)
            roomState.bar.setProgress((float)ticks/total);
        int seconds = ObjectiveTime.seconds(ticks);
        var time = Component.literal(planted ? "C4 "+seconds : ObjectiveTime.display(seconds))
                .withStyle(s -> s.withBold(true).withColor(planted ? 0xff5353 : 0xffffff));
        var title = Component.empty();
        if (running()) title.append(Component.literal("T "+(roomState.solo ? "" : alive(t)+" ")+roomState.clock.tScore+"   ")
                .withStyle(s -> s.withColor(0xff9bbf)));
        title.append(time);
        if (running()) title.append(Component.literal("   "+roomState.clock.ctScore+(roomState.solo ? "" : " "+alive(ct))+" CT")
                .withStyle(s -> s.withColor(0x9cddff)));
        roomState.bar.setName(title);
    }

    static boolean afterWin() {return !paused() && state().clock.phase==RESULT && state().clock.plantWindow(state().solo);}
    static int survivors(boolean attackers) {
        int n=0;
        for(var e:state().teams.entrySet()) if(e.getValue()==attackers && !state().out.contains(e.getKey())) n++;
        return n;
    }

    static boolean shouldSave(boolean kit,double distance,int value) {
        var roomState=state();
        if(roomState.clock.phase!=PLANTED || roomState.solo || roomState.clock.tScore>=roomState.clock.target()-1 || roomState.clock.lastBeforeSwap()) return false;
        int ct=survivors(false),t=survivors(true);
        return ct==1 && BotTactics.save(DemoC4.ticksLeft(),kit,distance,ct,t,value);
    }
    static int resultTicks() {return state().clock.phase==RESULT?state().clock.remaining:0;}
    static boolean resultPhase() {return state().clock.phase==RESULT;}
    static boolean botCombat() {return (!ffa() || state().clock.phase==LIVE) && running() && !paused() && state().clock.combat(state().solo);}
    static boolean botPlay() {return !paused() && (state().clock.phase==LIVE || state().clock.phase==PLANTED);}
    static void botDeath(UUID id,UUID killer,net.minecraft.world.item.ItemStack gun) {
        var roomState=state();
        if(!botCombat() || !roomState.out.add(id)) return;
        roomState.changed=true;
        var body=Guards.body(id);
        if(body!=null) {
            boolean attack=Boolean.TRUE.equals(roomState.teams.get(id));
            boolean seen=TeamRadar.died(roomState.level.players(),body,attack);
            var origin=Guards.body(killer);
            Vec3 source=origin!=null?origin.position():null;
            if(source==null && killer!=null) {
                var kp=roomState.level.getPlayerByUUID(killer);
                if(kp!=null) source=kp.position();
            }
            RoundBodies.died(roomState.level,body,attack,source,seen);
            Guards.alertNear(roomState.level,body.position(),attack,source);
        }
        if(roomState.clock.phase==RESULT) return;
        if(killer!=null) {
            Director.cut(roomState.teams.get(id),killer);
            reinforce(killer,id,Guards.body(id));
            roomState.kills.merge(killer,1,Integer::sum);
            String weapon=DamageReport.last(id);
            if(weapon.isEmpty()) weapon=RoundLoot.blade(gun)?"knife":BehaviorLog.item(gun);
            income(killer,Shop.killReward(weapon),"击败敌人");
            sendFrag(killer,id,weapon);
        }
        DamageReport.death(killer,id);
        roomState.stats.death(id,killer);
        roomState.events.death(id,killer,roomState.level.getGameTime(),false,roomState.teams);
        roomState.changed=true;
    }
    public static boolean usesKillFeed(ServerPlayer p) {
        return botPlay() && !state().solo && (enrolled(p) || watchingArena(p));
    }

    static void sendFrag(UUID killer,UUID victim,String weapon) {
        sendFrag(killer,victim,weapon,false,0);
    }
    static void sendFrag(UUID killer,UUID victim,String weapon,boolean revenge,int ended) {
        var roomState=state();
        Guards.wonDuel(killer);
        var tag=new CompoundTag();
        tag.putString("overlay","frag");
        tag.putUUID("victimId",victim);
        if(ffa()) {
            tag.putUUID("killerId",killer);
            tag.putInt("ffaDeath",roomState.stats.row(victim).deaths);
            tag.putInt("ffaStreak",roomState.ffa.rules.streak(killer));
            if(revenge) tag.putBoolean("ffaRevenge",true);
            if(ended>=3) tag.putInt("ffaEnded",ended);
        }
        tag.putString("killer",roomState.names.getOrDefault(killer,"AI"));
        tag.putString("victim",roomState.names.getOrDefault(victim,"AI"));
        tag.putBoolean("attack",Boolean.TRUE.equals(roomState.teams.get(killer)));
        tag.putString("gun",weapon);
        var shooter=player(killer);
        Shop.putIcon(tag,"",weapon,shooter==null?null:KnifeLoadout.icon(shooter.getMainHandItem()));
        for(var p:roomState.level.players()) if(usesKillFeed(p))
            ArenaPackets.send(p,new ArenaPackets.Radar(tag));
    }
    static void botHit(UUID from,UUID to,float hp) {
        if(botPlay() && hp>0) {
            if(Guards.body(from) instanceof Guards.Guard g) g.hits++;
            state().stats.hit(from,to,hp*5);
            state().events.hit(from,to,hp);
        }
    }
    static void botDefused(UUID id) {state().defuserId=id; state().defuseTicks=DemoC4.ticksLeft();}
    public static void planted(ServerPlayer p) { planted(p.serverLevel(),p.getUUID()); }
    static void planted(ServerLevel world, UUID planter) {
        var roomState=state();
        boolean late=roomState.clock.phase==RESULT;
        if(running()) BehaviorLog.event(player(planter),"planted","");
        roomState.clock.plant();
        if(running() && !late) {
            music(Cue.PLANTED);
            var at=BlockPos.containing(DemoC4.center());
            var a=roomState.arena.getIntArray("a");
            var b=roomState.arena.getIntArray("b");
            if(!roomState.solo && a.length==6 && b.length==6) {
                boolean first=Arena.inside(a,at,false),second=Arena.inside(b,at,false);
                if(first!=second) Guards.state().tactics.plant(first?BotTactics.Side.A:BotTactics.Side.B);
            }
        }
        roomState.changed=true;
        if (running()) { roomState.cleanPlant=roomState.out.isEmpty(); roomState.planterId=planter; income(roomState.planterId,300,"安放炸弹"); RoundLoot.consume(); }
        if(late) {
            PixelStrike.LOGGER.info("Post-win plant round={} remaining={} bot={}",roomState.clock.ctScore+roomState.clock.tScore,roomState.clock.remaining,Guards.isBot(planter));
            return;
        }
        announce(world,new Notice(ui("planted"),ui("seconds",ObjectiveTime.seconds(DemoC4.ticksLeft())),
                50,Kind.OBJECTIVE,Team.T,null));
    }

    public static void finished(ServerLevel world, boolean defused) {
        if (!running()) {
            announce(world,new Notice(ui(defused ? "defused" : "exploded"),Component.empty(),50,Kind.OBJECTIVE,defused ? Team.CT : Team.T,null));
            return;
        }
        if (state().clock.phase==PLANTED) {
            state().clock.decide(defused ? DEFUSED : EXPLODED);
            signal();
        }
    }

    private static void signal() {
        var roomState=state();
        BehaviorLog.result(roomState.clock,roomState.level);
        if(roomState.clock.result!=CT_OUT) RoundLoot.consume();
        if(halftime()) for(var p:roomState.level.players()) if(enrolled(p)) {
            roomState.halfPositions.put(p.getUUID(),p.position());
            p.stopUsingItem();
            p.setDeltaMovement(Vec3.ZERO);
        }
        PixelStrike.LOGGER.info("{} round={} kills={} eliminated={} bots={} slot={}",status(),roomState.clock.tScore+roomState.clock.ctScore,
                roomState.kills.values().stream().mapToInt(Integer::intValue).sum(),roomState.out.size(),Guards.state().ids.size(),Arena.get(roomState.level).selected);
        boolean t = roomState.clock.result==EXPLODED || roomState.clock.result==CT_OUT;
        int ctKills=roomState.kills.entrySet().stream().filter(e->Boolean.FALSE.equals(roomState.teams.get(e.getKey())))
                .mapToInt(Map.Entry::getValue).sum();
        for (var id:roomState.spawns.keySet()) {
            boolean attack=roomState.solo || Boolean.TRUE.equals(roomState.teams.get(id));
            Shop.finish(id,roomState.clock.won(roomState.solo,attack),roomState.clock.result,attack,!roomState.out.contains(id),ctKills);
        }
        var mvp=award(t);
        roomState.anthem=mvp==null ? null : mvp.kit();
        if(roomState.anthem!=null) roomState.anthemCounts.merge(roomState.anthem,1,Integer::sum);
        var fact=highlight();
        char icon=switch(roomState.clock.result) {
            case TIME -> 'H';
            case CT_OUT -> 'T';
            case T_OUT -> 'C';
            case EXPLODED -> 'B';
            case DEFUSED -> 'D';
            default -> throw new IllegalStateException();
        };
        roomState.stats.finish(icon,mvp==null ? null : mvp.id());
        if(!roomState.solo) MatchArchive.round(roomState.stats,roomState.spawns.keySet());
        if(roomState.clock.draw()) {
            // Keep the last round's stats and MVP, but neither team lost the match.
            var draw=new Notice(ui("draw"),Component.literal("CT  "+roomState.clock.ctScore+"  :  "+roomState.clock.tScore+"  T"),
                    RoundClock.END,Kind.PHASE,Team.NONE,mvp,icon);
            for(var p:roomState.level.players()) if(enrolled(p) || watchingArena(p)) draw.send(p);
            roomState.changed=true;
            Guards.afterRound(roomState.teams,roomState.solo,roomState.clock);
            return;
        }
        for(var p:roomState.level.players()) if(watchingArena(p))
            new Notice(ui(t?"t_win":"ct_win"),Component.literal("CT  "+roomState.clock.ctScore+"  :  "+roomState.clock.tScore+"  T"),
                    roomState.clock.finished()?RoundClock.END:130,Kind.WIN,t?Team.T:Team.CT,mvp,icon).send(p);
        roomState.changed=true;
        for (UUID id : roomState.spawns.keySet()) {
            var p = player(id);
            if (!enrolled(p)) continue;
            boolean ownT=roomState.solo ? t : roomState.teams.get(id);
            boolean won=roomState.clock.won(roomState.solo,ownT);
            var title=ui(won ? "win" : "loss");
            Component detail=fact;
            if (roomState.clock.finished()) {
                if (!roomState.solo) title=ui(won ? "match_win" : "match_loss");
                detail=Component.literal("CT  "+roomState.clock.ctScore+"  :  "+roomState.clock.tScore+"  T");
            }
            new Notice(title,detail,roomState.clock.finished() ? RoundClock.END : 130,roomState.solo ? Kind.SOLO : won ? Kind.WIN : Kind.LOSS,
                    ownT ? Team.T : Team.CT,mvp,icon).send(p);
            if(roomState.anthem!=null && MusicKit.selected(p)==Soundtrack.NEVADA) MusicKit.stop(p);
            else MusicKit.play(p,won ? Cue.WIN : Cue.LOSS);
        }
        Guards.afterRound(roomState.teams,roomState.solo,roomState.clock);
    }

    private static boolean restoreStep() {
        var roomState=state();
        if(!roomState.restoring) {
            RoundUtility.clear(roomState.level);
            RoundBodies.clear();
            Defuse.clearModel();
            ExplosionEngine.clearFlyingDisplays(roomState.level);
            GlassRound.restore(roomState.level);
            roomState.restoring=true;
        }
        return BlockSnapshot.restoreBatch(roomState.level,256,System.nanoTime()+3_000_000L);
    }

    private static void restore() {
        Defuse.clearModel();
        ExplosionEngine.clearFlyingDisplays(state().level);
        BlockSnapshot.restore(state().level);
    }

    public static void tick() {
        var roomState=state();
        if (!running()) { updateBar(0,0); return; }
        if(ffa()) {roomState.ffa.tick();return;}
        RoundBodies.tick(roomState.level);
        if(!roomState.clock.finished() && (roomState.teamA.active() || roomState.teamB.active())) {
            boolean sideA=!roomState.clock.switched();
            long now=roomState.level.getGameTime();
            if(updateSurrender(roomState.teamA,sideA,now)) finishSurrender(sideA);
            else if(updateSurrender(roomState.teamB,!sideA,now)) finishSurrender(!sideA);
        }
        if(botPlay()) for(var id:roomState.spawns.keySet()) if(!roomState.out.contains(id))
            Director.remember(Guards.isBot(id)?Guards.body(id):player(id));
        for(var p:roomState.level.players()) if(enrolled(p)) {
            var food=p.getFoodData();
            food.setFoodLevel(20);
            food.setExhaustion(0);
            food.setSaturation(0);
        }
        observers();
        spectators();
        BotChunks.tick(roomState.level);
        if (paused()) { pauseTick(); return; }
        RoundUtility.tick(roomState.level);
        if(roomState.clock.phase==LIVE && !roomState.solo) Guards.direct(roomState.level,roomState.clock.remaining);
        BehaviorLog.sample(roomState.level,roomState.clock);
        int t=0,ct=0;
        boolean ready=true;
        for (var entry:roomState.spawns.entrySet()) {
            if(Guards.state().ids.contains(entry.getKey())) {
                if(Guards.alive(entry.getKey())) {
                    if(roomState.teams.get(entry.getKey())) t++; else ct++;
                } else if(roomState.clock.phase!=RESULT) roomState.changed|=roomState.out.add(entry.getKey());
                continue;
            }
            var p = player(entry.getKey());
            if(roomState.watching.containsKey(entry.getKey()) && enrolled(p) && p.isAlive()) continue;
            // A mode change by another mod is not a death. Never add it to out.
            if(enrolled(p) && p.isAlive() && (p.isSpectator() || !roomState.solo && p.isCreative()) && !roomState.out.contains(entry.getKey())) {
                p.setCamera(p);
                p.setGameMode(roomState.playModes.getOrDefault(entry.getKey(),net.minecraft.world.level.GameType.SURVIVAL));
                ArenaPackets.send(p,new ArenaPackets.Watch(-2));
            }
            if (!enrolled(p) || !p.isAlive()) {
                if(roomState.clock.phase!=READY || !roomState.pause.absent(entry.getKey())) roomState.changed |= roomState.out.add(entry.getKey());
                if(!roomState.pause.absent(entry.getKey())) ready=false;
                continue;
            }
            if(!p.isUsingItem() && p.containerMenu==p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty() && roomState.level.getGameTime()%5==0) RoundLoot.arrange(p);
            var inventory=p.getInventory();
            for(int slot=0;slot<inventory.getContainerSize();slot++) MatchSupply.tick(inventory.getItem(slot));
            if(halftime()) {
                var anchor=roomState.halfPositions.computeIfAbsent(p.getUUID(),id->p.position());
                if(p.position().distanceToSqr(anchor)>.0001) p.teleportTo(anchor.x,anchor.y,anchor.z);
                p.setDeltaMovement(Vec3.ZERO);
                p.stopUsingItem();
            }
            if (roomState.clock.phase==READY) {
                Vec3 start = entry.getValue().pos();
                if (p.position().distanceToSqr(start)>0.01) p.teleportTo(start.x,start.y,start.z);
            }
            if (roomState.out.contains(p.getUUID())) continue;
            if (roomState.arena.contains("bounds") && (roomState.clock.phase==LIVE || roomState.clock.phase==PLANTED)) {
                if (!Arena.inside(roomState.arena.getIntArray("bounds"),p.blockPosition(),true)) {
                    Vec3 last=roomState.previous.get(p.getUUID());
                    p.teleportTo(last.x,last.y,last.z);
                } else roomState.previous.put(p.getUUID(),p.position());
            }
            if (Boolean.TRUE.equals(roomState.teams.get(p.getUUID()))) t++; else ct++;
        }
        if (roomState.solo && (!ready || !roomState.out.isEmpty()) && roomState.clock.phase==LIVE) {
            roomState.clock.decide(T_OUT);
            signal();
        }
        var was = roomState.clock.phase;
        roomState.clock.tick(roomState.solo,t,ct);
        if (was!=roomState.clock.phase) roomState.changed=true;
        if (was==READY && roomState.clock.phase==LIVE) {
            // Freeze time, shopping and a technical pause all show the previous exchanges.
            DamageReport.clear();
            for(var id:roomState.spawns.keySet()) if(roomState.pause.absent(id)) roomState.out.add(id);
            roomState.events.begin(roomState.level.getGameTime());
            announce(roomState.level,new Notice(ui("start"),Component.empty(),25));
            music(Cue.ACTION);
        }
        if(roomState.clock.phase==LIVE && roomState.clock.remaining==200) music(Cue.ROUND_TEN);
        if(roomState.clock.phase==PLANTED && DemoC4.ticksLeft()==200) music(Cue.BOMB_TEN);
        if(roomState.clock.phase==RESULT) {
            int age=RoundClock.END-roomState.clock.remaining;
            if(age==14 && roomState.anthem!=null) for(var listener:roomState.level.players()) if(enrolled(listener) || watchingArena(listener))
                MusicKit.anthem(listener,roomState.anthem,roomState.anthemCounts.get(roomState.anthem)%2==0);
            if(age==30) showAce();
            if(age==124 && roomState.clock.finished()) for(var listener:roomState.level.players())
                if(enrolled(listener) && MusicKit.selected(listener)==Soundtrack.WINDWARD) MusicKit.play(listener,Cue.FINAL);
        }
        if (was!=RESULT && roomState.clock.phase==RESULT) {
            if (DemoC4.isActive() && roomState.clock.result!=CT_OUT) DemoC4.cancel();
            signal();
        } else if (roomState.clock.phase==RESULT && roomState.clock.remaining==0) {
            if(!roomState.restored) {
                roomState.restored=restoreStep();
                if(!roomState.restored) {updateBar(t,ct);return;}
            }
            if (roomState.clock.finished()) {
                stop();
                return;
            }
            if (ready) {
                if(!begin()) return;
                updateBar(roomState.solo ? 0 : count(true),roomState.solo ? 0 : count(false));
                syncBoard();
                return;
            }
        }
        if (roomState.changed || roomState.level.getGameTime()%10==0) Shop.syncAll(roomState.level);
        updateBar(t,ct);
        syncBoard();
        if(roomState.level.getGameTime()%4==0) syncRadar();
    }

    private static void syncRadar() {
        var roomState=state();
        var audience=roomState.level.players().stream().filter(RoundDemo::enrolled).toList();
        var alive=audience.stream().filter(p->p.isAlive() && !roomState.out.contains(p.getUUID())).toList();
        TeamRadar.send(roomState.arena,audience,alive,roomState.teams,roomState.solo,DemoC4.isActive(),roomState.clock.plantWindow(roomState.solo),roomState.clock.tScore+roomState.clock.ctScore);
    }

    public static void stopFromMenu(ServerPlayer operator) {
        if(!running() || !operator.hasPermissions(2)) return;
        // Snapshot the roster before reset() clears it. Send after the camera,
        // shop and HUD reset so they cannot obscure the acknowledgement.
        var recipients=state().level.players().stream().filter(p->enrolled(p)
                && !p.getUUID().equals(operator.getUUID())).toList();
        stop();
        var notice=new CompoundTag();
        notice.putString("msg","close");
        notice.putBoolean("terminated",true);
        var menu=new ArenaPackets.Menu(notice);
        for(var p:recipients) ArenaPackets.send(p,menu);
    }

    public static int stop() {
        var roomState=state();
        if (running()) {
            for (var p:roomState.level.players()) if (enrolled(p)) {
                if(roomState.clock.finished() && roomState.clock.remaining==0 && MusicKit.selected(p)!=Soundtrack.WINDWARD) MusicKit.play(p,Cue.FINAL);
                else MusicKit.stop(p);
                ArenaPackets.send(p,new ArenaPackets.Watch(-2));
                MatchBoard.EMPTY.send(p);
                ArenaPackets.send(p,new ArenaPackets.Radar(new CompoundTag()));
            }
            announce(roomState.level,new Notice(Component.empty(),Component.empty(),0));
            DemoC4.cancel();
            if (!roomState.restored) restore();
        }
        reset();
        return 1;
    }

    public static void reset() {
        var roomState=state();
        roomState.ffa=null;
        RoundBodies.clear();
        roomState.teamA.clear();
        roomState.teamB.clear();
        RoundUtility.clear(roomState.level);
        Director.clear();
        if(roomState.level!=null) for(var id:List.copyOf(roomState.viewers)) {
            var p=player(id);
            if(p!=null) endBroadcast(p);
        }
        roomState.viewers.clear();
        roomState.broadcasts.clear();
        BehaviorLog.finish();
        releaseViews();
        roomState.pause=new MatchPause(); roomState.halfPositions.clear();
        roomState.anthem=null;
        roomState.anthemCounts.clear();
        MusicKit.clearMatch(roomState.level);
        Shop.clear(roomState.level);
        RoundLoot.clear();
        if(roomState.level!=null) for(var p:roomState.level.players()) if(roomState.spawns.containsKey(p.getUUID())) RoundLoot.unlock(p);
        clearBar();
        roomState.arena=new CompoundTag(); roomState.spawnPoints=new CompoundTag(); roomState.available=SpawnPoints.EMPTY; roomState.previous.clear();
        DamageReport.clear();
        TeamRadar.clear();
        roomState.stats=new MatchStats();
        roomState.events=new RoundFacts();
        roomState.aceEgg=new AceEasterEgg();
        Guards.clear();
        Guards.forgetAngles();
        Guards.resetMinds();
        roomState.playModes.clear();
        if(roomState.level==null || !Rooms.instance(roomState.level)) Guards.state().ids.clear();
        roomState.seats=new UUID[MatchSeats.PAGE];
        roomState.tLimit=roomState.ctLimit=MatchSeats.COMPETITIVE;
        roomState.casualMode=null;
        roomState.teams.clear(); roomState.spawns.clear(); roomState.afterHalf.clear(); roomState.out.clear();
        if(roomState.level!=null) for(var p:roomState.level.players()) restoreMode(p);
        roomState.names.clear(); roomState.carrierKills.clear(); roomState.kills.clear(); roomState.planterId=roomState.defuserId=null;
        var previousLevel=roomState.level;
        roomState.level=null;
        roomState.clock=new RoundClock();
        Rooms.finished(previousLevel);
    }

    public static String status() {
        var roomState=state();
        int seconds = ((roomState.clock.phase==PLANTED ? DemoC4.ticksLeft() : roomState.clock.remaining)+19)/20;
        return roomState.clock.phase+" "+seconds+"s  T "+roomState.clock.tScore+" : "+roomState.clock.ctScore+" CT  "+roomState.clock.result;
    }
    private RoundDemo(){}
}
