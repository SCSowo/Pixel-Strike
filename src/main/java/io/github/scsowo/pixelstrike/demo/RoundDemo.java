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
    private static CompoundTag spawnPoints=new CompoundTag();
    private static SpawnPoints available=SpawnPoints.EMPTY;
    private static final Map<UUID, Boolean> teams = new LinkedHashMap<>();
    private static final Map<UUID, Spawn> spawns = new LinkedHashMap<>();
    private static final Map<UUID,Spawn> afterHalf = new LinkedHashMap<>();
    private static final Set<UUID> out = new HashSet<>();
    private static RoundClock clock = new RoundClock();
    private static final SurrenderVote teamA=new SurrenderVote(),teamB=new SurrenderVote();
    private static ServerLevel level;
    private static boolean solo, restored, restoring;
    private static CompoundTag arena=new CompoundTag();
    private static final Map<UUID,Vec3> previous=new HashMap<>();
    public static String team(ServerPlayer p) {
        Boolean t=teams.get(p.getUUID());
        return t==null ? "-" : t ? "T" : "CT";
    }
    public static int count(boolean t) { return (int)teams.values().stream().filter(v->v==t).count(); }
    private static UUID[] seats=new UUID[MatchSeats.PAGE];
    private static int tLimit=MatchSeats.COMPETITIVE,ctLimit=MatchSeats.COMPETITIVE;
    public static int limit(boolean t) {return t?tLimit:ctLimit;}
    public static int teamSize() {return seats.length/2;}
    // Before an explicit selection, keep the legacy capacity-based room label.
    private static Boolean casualMode;
    public static boolean casual() {return casualMode!=null?casualMode:teamSize()==MatchSeats.CASUAL;}
    public static void selectMode(boolean casual) {if(!running()) casualMode=casual;}
    public static boolean teamSize(int size) {
        return limits(size,size);
    }
    public static boolean limits(int t,int ct) {
        if(running()) return false;
        var next=MatchSeats.resize(seats,t,ct);
        if(next==null) return false;
        seats=next;
        tLimit=t;
        ctLimit=ct;
        return true;
    }
    public static UUID seat(int i) {
        return seats[i];
    }
    public static void withdraw(ServerPlayer p) {
        if(running()) return;
        teams.remove(p.getUUID());
        for(int i=0;i<seats.length;i++) if(p.getUUID().equals(seats[i])) seats[i]=null;
    }
    public static boolean move(ServerPlayer p,int i) {
        if(running() || !MatchSeats.allowed(i,tLimit,ctLimit) || seats[i]!=null) return false;
        withdraw(p);
        seats[i]=p.getUUID();
        teams.put(seats[i],MatchSeats.attacker(i));
        return true;
    }
    public static void bot(int i,boolean add) {
        if(running() || !MatchSeats.allowed(i,tLimit,ctLimit)) return;
        if(add && seats[i]==null) {
            seats[i]=UUID.randomUUID();
            Guards.roster.add(seats[i]);
            teams.put(seats[i],MatchSeats.attacker(i));
        } else if(!add && Guards.ids.remove(seats[i])) {
            teams.remove(seats[i]);
            seats[i]=null;
        }
    }
    public static void editBot(String key,int level) {
        if(running()) return;
        if(level!=-1) {Guards.roster.setSkill(key,level);return;}
        UUID id=Guards.roster.find(key);
        if(id!=null) for(int i=0;i<seats.length;i++) if(id.equals(seats[i])) {
            bot(i,false);
            return;
        }
    }
    public static boolean nameBots(ServerPlayer op,String action,String value) {
        if(running() || !op.hasPermissions(2) || value.length()<32) return false;
        String key=value.substring(0,32),name=value.substring(32);
        if(action.equals("botName")) return Guards.roster.rename(key,name);
        var lineup=action.equals("botPro")?BotRoster.lineups(
                io.github.scsowo.pixelstrike.Config.BOT_PRO_TEAMS.get()).get(name):null;
        var players=new ArrayList<String>();
        for(var id:seats) if(id!=null && !Guards.isBot(id)) {
            var p=op.getServer().getPlayerList().getPlayer(id);
            if(p!=null) players.add(p.getGameProfile().getName());
        }
        return Guards.roster.assign(seats,key,action,lineup,players);
    }
    public static boolean editProfile(ServerPlayer op,String action,String value) {
        if(running() || !op.hasPermissions(2)) return false;
        String[] parts=value.split(":",3);
        if(parts.length!=3 || !(parts[0].equals("t") || parts[0].equals("ct"))) return false;
        int revision;
        try {revision=Integer.parseInt(parts[1]);}
        catch(NumberFormatException invalid) {return false;}
        return BotProfiles.get(op.serverLevel()).edit(action,parts[2],revision,parts[0].equals("t"),Guards.roster,seats);
    }
    public static void swap() {
        if(!running()) switchTeams();
    }
    private static void switchTeams() {
        MatchSeats.swap(seats);
        int previous=tLimit;tLimit=ctLimit;ctLimit=previous;
        teams.replaceAll((id,t)->!t);
    }
    static boolean arenaGlass(ServerLevel world,BlockPos pos) {
        return running() && world==level && (!arena.contains("bounds")
                || Arena.inside(arena.getIntArray("bounds"),pos,true));
    }
    public static boolean protectedAt(ServerPlayer p,BlockPos pos) {
        return participant(p) || arena.contains("bounds") && arenaGlass(p.serverLevel(),pos);
    }
    public static boolean atSite(BlockPos pos) {
        return !running() || arena.isEmpty() || Arena.inside(arena.getIntArray("a"),pos,false)
                || Arena.inside(arena.getIntArray("b"),pos,false);
    }
    private static final Map<UUID,String> names = new HashMap<>();
    private static final Map<UUID,Integer> kills = new LinkedHashMap<>();
    private static UUID planterId, defuserId;
    private static final Map<UUID,Integer> carrierKills=new LinkedHashMap<>();
    private static boolean cleanPlant, clutchDefuse;
    private static int defuseTicks;

    private static MatchStats stats=new MatchStats();
    private static RoundFacts events=new RoundFacts();
    private static AceEasterEgg aceEgg=new AceEasterEgg();

    static void attempt(ServerPlayer p) {
        if (running() && inPlay(p)) events.defuseAttempt(p.getUUID());
    }
    public static void jump(ServerPlayer p) {
        BehaviorLog.event(p,"jump","");
        if (running() && inPlay(p)) events.jump(p.getUUID());
    }
    public static void fall(ServerPlayer p,float amount) {
        if (running() && inPlay(p)) events.fall(p.getUUID(),amount);
    }
    private static boolean changed;
    private static Soundtrack anthem;
    private static final Map<Soundtrack,Integer> anthemCounts=new EnumMap<>(Soundtrack.class);
    private static void music(Cue cue) {
        for(var p:level.players()) if(enrolled(p)) MusicKit.play(p,cue);
    }
    private static MatchPause pause=new MatchPause();
    public static boolean paused() { return pause.active(); }

    private static boolean voter(ServerPlayer p) {
        // The dead use spectator mode too. Membership, not game mode, decides who can vote.
        return !solo && !clock.finished() && participant(p) && teams.containsKey(p.getUUID())
                && !pause.absent(p.getUUID()) && !Guards.isBot(p.getUUID())
                && !(p instanceof net.minecraftforge.common.util.FakePlayer);
    }
    private static SurrenderVote ballot(boolean attack) {
        return attack!=clock.switched()?teamA:teamB;
    }
    private static Set<UUID> voters(boolean attack) {
        var ids=new HashSet<UUID>();
        for(var p:level.players()) if(voter(p) && attacker(p)==attack) ids.add(p.getUUID());
        return ids;
    }
    public static void describeSurrender(ServerPlayer p,CompoundTag menu) {
        if(!voter(p)) return;
        var vote=ballot(attacker(p));
        var view=vote.view(p.getUUID(),level.getGameTime());
        menu.putInt("surrenderId",vote.revision());
        menu.putInt("surrenderNeed",view==null?SurrenderVote.required(voters(attacker(p)).size()):view.need());
        if(view!=null) {
            menu.putInt("surrenderTime",ObjectiveTime.seconds(view.ticks()));
            menu.putInt("surrenderYes",view.yes());
            menu.putBoolean("surrenderVoted",view.voted());
        }
    }

    private static void surrenderHud(ServerPlayer p,CompoundTag tag) {
        if(!(teamA.active() || teamB.active()) || !voter(p)) return;
        var view=ballot(attacker(p)).view(p.getUUID(),level.getGameTime());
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
        long now=level.getGameTime();
        if(!vote.cast(p.getUUID(),online,now,revision,action)) return;
        if(vote.update(online,now)) finishSurrender(attack);
        else changed=true;
    }

    // Disconnects, reconnects and votes mark the next Store sync dirty. Check the
    // deadline even between regular HUD snapshots so an expired ballot disappears immediately.
    private static boolean updateSurrender(SurrenderVote vote,boolean attack,long now) {
        if(!vote.active() || (!changed && now%10!=0 && vote.remaining(now)>0)) return false;
        if(vote.update(voters(attack),now)) return true;
        if(!vote.active()) changed=true;
        return false;
    }

    private static void finishSurrender(boolean attack) {
        if(!clock.surrender(attack)) return;
        teamA.clear();
        teamB.clear();
        pause=new MatchPause();
        anthem=null;
        aceEgg.take();
        DemoC4.cancel();
        RoundUtility.clear(level);
        ObjectiveAction.clear();
        RoundLoot.consume();
        BehaviorLog.result(clock,level);
        var detail=Component.literal((attack?"T":"CT")+"  ").append(Component.translatable("pixelstrike.menu.surrender"));
        var close=new CompoundTag();
        close.putString("msg","close");
        for(var p:level.players()) {
            if(enrolled(p)) {
                p.stopUsingItem();
                ArenaPackets.send(p,new ArenaPackets.Menu(close));
                boolean won=clock.won(false,attacker(p));
                new Notice(ui(won?"match_win":"match_loss"),won?detail:ui("surrender_loss"),RoundClock.END,won?Kind.WIN:Kind.LOSS,
                        attacker(p)?Team.T:Team.CT,null).send(p);
                MusicKit.play(p,won?Cue.WIN:Cue.LOSS);
            } else if(watchingArena(p)) {
                new Notice(ui(attack?"ct_win":"t_win"),detail,RoundClock.END,Kind.WIN,attack?Team.CT:Team.T,null).send(p);
            }
        }
        // Use the regular final board, archive and restore path without awarding an extra round or MVP.
        changed=true;
        Shop.syncAll(level);
        syncBoard();
    }

    // The death camera returns to the in-match mode. The lobby mode must also survive offline stops.
    private static final Map<UUID,GameType> playModes=new HashMap<>();
    private static final String ORIGINAL_MODE="pixelstrike:original_game_mode";
    private static boolean enterMatchMode(ServerPlayer player) {
        var original=player.gameMode.getGameModeForPlayer();
        var mode=solo && original!=GameType.SPECTATOR?original:GameType.ADVENTURE;
        if(original!=mode) {
            player.setCamera(player);
            if(!player.setGameMode(mode)) return false;
            var root=player.getPersistentData();
            var saved=root.getCompound(Player.PERSISTED_NBT_TAG);
            saved.putInt(ORIGINAL_MODE,original.getId());
            root.put(Player.PERSISTED_NBT_TAG,saved);
        }
        playModes.put(player.getUUID(),mode);
        return true;
    }
    private static void restoreMode(ServerPlayer player) {
        var saved=player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if(!saved.contains(ORIGINAL_MODE)) return;
        var original=GameType.byId(saved.getInt(ORIGINAL_MODE));
        if(player.gameMode.getGameModeForPlayer()==original || player.setGameMode(original))
            saved.remove(ORIGINAL_MODE);
    }
    public static boolean blockManualSpectator(ServerPlayer p) {
        return participant(p) && !out.contains(p.getUUID());
    }
    private static final String MODE="pixelstrike:watch_mode";
    private static final Map<UUID,UUID> watching=new HashMap<>();
    private static final Map<UUID,Integer> steps=new HashMap<>();
    // Watch packet: -1 auto-respawn, -2 release, 0 no surviving teammate.
    public static void deathView(ServerPlayer p) {
        if(participant(p)) ArenaPackets.send(p,new ArenaPackets.Watch(-1));
    }
    public static void cycle(ServerPlayer p,int direction) {
        if(participant(p) && out.contains(p.getUUID()) && p.isSpectator())
            steps.put(p.getUUID(),Integer.signum(direction));
    }
    public static void exitWatch(ServerPlayer p) {
        var id=p.getUUID();
        watching.remove(id);
        Director.resetViewer(id);
        steps.remove(id);
        var data=p.getPersistentData();
        if(!data.contains(MODE)) return;
        p.setCamera(p);
        var spawn=spawns.get(id);
        if(spawn!=null && p.serverLevel()==level) {
            p.teleportTo(level,spawn.pos().x,spawn.pos().y,spawn.pos().z,spawn.yaw(),spawn.pitch());
            p.connection.resetPosition();
        }
        var restore=net.minecraft.world.level.GameType.byId(data.getInt(MODE));
        if(restore==net.minecraft.world.level.GameType.SPECTATOR)
            restore=playModes.getOrDefault(id,net.minecraft.world.level.GameType.SURVIVAL);
        p.setGameMode(restore);
        data.remove(MODE);
        ArenaPackets.send(p,new ArenaPackets.Watch(-2));
    }
    private static void observers() {
        if(out.isEmpty()) return;
        var alive=new HashSet<UUID>();
        for(var id:spawns.keySet()) {
            var p=player(id);
            if(Guards.alive(id)) alive.add(id);
            if(!out.contains(id) && enrolled(p) && p.isAlive() && !p.isSpectator()) alive.add(id);
        }
        for(var id:List.copyOf(out)) {
            var p=player(id);
            if(!enrolled(p)) continue;
            if(!p.isAlive()) {
                if(level.getGameTime()%10==0) deathView(p);
                continue;
            }
            var data=p.getPersistentData();
            if(!data.contains(MODE)) data.putInt(MODE,playModes.getOrDefault(id,p.gameMode.getGameModeForPlayer()).getId());
            if(!p.isSpectator()) p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            UUID next=WatchRules.choose(id,watching.get(id),steps.getOrDefault(id,0),teams,alive);
            steps.remove(id);
            var target=next==null?p:Guards.isBot(next)?Guards.body(next):player(next);
            boolean update=!watching.containsKey(id) || !Objects.equals(watching.get(id),next) || p.getCamera()!=target;
            if(p.getCamera()!=target) p.setCamera(target);
            if(next==null) {
                Director.focus(p,teams.get(id),spawns.get(id).pos());
            } else Director.resetViewer(id);
            p.setDeltaMovement(Vec3.ZERO);
            watching.put(id,next);
            if(next!=null) WatchFrame.send(p,target,false,update);
            else if(update || level.getGameTime()%10==0) ArenaPackets.send(p,new ArenaPackets.Watch(0));
        }
    }
    private static void releaseViews() {
        for(var id:List.copyOf(watching.keySet())) {
            var p=player(id);
            if(p!=null) exitWatch(p);
        }
        WatchFrame.clear();
        watching.clear();
        steps.clear();
    }

    public static void disconnect(ServerPlayer p) {
        exitWatch(p);
        if (!participant(p) || clock.finished()) {
            RoundLoot.disconnect(p);
            withdraw(p);
            leave(p);
            return;
        }
        if(solo) {
            previous.put(p.getUUID(),p.position());
            pause.soloDisconnect(p.getUUID());
            Defuse.leave(p);
            changed=true;
            return;
        }
        boolean before=paused();
        pause.disconnect(p.getUUID(),attacker(p),clock.switched(),clock.phase);
        if(!before && paused()) for(var listener:level.players())
            if(listener!=p && enrolled(listener)) MusicKit.stop(listener);
        RoundLoot.disconnect(p);
        if(clock.phase!=READY) {
            boolean newlyOut=out.add(p.getUUID());
            if(newlyOut && clock.phase!=RESULT) Shop.died(p);
        }
        Defuse.leave(p);
        changed=true;
    }

    public static void reconnect(ServerPlayer p) {
        Shop.forget(p);
        broadcasts.remove(p.connection);
        TeamRadar.forget(p);
        RoundUtility.forget(p);
        if(!participant(p) || !out.contains(p.getUUID())) exitWatch(p);
        else { watching.remove(p.getUUID()); changed=true; }
        if(!participant(p)) restoreMode(p);
        else if(!out.contains(p.getUUID())) p.setGameMode(playModes.get(p.getUUID()));
        if(participant(p) && pause.reconnect(p.getUUID())) {
            var id=p.getUUID();
            if(!solo && clock.phase==READY) {
                boolean missedStart=!previous.containsKey(id);
                out.remove(id);
                exitWatch(p);
                p.setGameMode(playModes.get(id));
                spawnPlayer(p,spawns.get(id));
                if(missedStart) Shop.prepare(p);
                RoundLoot.issuePending(p);
            }
            changed=true;
        }
    }

    private static void pauseTick() {
        for(var p:level.players()) if(enrolled(p) && !out.contains(p.getUUID())) {
            Vec3 pos=solo?previous.getOrDefault(p.getUUID(),p.position()):spawns.get(p.getUUID()).pos();
            if(p.position().distanceToSqr(pos)>.0001) p.teleportTo(pos.x,pos.y,pos.z);
            p.setDeltaMovement(Vec3.ZERO);
            p.stopUsingItem();
            if(!solo && p.containerMenu==p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty()
                    && level.getGameTime()%5==0) RoundLoot.arrange(p);
        }
        if(solo) {
            if(clock.phase==LIVE || clock.phase==PLANTED) events.pauseTick();
            pause.soloTick();
            if(!paused() && pause.absent(spawns.keySet().iterator().next())) {stop();return;}
        } else pause.tick();
        if(!paused()) {
            changed=true;
            if(DemoC4.isActive()) Defuse.sync();
            if(clock.phase==READY) music(Cue.READY);
        }
        if(changed || pause.left()%10==0) Shop.syncAll(level);
        // The round score and clock are frozen. Keep outlines alive (60 tick
        // expiry) without resending all rows on each pause timer update.
        if(changed || pause.left()%40==0) {
            changed=true;
            syncBoard();
        }
        if(level.getGameTime()%4==0) syncRadar();
        int t=0,ct=0;
        for(var e:teams.entrySet()) if(!out.contains(e.getKey())) {
            if(e.getValue()) t++; else ct++;
        }
        updateBar(t,ct);
    }

    record ShopAccess(boolean inZone,int ticks) {
        private static final ShopAccess CLOSED=new ShopAccess(false,0);
    }
    static ShopAccess shopAccess(ServerPlayer p) {
        if (!participant(p) || clock.finished() || !p.isAlive() || p.isSpectator() || out.contains(p.getUUID()))
            return ShopAccess.CLOSED;
        if (paused() && (solo || clock.phase!=READY)) return ShopAccess.CLOSED;
        boolean home=arena.isEmpty() ? p.position().distanceToSqr(spawns.get(p.getUUID()).pos())<=25
                : available.canBuy(arena,attacker(p)?"t":"ct",p.position());
        return home?new ShopAccess(true,Wallet.window(clock)):ShopAccess.CLOSED;
    }
    static int buyTime(ServerPlayer p) {return shopAccess(p).ticks();}
    static boolean soloMode() { return solo; }

    private static boolean enemy(ServerPlayer source,ServerPlayer victim) {
        return !solo && enrolled(source) && !teams.get(source.getUUID()).equals(teams.get(victim.getUUID()));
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
        return !solo && !id.equals(p.getUUID()) && !out.contains(id) && teams.containsKey(id)
                && teams.get(id).equals(teams.get(p.getUUID()));
    }
    static void radarClock(CompoundTag radar,boolean tv) {
        // At most 8/10 ticks between samples. HudCountdown stops extrapolating at 14.
        if(level.getGameTime()%(tv?10:8)!=0) return;
        boolean planted=DemoC4.isActive() && clock.phase!=RESULT;
        new HudClock(planted?DemoC4.ticksLeft():clock.remaining,timerTotal(planted),
                paused()?pause.left():0,paused()?(pause.waiting()?MatchPause.LIMIT:MatchPause.RESUME):0,
                tv?0:Wallet.window(clock)).write(radar);
    }

    static CompoundTag boardInfo(ServerPlayer viewer) {
        var info=new CompoundTag();
        MatchArchive.putMap(info,arena);
        boolean planted=DemoC4.isActive() && clock.phase!=RESULT;
        info.putInt("timerTicks",planted?DemoC4.ticksLeft():clock.remaining);
        info.putInt("timerTotal",timerTotal(planted));
        if(DemoC4.isActive() && (paused() || !enrolled(viewer))) info.putFloat("fuseFraction",(float)DemoC4.ticksLeft()/DemoC4.totalTicks());
        if(paused()) {
            info.putInt("pauseTicks",pause.left());
            info.putInt("pauseTotal",pause.waiting()?MatchPause.LIMIT:MatchPause.RESUME);
            if(pause.waiting()) info.putString("missingPlayer",names.getOrDefault(pause.first(),"?"));
        }
        if(bar!=null && enrolled(viewer)) {
            info.putUUID("matchBar",bar.getId());
            info.putBoolean("swapped",clock.switched());
        }
        MusicKit.selected(viewer).write(info);
        if(!solo) {
            Shop.lossLevels(info,teams);
            info.putInt("teamSize",teamSize());
        }
        info.put("cash",Shop.boardCash(teams,viewer.getUUID(),watchingArena(viewer)));
        return info;
    }

    static void report(ServerPlayer p,CompoundTag tag) {
        surrenderHud(p,tag);
        if(clock.phase==READY || clock.phase==RESULT || out.contains(p.getUUID()))
            tag.put("report",DamageReport.rows(p.getUUID()));
        if(clock.phase==READY) tag.putBoolean("previous",true);
    }
    public static void damage(ServerPlayer source,ServerPlayer victim,float amount) {
        if (running() && clock.phase!=RESULT && inPlay(victim) && enemy(source,victim)) {
            stats.hit(source.getUUID(),victim.getUUID(),amount*100f/Math.max(1,victim.getMaxHealth()));
            events.hit(source.getUUID(),victim.getUUID(),amount);
        }
    }

    private static void reinforce(UUID killer,UUID victim,net.minecraft.world.entity.Entity body) {
        if(!solo && clock.phase==LIVE && !paused() && body!=null
                && Boolean.TRUE.equals(teams.get(killer)) && Boolean.FALSE.equals(teams.get(victim)))
            Guards.reinforce(body.blockPosition());
    }
    public static void elimination(net.minecraft.world.entity.Entity source,ServerPlayer victim) {
        if (!running() || !inPlay(victim)) return;
        ServerPlayer killer=source instanceof ServerPlayer p?p:null;
        BehaviorLog.event(victim,"death","");
        boolean seen=TeamRadar.died(level.players(),victim,attacker(victim));
        RoundBodies.died(level,victim,attacker(victim),source==null?null:source.position(),seen);
        Shop.died(victim);
        if(clock.phase==LIVE && clock.remaining>200 || clock.phase==PLANTED && DemoC4.ticksLeft()>200)
            MusicKit.play(victim,Cue.DEATH);
        if(clock.phase==RESULT) return;
        UUID id=enemy(killer,victim) ? killer.getUUID() : Guards.id(source);
        if (id!=null) {
            Director.cut(teams.get(victim.getUUID()),id);
            reinforce(id,victim.getUUID(),victim);
            kills.merge(id,1,Integer::sum);
            String weapon=DamageReport.last(victim.getUUID());
            income(id,Shop.killReward(weapon),"击败敌人");
            sendFrag(id,victim.getUUID(),weapon);
            if (RoundLoot.carries(victim)) carrierKills.merge(id,1,Integer::sum);
        }
        if(id==null && killer!=victim && enrolled(killer) && !solo) income(killer.getUUID(),-300,"击败队友");
        events.death(victim.getUUID(),id,level.getGameTime(),Defuse.working(victim),teams);
        DamageReport.death(id,victim.getUUID());
        stats.death(victim.getUUID(),id);
        Guards.alertNear(level,victim.position(),Boolean.TRUE.equals(teams.get(victim.getUUID())),
                source!=null?source.position():null);
    }

    private static final Set<UUID> viewers=new HashSet<>();
    private static final Map<net.minecraft.server.network.ServerGamePacketListenerImpl,HudSnapshot> broadcasts=new WeakHashMap<>();
    static boolean watchingArena(ServerPlayer p) {
        return running() && !solo && !enrolled(p) && p.serverLevel()==level
                && Arena.inside(arena.getIntArray("bounds"),p.blockPosition(),true);
    }
    private static void endBroadcast(ServerPlayer p) {
        broadcasts.remove(p.connection);
        TeamRadar.forget(p);
        RoundUtility.forget(p);
        MatchBoard.EMPTY.send(p);
        ArenaPackets.send(p,new ArenaPackets.Radar(new CompoundTag()));
    }

    private static void broadcastView() {
        var audience=level.players().stream().filter(RoundDemo::watchingArena).toList();
        var current=new HashSet<UUID>();
        for(var p:audience) current.add(p.getUUID());
        for(var id:viewers) if(!current.contains(id)) {
            var p=player(id);
            if(p!=null && !enrolled(p)) endBroadcast(p);
        }
        if(!current.equals(viewers)) changed=true;
        viewers.clear();viewers.addAll(current);
        if(current.isEmpty()) return;
        var data=new CompoundTag();
        data.putString("overlay","tv");
        data.putString("map",arena.getString("name"));
        data.putBoolean("swapped",clock.switched());
        data.putBoolean("paused",paused());
        if(clock.phase==PLANTED) data.putInt("fuseSeconds",ObjectiveTime.seconds(DemoC4.totalTicks()));
        var dots=new net.minecraft.nbt.ListTag();
        // Keep lobby order even when TAB re-sorts by damage or a player is eliminated.
        int tPosition=0,ctPosition=0,carrier=0;
        for(int i=0;i<seats.length;i++) {
            UUID id=seats[i];
            if(id==null || !spawns.containsKey(id)) continue;
            var row=new CompoundTag();
            row.putInt("position",MatchSeats.attacker(i)?tPosition++:ctPosition++);
            data.put(id.toString(),row);
            net.minecraft.world.entity.LivingEntity e=Guards.isBot(id)?Guards.body(id):player(id);
            if(e==null || e.level()!=level || !e.isAlive() || out.contains(id)) continue;
            row.putInt("hp",Math.max(1,Math.round(100*e.getHealth()/Math.max(1,e.getMaxHealth()))));
            TeamRadar.add(dots,e.getId(),e.position(),teams.get(id)?1:0);
            var hand=e.getMainHandItem();
            String gun=RoundLoot.blade(hand)?"knife":BehaviorLog.item(hand);
            row.putString("gun",gun);
            Shop.putIcon(row,"",gun,KnifeLoadout.icon(hand));
            row.putBoolean("carrier",e instanceof Guards.Guard g?RoundLoot.current(g.pack):RoundLoot.carries((ServerPlayer)e));
            if(row.getBoolean("carrier")) carrier=e.getId();
            Shop.balance(id,row);
            broadcastGear(row,e);
        }
        TeamRadar.broadcast(arena,audience,dots,clock.tScore+clock.ctScore,carrier);
        for(var p:audience) {
            var info=boardInfo(p);
            if(!broadcasts.computeIfAbsent(p.connection,k->new HudSnapshot()).due(
                    data,info,level.getGameTime(),ArenaPackets.compact(p),true)) continue;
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
    private static void syncBoard() {
        int left=clock.phase==PLANTED ? DemoC4.ticksLeft() : clock.remaining;
        if (!changed && (left==0 ? level.getGameTime()%20!=0 : left%20!=0)) return;
        changed=false;
        var rows=new ArrayList<MatchBoard.Row>();
        for (var id:spawns.keySet()) {
            var r=stats.row(id);
            rows.add(new MatchBoard.Row(id,names.get(id),Boolean.TRUE.equals(teams.get(id)),!out.contains(id),
                    r.kills,r.deaths,r.assists,(int)Math.round(r.damage),r.awards));
        }
        rows.sort(Comparator.comparingInt(MatchBoard.Row::damage).reversed()
                .thenComparing(Comparator.comparingInt(MatchBoard.Row::kills).reversed())
                .thenComparing(Comparator.comparingInt(MatchBoard.Row::assists).reversed())
                .thenComparing(MatchBoard.Row::name));
        boolean planted=clock.phase==PLANTED;
        if(!solo && clock.phase==RESULT && (clock.finished() || clock.halftime(false)))
            MatchArchive.snapshot(level,arena,rows,clock);
        var board=new MatchBoard(clock.ctScore,clock.tScore,
                ObjectiveTime.seconds(left),clock.phase==RESULT,planted,solo,stats.history(),rows,
                clock.surrenderedBy(),(clock.overtime() || clock.surrenderedBy()!=0) && clock.switched());
        for (var p:level.players()) if (enrolled(p) || viewers.contains(p.getUUID())) board.send(p);
    }

    static void defuser(ServerPlayer p) {
        if (!running()) return;
        BehaviorLog.event(p,"defused","");
        defuserId=p.getUUID();
        income(defuserId,300,"拆除炸弹");
        defuseTicks=DemoC4.ticksLeft();
        clutchDefuse=defuseTicks<20 || (!solo && count(false)>1 && teams.entrySet().stream()
                .noneMatch(e -> !e.getValue() && !e.getKey().equals(defuserId) && !out.contains(e.getKey())));
    }

    private static Mvp award(boolean t) {
        UUID objective=clock.result==DEFUSED ? defuserId : clock.result==EXPLODED ? planterId : null;
        var winners=new HashSet<UUID>();
        for(UUID id:spawns.keySet()) if(solo || teams.get(id)==t) winners.add(id);
        UUID id=stats.mvp(kills,winners,objective,clock.result==DEFUSED);
        if(id==null) return null;
        int count=kills.getOrDefault(id,0);
        String key=MatchStats.badge(count,id.equals(objective),t,clutchDefuse);
        var feat=ui(key);
        var star=player(id);
        // Count once per awarded round, before sending a notice to each participant.
        long total=star==null ? stats.row(id).awards+1L : MatchArchive.awardMvp(MatchArchive.profile(star),id);
        var kit=star!=null ? MusicKit.selected(star) :
                Guards.isBot(id) ? Soundtrack.botAnthem(Guards.skill(id)) : Soundtrack.WINDWARD;
        return new Mvp(id,names.get(id),feat,kit,total);
    }

    private static Component highlight() {
        var facts=new RoundHighlights<Component>();
        if (!solo) for (var fact:events.finish(level.getGameTime(),clock.result,teams,out,kills)) {
            String key="fact_"+fact.key()+(fact.value()==1 ? "_one" : "");
            facts.add(fact.tier(),ui(key,fact.args(names)));
        }
        for(var entry:carrierKills.entrySet()) {
            int total=entry.getValue();
            if(total>=2) facts.add(total>=3 ? Tier.EXCEPTIONAL : Tier.RARE,
                    ui("fact_carriers",names.get(entry.getKey()),total));
        }
        if(defuserId!=null && defuseTicks>0 && defuseTicks<20) {
            int hundredths=defuseTicks*5;
            facts.add(defuseTicks<=2 ? Tier.EXCEPTIONAL : Tier.RARE,
                    ui(hundredths<10 ? "fact_close_short" : "fact_close",names.get(defuserId),hundredths));
        }
        for(var entry:kills.entrySet()) {
            UUID id=entry.getKey();
            Boolean side=teams.get(id);
            if(side==null || !AceEasterEgg.ace(entry.getValue(),count(!side))) continue;
            var detail=ui("fact_ace",names.get(id));
            if(enrolled(player(id)) && aceEgg.roll(clock,solo,id,level.getRandom()::nextInt)) return detail;
            facts.add(Tier.EXCEPTIONAL,detail);
        }
        if(cleanPlant && !solo) facts.add(Tier.COMMON,ui("fact_plant"));
        return facts.choose(level.getRandom()::nextInt,Component.empty());
    }

    private static void showAce() {
        UUID id=aceEgg.take();
        if(id==null) return;
        var tag=new CompoundTag();
        tag.putString("overlay","ace");
        tag.putUUID("player",id);
        var packet=new ArenaPackets.Radar(tag);
        for(var p:level.players()) if(enrolled(p) || watchingArena(p)) ArenaPackets.send(p,packet);
    }

    public static boolean running() { return clock.phase != OFF; }
    public static boolean switched() {return running() && clock.switched();}
    public static int assign(ServerPlayer p, boolean attacker) {
        if (running()) return 0;
        if(Objects.equals(teams.get(p.getUUID()),attacker)) return 1;
        for(int i=0;i<seats.length;i++) if(MatchSeats.attacker(i)==attacker && move(p,i)) return 1;
        return 0;
    }

    public static int start(ServerPlayer admin) {
        return startFromMenu(admin).equals("close") ? 1 : 0;
    }

    public static String startFromMenu(ServerPlayer admin) {
        if (running() || DemoC4.isActive() || ExplosionEngine.isBreaking() || BlockSnapshot.size()!=0) return "failed";

        solo = teams.isEmpty();
        if (!solo && (!teams.containsValue(true) || !teams.containsValue(false))) return "failed";
        var world = admin.serverLevel();
        var maps=Arena.get(world);
        arena=maps.current().copy();
        if (maps.selected!=0 && !Arena.ready(arena)) return "failed";
        spawnPoints=arena.getCompound(SpawnPoints.KEY);
        arena.remove(SpawnPoints.KEY);
        boolean fixed=SpawnPoints.configured(spawnPoints);
        available=fixed ? SpawnPoints.available(world,arena,spawnPoints) : SpawnPoints.EMPTY;
        var roster=solo ? Map.of(admin.getUUID(),true) : teams;
        var used=new HashSet<BlockPos>();
        spawns.clear();
        for (UUID id : roster.keySet()) {
            if(Guards.ids.contains(id)) {
                names.put(id,BotRoster.label(Guards.nickname(id),Guards.number(id)));
                if(fixed) continue;
                boolean attack=teams.get(id);
                var anchor=admin.blockPosition().offset(attack?-6:6,0,0);
                var zone=arena.isEmpty()?Arena.zone(anchor.offset(-4,-3,-4),anchor.offset(4,4,4)):arena.getIntArray(attack?"t":"ct");
                var point=Arena.spawn(world,zone,used);
                if(point==null) { spawns.clear(); return "failed"; }
                spawns.put(id,new Spawn(point,0,0));
                continue;
            }
            ServerPlayer p = world.getServer().getPlayerList().getPlayer(id);
            if (p==null || !p.isAlive() || p.serverLevel()!=world) {
                spawns.clear();
                return "failed";
            }
            names.put(id,p.getGameProfile().getName());
            if(fixed) continue;
            String key=roster.get(id) ? "t" : "ct";
            Vec3 point=arena.isEmpty() ? p.position() : Arena.spawn(world,arena.getIntArray(key),used);
            if (point==null) { spawns.clear(); return "failed"; }
            float yaw=arena.isEmpty() ? p.getYRot() : arena.contains(key+"Yaw") ? arena.getFloat(key+"Yaw") : key.equals("t") ? 180 : 0;
            spawns.put(id,new Spawn(point,yaw,arena.isEmpty() ? p.getXRot() : 0));
        }
        afterHalf.clear();
        if(fixed) {
            // Check both rosters before touching inventories, scores or game modes.
            var first=available.draw(world,arena,roster,false);
            if(first.isEmpty() || (!solo && available.draw(world,arena,roster,true).isEmpty()))
                return "spawn_short";
            spawns.putAll(first);
        } else if (!solo) {
            // Check both halves up front, including uneven rosters.
            used.clear();
            for (boolean attacker:new boolean[]{false,true}) {
                var opposite=spawns.entrySet().stream().filter(e->teams.get(e.getKey())!=attacker)
                        .map(Map.Entry::getValue).toList();
                int index=0;
                for (UUID id:spawns.keySet()) {
                    if (teams.get(id)!=attacker) continue;
                    Spawn home=opposite.get(index%opposite.size());
                    if (index>=opposite.size()) {
                        int[] zone;
                        if (arena.isEmpty()) {
                            BlockPos pos=BlockPos.containing(home.pos());
                            zone=Arena.zone(pos.offset(-3,-1,-3),pos.offset(3,2,3));
                        } else zone=arena.getIntArray(attacker ? "ct" : "t");
                        var point=Arena.spawn(world,zone,used);
                        if (point==null) { afterHalf.clear(); spawns.clear(); return "failed"; }
                        home=new Spawn(point,home.yaw(),home.pitch());
                    }
                    used.add(BlockPos.containing(home.pos().x,Math.ceil(home.pos().y),home.pos().z));
                    afterHalf.put(id,home);
                    index++;
                }
            }
        }
        level = world;
        for(var id:spawns.keySet()) if(!Guards.ids.contains(id)) {
            if(!enterMatchMode(player(id))) {
                for(var changed:playModes.keySet()) restoreMode(player(changed));
                playModes.clear();
                spawns.clear();
                afterHalf.clear();
                level=null;
                return "failed";
            }
        }
        if(!solo) for(var id:playModes.keySet()) RoundLoot.stash(player(id));
        maps.clearCorners();
        BehaviorLog.start(world,maps.selected,solo);
        clock = new RoundClock(solo);
        MatchArchive.begin(maps.selected);
        return begin() ? "close" : "spawn_short";
    }

    static BotMarket.Stock stock(UUID id,boolean t) {return Shop.stock(level,teams,id,t);}
    private static ServerPlayer player(UUID id) {
        return level.getServer().getPlayerList().getPlayer(id);
    }

    private static void spawnPlayer(ServerPlayer p,SpawnPoints.Spawn s) {
        var id=p.getUUID();
        previous.put(id,s.pos());
        double moved=p.position().distanceTo(s.pos());
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance=0;
        p.teleportTo(level,s.pos().x,s.pos().y,s.pos().z,s.yaw(),s.pitch());
        p.connection.resetPosition();
        PixelStrike.LOGGER.info("Round start round={} player={} team={} moved={} spawn={}",clock.tScore+clock.ctScore+1,p.getGameProfile().getName(),team(p),Math.round(moved),p.blockPosition());
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.clearFire();
    }

    private static boolean begin() {
        RoundBodies.clear();
        RoundUtility.clear(level);
        if(DemoC4.isActive()) DemoC4.cancel();
        Director.clear();
        releaseViews();
        halfPositions.clear();
        if(clock.phase==RESULT && SpawnPoints.configured(spawnPoints)) {
            var roster=solo ? Map.of(spawns.keySet().iterator().next(),true) : teams;
            available=SpawnPoints.available(level,arena,spawnPoints);
            var next=available.draw(level,arena,roster,clock.halftime(solo));
            if(next.isEmpty()) {
                for(var p:level.players()) if(enrolled(p) || p.hasPermissions(2))
                    p.sendSystemMessage(Component.translatable("pixelstrike.menu.spawn_short"));
                stop();
                return false;
            }
            spawns.clear();
            spawns.putAll(next);
        }
        boolean swap=!solo && clock.switchSides();
        if(swap) Guards.halftimeMinds();
        if (swap) {
            switchTeams();
            if(!afterHalf.isEmpty()) {
                // Preserve the original homes for the second swap after round 27.
                var before=new LinkedHashMap<>(spawns);
                spawns.clear();
                spawns.putAll(afterHalf);
                afterHalf.clear();
                afterHalf.putAll(before);
            }
        }
        Guards.clear();
        Defuse.clearModel();
        out.clear();
        kills.clear();
        TeamRadar.clear();
        Shop.nextRound();
        carrierKills.clear();
        cleanPlant=clutchDefuse=false;
        defuseTicks=0;
        planterId=defuserId=null;
        restored = restoring = false;
        previous.clear();
        clock.begin();
        pause.freeze();
        BehaviorLog.begin(clock.tScore+clock.ctScore+1);
        anthem=null;
        if(!paused()) music(clock.tScore+clock.ctScore==0 ? Cue.INTRO : Cue.READY);
        stats.begin();
        changed=true;
        int played=clock.tScore+clock.ctScore;
        boolean startOvertime=clock.overtime() && played==RoundClock.REGULATION;
        if (swap) {
            for (var p:level.players()) if (enrolled(p)) {
                boolean t=teams.get(p.getUUID());
                new Notice(ui("halftime"),ui(t ? "now_t" : "now_ct"),80,Kind.PHASE,
                        t ? Team.T : Team.CT,null).send(p);
            }
        } else announce(level,new Notice(ui(startOvertime ? "overtime" : "freeze"),
                Component.empty(),startOvertime ? 80 : 30));
        spawns.forEach((id,s) -> {
            ServerPlayer p = player(id);
            if (p==null) {if(!Guards.isBot(id)) out.add(id);return;}
            spawnPlayer(p,s);
        });
        boolean newHalf=played==0 || swap || startOvertime;
        if(newHalf) Shop.beginHalf(level,spawns.keySet(),clock.overtime());
        if(played==0) Guards.map(level,arena,Arena.get(level).selected);
        boolean pistol=newHalf && !clock.overtime();
        boolean decisive=solo || clock.lastBeforeSwap() || clock.matchPoint();
        Guards.plan(level,arena,newHalf);
        Guards.planBuy(teams,pistol,decisive);
        Guards.assignRoles(teams);
        for(var id:Guards.ids) Guards.spawn(level,id,teams.get(id),spawns.get(id),arena,names.get(id));
        if(solo && played==0) for(var p:level.players()) if(enrolled(p)) Shop.loanRifles(p);
        RoundLoot.start(level);
        for(var p:level.players()) if(enrolled(p)) Shop.prepare(p);
        Guards.deploy(level,clock.matchPoint());
        Shop.syncAll(level);
        syncRadar();
        return true;
    }

    private static boolean enrolled(ServerPlayer p) {
        return p!=null && p.serverLevel()==level && spawns.containsKey(p.getUUID());
    }

    static boolean canTakeLoot(ServerPlayer p,boolean equipment) {
        return participant(p) && !paused() && !out.contains(p.getUUID()) && !ObjectiveAction.busy(p) && p.isAlive()
                && !p.isSpectator() && clock.pickupWindow(solo,equipment);
    }

    public static boolean halftime() { return clock.halftime(solo); }
    private static final Map<UUID,Vec3> halfPositions=new HashMap<>();

    public static boolean inPlay(ServerPlayer p) {
        return !running() || (!paused() && enrolled(p) && !out.contains(p.getUUID())
                && clock.combat(solo));
    }

    public static boolean isolated(ServerPlayer p) {
        return running() && enrolled(p) && !inPlay(p);
    }

    static boolean eliminated(ServerPlayer p) { return out.contains(p.getUUID()); }
    public static boolean participant(ServerPlayer p) { return running() && enrolled(p); }
    public static boolean attacker(ServerPlayer p) {
        return participant(p) && (solo || Boolean.TRUE.equals(teams.get(p.getUUID())));
    }
    public static boolean canPlant(ServerPlayer p) {
        if (!running()) return !DemoC4.isActive() && !p.isSpectator() && p.isAlive();
        return !paused() && clock.plantWindow(solo) && !DemoC4.isActive() && attacker(p) && !out.contains(p.getUUID()) && RoundLoot.carries(p);
    }

    public static boolean canDefuse(ServerPlayer p) {
        return !running() || (!paused() && clock.phase==PLANTED && enrolled(p) && !out.contains(p.getUUID())
                && (solo || Boolean.FALSE.equals(teams.get(p.getUUID()))));
    }

    public static void leave(ServerPlayer p) {
        Defuse.leave(p);
        if (running() && spawns.containsKey(p.getUUID())) changed |= out.add(p.getUUID());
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
            if (notice.kind()==Kind.PHASE && running() && !solo) {
                var team=teams.get(p.getUUID()) ? Team.T : Team.CT;
                new Notice(notice.title(),notice.detail(),notice.duration(),Kind.PHASE,team,null).send(p);
            } else notice.send(p);
        }
    }

    private static ServerBossEvent bar;

    private static void clearBar() {
        if (bar!=null) bar.removeAllPlayers();
        bar=null;
    }

    private static String alive(int count) {
        return count>5 ? "×"+count : "▪".repeat(count);
    }

    private static int timerTotal(boolean planted) {
        return planted ? DemoC4.totalTicks() : switch(clock.phase) {
            case READY -> RoundClock.PREP;
            case LIVE -> RoundClock.PLAY;
            default -> RoundClock.END;
        };
    }

    private static void updateBar(int t,int ct) {
        boolean planted = DemoC4.isActive() && clock.phase!=RESULT;
        if (!running() && !planted) { clearBar(); return; }
        var world = running() ? level : DemoC4.world();
        if (bar==null) bar=new ServerBossEvent(Component.empty(),BossBarColor.WHITE,BossBarOverlay.PROGRESS);
        for (var p : List.copyOf(bar.getPlayers())) {
            if (p.serverLevel()!=world || world.getServer().getPlayerList().getPlayer(p.getUUID())!=p || (running() && !enrolled(p)))
                bar.removePlayer(p);
        }
        for (var p : world.players()) {
            if ((!running() || enrolled(p)) && !bar.getPlayers().contains(p)) bar.addPlayer(p);
        }
        if (paused()) {
            boolean entering=bar.getColor()!=BossBarColor.YELLOW;
            bar.setColor(BossBarColor.YELLOW);
            if(entering || pause.left()%10==0 || pause.left()==MatchPause.LIMIT-1)
                bar.setProgress((float)pause.left()/(pause.waiting()?MatchPause.LIMIT:MatchPause.RESUME));
            var label=Component.translatable("pixelstrike.shop.pause");
            if (pause.waiting()) label.append("   "+names.get(pause.first()));
            label.append("   "+ObjectiveTime.display(ObjectiveTime.seconds(pause.left())));
            if(!solo) label.append("   T "+t+"   CT "+ct);
            bar.setName(label);
            return;
        }
        int ticks = planted ? DemoC4.ticksLeft() : clock.remaining;
        int total=timerTotal(planted);
        var color = planted ? BossBarColor.RED : clock.phase==READY ? BossBarColor.BLUE
                : clock.phase==LIVE ? BossBarColor.GREEN : BossBarColor.WHITE;
        boolean transition=bar.getColor()!=color;
        bar.setColor(color);
        // Keep the closing seconds precise, throttle ordinary progress packets.
        if(transition || ticks<=20 || ticks==total || ticks%(planted?4:10)==0 || bar.getProgress()<(float)ticks/total)
            bar.setProgress((float)ticks/total);
        int seconds = ObjectiveTime.seconds(ticks);
        var time = Component.literal(planted ? "C4 "+seconds : ObjectiveTime.display(seconds))
                .withStyle(s -> s.withBold(true).withColor(planted ? 0xff5353 : 0xffffff));
        var title = Component.empty();
        if (running()) title.append(Component.literal("T "+(solo ? "" : alive(t)+" ")+clock.tScore+"   ")
                .withStyle(s -> s.withColor(0xff9bbf)));
        title.append(time);
        if (running()) title.append(Component.literal("   "+clock.ctScore+(solo ? "" : " "+alive(ct))+" CT")
                .withStyle(s -> s.withColor(0x9cddff)));
        bar.setName(title);
    }

    static boolean afterWin() {return !paused() && clock.phase==RESULT && clock.plantWindow(solo);}
    static int survivors(boolean attackers) {
        int n=0;
        for(var e:teams.entrySet()) if(e.getValue()==attackers && !out.contains(e.getKey())) n++;
        return n;
    }

    static boolean shouldSave(boolean kit,double distance,int value) {
        if(clock.phase!=PLANTED || solo || clock.tScore>=clock.target()-1 || clock.lastBeforeSwap()) return false;
        int ct=survivors(false),t=survivors(true);
        return ct==1 && BotTactics.save(DemoC4.ticksLeft(),kit,distance,ct,t,value);
    }
    static int resultTicks() {return clock.phase==RESULT?clock.remaining:0;}
    static boolean resultPhase() {return clock.phase==RESULT;}
    static boolean botCombat() {return running() && !paused() && clock.combat(solo);}
    static boolean botPlay() {return !paused() && (clock.phase==LIVE || clock.phase==PLANTED);}
    static void botDeath(UUID id,UUID killer,net.minecraft.world.item.ItemStack gun) {
        if(!botCombat() || !out.add(id)) return;
        changed=true;
        var body=Guards.body(id);
        if(body!=null) {
            boolean attack=Boolean.TRUE.equals(teams.get(id));
            boolean seen=TeamRadar.died(level.players(),body,attack);
            var origin=Guards.body(killer);
            Vec3 source=origin!=null?origin.position():null;
            if(source==null && killer!=null) {
                var kp=level.getPlayerByUUID(killer);
                if(kp!=null) source=kp.position();
            }
            RoundBodies.died(level,body,attack,source,seen);
            Guards.alertNear(level,body.position(),attack,source);
        }
        if(clock.phase==RESULT) return;
        if(killer!=null) {
            Director.cut(teams.get(id),killer);
            reinforce(killer,id,Guards.body(id));
            kills.merge(killer,1,Integer::sum);
            String weapon=DamageReport.last(id);
            if(weapon.isEmpty()) weapon=RoundLoot.blade(gun)?"knife":BehaviorLog.item(gun);
            income(killer,Shop.killReward(weapon),"击败敌人");
            sendFrag(killer,id,weapon);
        }
        DamageReport.death(killer,id);
        stats.death(id,killer);
        events.death(id,killer,level.getGameTime(),false,teams);
        changed=true;
    }
    public static boolean usesKillFeed(ServerPlayer p) {
        return botPlay() && !solo && (enrolled(p) || watchingArena(p));
    }

    private static void sendFrag(UUID killer,UUID victim,String weapon) {
        Guards.wonDuel(killer);
        var tag=new CompoundTag();
        tag.putString("overlay","frag");
        tag.putUUID("victimId",victim);
        tag.putString("killer",names.getOrDefault(killer,"AI"));
        tag.putString("victim",names.getOrDefault(victim,"AI"));
        tag.putBoolean("attack",Boolean.TRUE.equals(teams.get(killer)));
        tag.putString("gun",weapon);
        var shooter=player(killer);
        Shop.putIcon(tag,"",weapon,shooter==null?null:KnifeLoadout.icon(shooter.getMainHandItem()));
        for(var p:level.players()) if(usesKillFeed(p))
            ArenaPackets.send(p,new ArenaPackets.Radar(tag));
    }
    static void botHit(UUID from,UUID to,float hp) {
        if(botPlay() && hp>0) {
            if(Guards.body(from) instanceof Guards.Guard g) g.hits++;
            stats.hit(from,to,hp*5);
            events.hit(from,to,hp);
        }
    }
    static void botDefused(UUID id) {defuserId=id; defuseTicks=DemoC4.ticksLeft();}
    public static void planted(ServerPlayer p) { planted(p.serverLevel(),p.getUUID()); }
    static void planted(ServerLevel world, UUID planter) {
        boolean late=clock.phase==RESULT;
        if(running()) BehaviorLog.event(player(planter),"planted","");
        clock.plant();
        if(running() && !late) {
            music(Cue.PLANTED);
            var at=BlockPos.containing(DemoC4.center());
            var a=arena.getIntArray("a");
            var b=arena.getIntArray("b");
            if(!solo && a.length==6 && b.length==6) {
                boolean first=Arena.inside(a,at,false),second=Arena.inside(b,at,false);
                if(first!=second) Guards.tactics.plant(first?BotTactics.Side.A:BotTactics.Side.B);
            }
        }
        changed=true;
        if (running()) { cleanPlant=out.isEmpty(); planterId=planter; income(planterId,300,"安放炸弹"); RoundLoot.consume(); }
        if(late) {
            PixelStrike.LOGGER.info("Post-win plant round={} remaining={} bot={}",clock.ctScore+clock.tScore,clock.remaining,Guards.isBot(planter));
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
        if (clock.phase==PLANTED) {
            clock.decide(defused ? DEFUSED : EXPLODED);
            signal();
        }
    }

    private static void signal() {
        BehaviorLog.result(clock,level);
        if(clock.result!=CT_OUT) RoundLoot.consume();
        if(halftime()) for(var p:level.players()) if(enrolled(p)) {
            halfPositions.put(p.getUUID(),p.position());
            p.stopUsingItem();
            p.setDeltaMovement(Vec3.ZERO);
        }
        PixelStrike.LOGGER.info("{} round={} kills={} eliminated={} bots={} slot={}",status(),clock.tScore+clock.ctScore,
                kills.values().stream().mapToInt(Integer::intValue).sum(),out.size(),Guards.ids.size(),Arena.get(level).selected);
        boolean t = clock.result==EXPLODED || clock.result==CT_OUT;
        int ctKills=kills.entrySet().stream().filter(e->Boolean.FALSE.equals(teams.get(e.getKey())))
                .mapToInt(Map.Entry::getValue).sum();
        for (var id:spawns.keySet()) {
            boolean attack=solo || Boolean.TRUE.equals(teams.get(id));
            Shop.finish(id,clock.won(solo,attack),clock.result,attack,!out.contains(id),ctKills);
        }
        var mvp=award(t);
        anthem=mvp==null ? null : mvp.kit();
        if(anthem!=null) anthemCounts.merge(anthem,1,Integer::sum);
        var fact=highlight();
        char icon=switch(clock.result) {
            case TIME -> 'H';
            case CT_OUT -> 'T';
            case T_OUT -> 'C';
            case EXPLODED -> 'B';
            case DEFUSED -> 'D';
            default -> throw new IllegalStateException();
        };
        stats.finish(icon,mvp==null ? null : mvp.id());
        if(!solo) MatchArchive.round(stats,spawns.keySet());
        if(clock.draw()) {
            // Keep the last round's stats and MVP, but neither team lost the match.
            var draw=new Notice(ui("draw"),Component.literal("CT  "+clock.ctScore+"  :  "+clock.tScore+"  T"),
                    RoundClock.END,Kind.PHASE,Team.NONE,mvp,icon);
            for(var p:level.players()) if(enrolled(p) || watchingArena(p)) draw.send(p);
            changed=true;
            Guards.afterRound(teams,solo,clock);
            return;
        }
        for(var p:level.players()) if(watchingArena(p))
            new Notice(ui(t?"t_win":"ct_win"),Component.literal("CT  "+clock.ctScore+"  :  "+clock.tScore+"  T"),
                    clock.finished()?RoundClock.END:130,Kind.WIN,t?Team.T:Team.CT,mvp,icon).send(p);
        changed=true;
        for (UUID id : spawns.keySet()) {
            var p = player(id);
            if (!enrolled(p)) continue;
            boolean ownT=solo ? t : teams.get(id);
            boolean won=clock.won(solo,ownT);
            var title=ui(won ? "win" : "loss");
            Component detail=fact;
            if (clock.finished()) {
                if (!solo) title=ui(won ? "match_win" : "match_loss");
                detail=Component.literal("CT  "+clock.ctScore+"  :  "+clock.tScore+"  T");
            }
            new Notice(title,detail,clock.finished() ? RoundClock.END : 130,solo ? Kind.SOLO : won ? Kind.WIN : Kind.LOSS,
                    ownT ? Team.T : Team.CT,mvp,icon).send(p);
            if(anthem!=null && MusicKit.selected(p)==Soundtrack.NEVADA) MusicKit.stop(p);
            else MusicKit.play(p,won ? Cue.WIN : Cue.LOSS);
        }
        Guards.afterRound(teams,solo,clock);
    }

    private static boolean restoreStep() {
        if(!restoring) {
            RoundUtility.clear(level);
            RoundBodies.clear();
            Defuse.clearModel();
            ExplosionEngine.clearFlyingDisplays(level);
            GlassRound.restore(level);
            restoring=true;
        }
        return BlockSnapshot.restoreBatch(level,256,System.nanoTime()+3_000_000L);
    }

    private static void restore() {
        Defuse.clearModel();
        ExplosionEngine.clearFlyingDisplays(level);
        BlockSnapshot.restore(level);
    }

    public static void tick() {
        if (!running()) { updateBar(0,0); return; }
        RoundBodies.tick(level);
        if(!clock.finished() && (teamA.active() || teamB.active())) {
            boolean sideA=!clock.switched();
            long now=level.getGameTime();
            if(updateSurrender(teamA,sideA,now)) finishSurrender(sideA);
            else if(updateSurrender(teamB,!sideA,now)) finishSurrender(!sideA);
        }
        if(botPlay()) for(var id:spawns.keySet()) if(!out.contains(id))
            Director.remember(Guards.isBot(id)?Guards.body(id):player(id));
        for(var p:level.players()) if(enrolled(p)) {
            var food=p.getFoodData();
            food.setFoodLevel(20);
            food.setExhaustion(0);
            food.setSaturation(0);
        }
        observers();
        for(var viewer:level.players()) {
            if(!viewer.isSpectator() || !watchingArena(viewer)) continue;
            var camera=viewer.getCamera();
            if(camera!=viewer && camera instanceof net.minecraft.world.entity.LivingEntity subject && subject.isAlive()
                    && (subject instanceof Guards.Guard bot ? Guards.body(bot.key)==bot :
                        subject instanceof ServerPlayer human && enrolled(human) && !out.contains(human.getUUID())))
                WatchFrame.send(viewer,subject,true,false);
        }
        if(level.getGameTime()%5==0) broadcastView();
        BotChunks.tick(level);
        if (paused()) { pauseTick(); return; }
        RoundUtility.tick(level);
        if(clock.phase==LIVE && !solo) Guards.direct(level,clock.remaining);
        BehaviorLog.sample(level,clock);
        int t=0,ct=0;
        boolean ready=true;
        for (var entry:spawns.entrySet()) {
            if(Guards.ids.contains(entry.getKey())) {
                if(Guards.alive(entry.getKey())) {
                    if(teams.get(entry.getKey())) t++; else ct++;
                } else if(clock.phase!=RESULT) changed|=out.add(entry.getKey());
                continue;
            }
            var p = player(entry.getKey());
            if(watching.containsKey(entry.getKey()) && enrolled(p) && p.isAlive()) continue;
            // A mode change by another mod is not a death. Never add it to out.
            if(enrolled(p) && p.isAlive() && (p.isSpectator() || !solo && p.isCreative()) && !out.contains(entry.getKey())) {
                p.setCamera(p);
                p.setGameMode(playModes.getOrDefault(entry.getKey(),net.minecraft.world.level.GameType.SURVIVAL));
                ArenaPackets.send(p,new ArenaPackets.Watch(-2));
            }
            if (!enrolled(p) || !p.isAlive()) {
                if(clock.phase!=READY || !pause.absent(entry.getKey())) changed |= out.add(entry.getKey());
                if(!pause.absent(entry.getKey())) ready=false;
                continue;
            }
            if(!p.isUsingItem() && p.containerMenu==p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty() && level.getGameTime()%5==0) RoundLoot.arrange(p);
            var inventory=p.getInventory();
            for(int slot=0;slot<inventory.getContainerSize();slot++) MatchSupply.tick(inventory.getItem(slot));
            if(halftime()) {
                var anchor=halfPositions.computeIfAbsent(p.getUUID(),id->p.position());
                if(p.position().distanceToSqr(anchor)>.0001) p.teleportTo(anchor.x,anchor.y,anchor.z);
                p.setDeltaMovement(Vec3.ZERO);
                p.stopUsingItem();
            }
            if (clock.phase==READY) {
                Vec3 start = entry.getValue().pos();
                if (p.position().distanceToSqr(start)>0.01) p.teleportTo(start.x,start.y,start.z);
            }
            if (out.contains(p.getUUID())) continue;
            if (arena.contains("bounds") && (clock.phase==LIVE || clock.phase==PLANTED)) {
                if (!Arena.inside(arena.getIntArray("bounds"),p.blockPosition(),true)) {
                    Vec3 last=previous.get(p.getUUID());
                    p.teleportTo(last.x,last.y,last.z);
                } else previous.put(p.getUUID(),p.position());
            }
            if (Boolean.TRUE.equals(teams.get(p.getUUID()))) t++; else ct++;
        }
        if (solo && (!ready || !out.isEmpty()) && clock.phase==LIVE) {
            clock.decide(T_OUT);
            signal();
        }
        var was = clock.phase;
        clock.tick(solo,t,ct);
        if (was!=clock.phase) changed=true;
        if (was==READY && clock.phase==LIVE) {
            // Freeze time, shopping and a technical pause all show the previous exchanges.
            DamageReport.clear();
            for(var id:spawns.keySet()) if(pause.absent(id)) out.add(id);
            events.begin(level.getGameTime());
            announce(level,new Notice(ui("start"),Component.empty(),25));
            music(Cue.ACTION);
        }
        if(clock.phase==LIVE && clock.remaining==200) music(Cue.ROUND_TEN);
        if(clock.phase==PLANTED && DemoC4.ticksLeft()==200) music(Cue.BOMB_TEN);
        if(clock.phase==RESULT) {
            int age=RoundClock.END-clock.remaining;
            if(age==14 && anthem!=null) for(var listener:level.players()) if(enrolled(listener) || watchingArena(listener))
                MusicKit.anthem(listener,anthem,anthemCounts.get(anthem)%2==0);
            if(age==30) showAce();
            if(age==124 && clock.finished()) for(var listener:level.players())
                if(enrolled(listener) && MusicKit.selected(listener)==Soundtrack.WINDWARD) MusicKit.play(listener,Cue.FINAL);
        }
        if (was!=RESULT && clock.phase==RESULT) {
            if (DemoC4.isActive() && clock.result!=CT_OUT) DemoC4.cancel();
            signal();
        } else if (clock.phase==RESULT && clock.remaining==0) {
            if(!restored) {
                restored=restoreStep();
                if(!restored) {updateBar(t,ct);return;}
            }
            if (clock.finished()) {
                stop();
                return;
            }
            if (ready) {
                if(!begin()) return;
                updateBar(solo ? 0 : count(true),solo ? 0 : count(false));
                syncBoard();
                return;
            }
        }
        if (changed || level.getGameTime()%10==0) Shop.syncAll(level);
        updateBar(t,ct);
        syncBoard();
        if(level.getGameTime()%4==0) syncRadar();
    }

    private static void syncRadar() {
        var audience=level.players().stream().filter(RoundDemo::enrolled).toList();
        var alive=audience.stream().filter(p->p.isAlive() && !out.contains(p.getUUID())).toList();
        TeamRadar.send(arena,audience,alive,teams,solo,DemoC4.isActive(),clock.plantWindow(solo),clock.tScore+clock.ctScore);
    }

    public static void stopFromMenu(ServerPlayer operator) {
        if(!running() || !operator.hasPermissions(2)) return;
        // Snapshot the roster before reset() clears it. Send after the camera,
        // shop and HUD reset so they cannot obscure the acknowledgement.
        var recipients=level.players().stream().filter(p->enrolled(p)
                && !p.getUUID().equals(operator.getUUID())).toList();
        stop();
        var notice=new CompoundTag();
        notice.putString("msg","close");
        notice.putBoolean("terminated",true);
        var menu=new ArenaPackets.Menu(notice);
        for(var p:recipients) ArenaPackets.send(p,menu);
    }

    public static int stop() {
        if (running()) {
            for (var p:level.players()) if (enrolled(p)) {
                if(clock.finished() && clock.remaining==0 && MusicKit.selected(p)!=Soundtrack.WINDWARD) MusicKit.play(p,Cue.FINAL);
                else MusicKit.stop(p);
                ArenaPackets.send(p,new ArenaPackets.Watch(-2));
                MatchBoard.EMPTY.send(p);
                ArenaPackets.send(p,new ArenaPackets.Radar(new CompoundTag()));
            }
            announce(level,new Notice(Component.empty(),Component.empty(),0));
            DemoC4.cancel();
            if (!restored) restore();
        }
        reset();
        return 1;
    }

    public static void reset() {
        RoundBodies.clear();
        teamA.clear();
        teamB.clear();
        RoundUtility.clear(level);
        Director.clear();
        if(level!=null) for(var id:viewers) {
            var p=player(id);
            if(p!=null) endBroadcast(p);
        }
        viewers.clear();
        broadcasts.clear();
        BehaviorLog.finish();
        releaseViews();
        pause=new MatchPause(); halfPositions.clear();
        anthem=null;
        anthemCounts.clear();
        MusicKit.clearMatch();
        Shop.clear(level);
        RoundLoot.clear();
        if(level!=null) for(var p:level.getServer().getPlayerList().getPlayers()) RoundLoot.unlock(p);
        clearBar();
        arena=new CompoundTag(); spawnPoints=new CompoundTag(); available=SpawnPoints.EMPTY; previous.clear();
        DamageReport.clear();
        TeamRadar.clear();
        stats=new MatchStats();
        events=new RoundFacts();
        aceEgg=new AceEasterEgg();
        Guards.clear();
        Guards.forgetAngles();
        Guards.resetMinds();
        playModes.clear();
        Guards.ids.clear();
        seats=new UUID[MatchSeats.PAGE];
        tLimit=ctLimit=MatchSeats.COMPETITIVE;
        casualMode=null;
        teams.clear(); spawns.clear(); afterHalf.clear(); out.clear();
        if(level!=null) for(var p:level.getServer().getPlayerList().getPlayers()) restoreMode(p);
        names.clear(); carrierKills.clear(); kills.clear(); planterId=defuserId=null;
        level=null;
        clock=new RoundClock();
    }

    public static String status() {
        int seconds = ((clock.phase==PLANTED ? DemoC4.ticksLeft() : clock.remaining)+19)/20;
        return clock.phase+" "+seconds+"s  T "+clock.tScore+" : "+clock.ctScore+" CT  "+clock.result;
    }
    private RoundDemo(){}
}
