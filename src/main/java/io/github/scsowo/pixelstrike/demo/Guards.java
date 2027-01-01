package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraftforge.registries.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class Guards {
    private static final DeferredRegister<EntityType<?>> TYPES=DeferredRegister.create(ForgeRegistries.ENTITY_TYPES,PixelStrike.MOD_ID);
    public static final RegistryObject<EntityType<Guard>> TYPE=TYPES.register("teammate",()->
            EntityType.Builder.of(Guard::new,MobCategory.MISC).sized(.6f,1.8f).clientTrackingRange(10)
                    .updateInterval(2).noSave().build("pixelstrike:teammate"));
    public static void register(net.minecraftforge.eventbus.api.IEventBus bus) {
        TYPES.register(bus);
        bus.addListener(Guards::attributes);
    }
    private static void attributes(net.minecraftforge.event.entity.EntityAttributeCreationEvent event) {
        event.put(TYPE.get(),Mob.createMobAttributes().add(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE,184)
                .add(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,.27).build());
    }
    static final class State {
        final BotRoster roster=new BotRoster();
        final Set<UUID> ids=roster.ids();
        final Map<UUID,Guard> live=new LinkedHashMap<>();
        final BotRules.AttackPlan attackPlan=new BotRules.AttackPlan();
        final BotCommand command=new BotCommand();
        final BotCommand.Playbook playbook=new BotCommand.Playbook();
        Vec3 carrierOrigin;
        UUID humanCarrier;
        boolean attackB,firstDefendsB;
        final BotAngles attackAngles=new BotAngles(),defenseAngles=new BotAngles();
        final BotTactics tactics=new BotTactics();
        final Map<net.minecraft.server.MinecraftServer,LinkedHashMap<String,BotPosts>> maps=new WeakHashMap<>();
        BotPosts posts=new BotPosts();
        BotTactics.Style style=BotTactics.Style.BALANCED;
        final Map<UUID,BotTactics.Role> roles=new HashMap<>();
        final Map<UUID,BotMind> minds=new HashMap<>();
        int[] bounds;
        Guard defuser;
        boolean tapConsidered;
        final BotTactics.Contacts seenByT=new BotTactics.Contacts(),seenByCT=new BotTactics.Contacts();
        BotTactics.Buy tBuy=BotTactics.Buy.FULL,ctBuy=BotTactics.Buy.FULL;
        final Map<UUID,Vec3> lastSteps=new HashMap<>();
        long lastHelp;
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    public static byte skin(UUID id) {
        return state().roster.skin(id,Boolean.TRUE.equals(RoundDemo.state().teams.get(id)));
    }
    public static int skill(UUID id) {return state().roster.skill(id);}
    public static String nickname(UUID id) {return state().roster.nickname(id);}
    public static void cycleSkill(String compactId) {
        if(!RoundDemo.running()) state().roster.cycle(compactId);
    }
    static BotTactics.Style style() {return state().style;}
    static BotTactics.Role role(UUID id) {return state().roles.getOrDefault(id,BotTactics.Role.RIFLE);}

    /** Internal only: never shown to players, no UI or name uses these values. */
    static void assignRoles(Map<UUID,Boolean> teams) {
        state().roles.clear();
        for(boolean side:new boolean[]{true,false}) {
            var sideIds=new ArrayList<UUID>();
            for(var id:state().ids) if(Boolean.valueOf(side).equals(teams.get(id))) sideIds.add(id);
            sideIds.sort(Comparator.comparingInt(UUID::hashCode));
            for(int i=0;i<sideIds.size();i++) state().roles.put(sideIds.get(i),BotTactics.roleFor(i,sideIds.size()));
        }
    }

    static BotMind mind(UUID id) {return state().minds.computeIfAbsent(id,k->new BotMind());}
    static void resetMinds() {state().minds.clear();}
    static void halftimeMinds() {state().minds.values().forEach(BotMind::halftime);}
    static void afterRound(Map<UUID,Boolean> teams,boolean solo,RoundClock clock) {
        if(!solo) state().playbook.finish(clock.won(false,true));
        for(var g:state().live.values())
            g.mind.round(clock.won(solo,g.t),g.t?clock.tScore-clock.ctScore:clock.ctScore-clock.tScore,!g.isAlive());
    }

    static void map(net.minecraft.server.level.ServerLevel world,CompoundTag arena,int slot) {
        // FFA uses the same stuck recovery as defusal but does not run plan().
        state().bounds=arena.getIntArray("bounds");
        var cache=state().maps.computeIfAbsent(world.getServer(),s->new LinkedHashMap<>(8,.75f,true));
        String key=world.dimension().location()+"/"+slot+Arrays.toString(arena.getIntArray("bounds"))
                +Arrays.toString(arena.getIntArray("a"))+Arrays.toString(arena.getIntArray("b"));
        state().posts=cache.computeIfAbsent(key,k->new BotPosts());
        if(cache.size()>8) cache.remove(cache.keySet().iterator().next());
        state().posts.decay();
    }

    static void wonDuel(UUID id) {
        if(state().ids.contains(id)) mind(id).kill();
        var g=state().live.get(id);
        if(g!=null && g.isAlive() && g.post!=null && g.distanceToSqr(g.post)<2)
            state().posts.record(g.post,3);
    }
    static void forgetAngles() {
        var roomState=state();
        roomState.playbook.clear();
        roomState.command.reset(false);
        roomState.humanCarrier=null;
        roomState.carrierOrigin=null;
        roomState.lastHelp=-100;
        roomState.tactics.reset();
        roomState.seenByT.round(true);
        roomState.seenByCT.round(true);
        roomState.attackAngles.round(true);
        roomState.defenseAngles.round(true);
    }
    static void planBuy(Map<UUID,Boolean> teams,boolean pistol,boolean decisive) {
        state().tBuy=Shop.teamBuy(teams,true,pistol,decisive);
        state().ctBuy=Shop.teamBuy(teams,false,pistol,decisive);
    }
    static void plan(net.minecraft.server.level.ServerLevel world,CompoundTag arena,boolean newHalf) {
        var roomState=state();
        if(newHalf) {
            roomState.playbook.clear();
            roomState.lastHelp=-100;
            roomState.tactics.reset();
            roomState.style=BotTactics.Style.values()[world.random.nextInt(BotTactics.Style.values().length)];
        }
        roomState.attackAngles.round(newHalf);
        roomState.defenseAngles.round(newHalf);
        roomState.tapConsidered=false;
        roomState.seenByT.round(newHalf);
        roomState.seenByCT.round(newHalf);
        roomState.attackB=roomState.attackPlan.choose(newHalf,roomState.seenByT.chooseB(true,world.random.nextInt(100)));
        roomState.command.reset(roomState.attackB);
        roomState.humanCarrier=null;
        roomState.carrierOrigin=null;
        roomState.firstDefendsB=roomState.seenByCT.chooseB(false,world.random.nextInt(100));
        roomState.bounds=arena.getIntArray("bounds");
    }
    public static int number(UUID id) {return state().ids.stream().toList().indexOf(id)+1;}
    public static boolean isBot(UUID id) {return state().ids.contains(id);}
    static UUID id(Entity e) {return e instanceof Guard g?g.key:null;}
    static boolean alive(UUID id) {return state().live.containsKey(id) && state().live.get(id).isAlive();}
    static LivingEntity body(UUID id) { return state().live.get(id); }
    static void blast(net.minecraft.server.level.ServerLevel level,C4Wave wave) {
        if(!RoundDemo.botCombat()) return;
        for(var bot:List.copyOf(state().live.values())) {
            if(!bot.isAlive() || bot.level()!=level) continue;
            var loss=wave.lossAt(bot,level);
            if(loss.total()<=0) continue;
            if(loss.total()>loss.base()) GlassRound.hit(bot.key,level.getGameTime());
            bot.setHealth(Math.max(0,bot.getHealth()-loss.total()));
            if(!bot.isAlive()) {
                bot.die(level.damageSources().explosion(null,null));
                if(!bot.isAlive()) bot.fallen(null,ItemStack.EMPTY);
            }
        }
    }
    static void clear() {
        var roomState=state();
        roomState.defuser=null;
        roomState.lastSteps.clear();
        for(var g:roomState.live.values()) {
            PixelStrike.LOGGER.info("AI end {} alive={} pos={} shots={} hits={} reload={} stuck={} pack={} heard={} searches={} pickups={} swaps={} task={}",g.getName().getString(),g.isAlive(),g.blockPosition(),g.shots,g.hits,g.reloads,g.stalls,RoundLoot.current(g.pack),g.heard,g.searches,g.pickups,g.swaps,g.task);
            g.discard();
        }
        roomState.live.clear();
        BotChunks.clear();
    }
    static void spawn(net.minecraft.server.level.ServerLevel w,UUID id,boolean t,SpawnPoints.Spawn spawn,CompoundTag arena,String name) {
        var roomState=state();
        var pos=spawn.pos();
        var g=new Guard(TYPE.get(),w);
        g.key=id; g.t=t; g.skin=roomState.roster.skin(id,t); g.skill=skill(id);
        g.role=role(id);
        g.persona=BotTactics.personality(id.hashCode());
        g.mind=mind(id);
        var vest=new ItemStack(Items.LEATHER_CHESTPLATE);
        ((DyeableLeatherItem)vest.getItem()).setColor(vest,t?0xe34c73:0x3384cb);
        if(!RoundDemo.ffa()) g.setItemSlot(EquipmentSlot.CHEST,vest);
        g.setDropChance(EquipmentSlot.CHEST,0);
        g.loadout=RoundDemo.ffa()?RoundDemo.state().ffa.loadout():Shop.equipBot(id,t,t?roomState.tBuy:roomState.ctBuy);
        g.setItemSlot(EquipmentSlot.MAINHAND,g.loadout.weapon());
        g.setUUID(id);
        long sideIndex=roomState.live.values().stream().filter(bot->bot.t==t).count();
        g.escort=sideIndex%2==0;
        int[] base=arena.getIntArray(t?"ct":"t");
        if(base.length==6) g.enemyBase=Arena.spawn(w,base,new HashSet<>());
        boolean b=t?roomState.attackB:(roomState.firstDefendsB^(sideIndex%2==1));
        g.siteB=b;
        var zone=arena.getIntArray(b?"b":"a");
        var otherZone=arena.getIntArray(b?"a":"b");
        if(zone.length!=6 && otherZone.length==6) {
            g.siteB=!b;
            g.site=otherZone;
            g.goal=Arena.spawn(w,otherZone,new HashSet<>());
        } else if(zone.length==6) {
            g.site=zone;
            if(otherZone.length==6) {
                g.alternate=Arena.spawn(w,otherZone,new HashSet<>());
                g.alternateSite=otherZone;
            }
            var occupied=new HashSet<BlockPos>();
            for(var other:roomState.live.values()) if(other.goal!=null)
                occupied.add(BlockPos.containing(other.goal.x,Math.ceil(other.goal.y),other.goal.z));
            g.goal=Arena.spawn(w,zone,occupied);
            if(g.goal==null) g.goal=Arena.spawn(w,zone,new HashSet<>());
            if(g.goal==null && otherZone.length==6) {
                g.goal=Arena.spawn(w,otherZone,new HashSet<>());
                g.site=otherZone;
                g.siteB=!b;
                g.alternate=null;
            }
        }
        g.setCustomName(net.minecraft.network.chat.Component.literal(name).withStyle(style->style.withColor(t?0xff93b6:0x88d5ff)));
        g.moveTo(pos.x,pos.y,pos.z,spawn.yaw(),spawn.pitch());
        g.setYHeadRot(spawn.yaw());
        g.setYBodyRot(spawn.yaw());
        BotChunks.enter(w,g.chunkPosition());
        if(w.addFreshEntity(g)) {
            roomState.live.put(id,g);
            g.gun=new BotGun(g);
            PixelStrike.LOGGER.info("AI spawn {} start={} goal={} skill={}",name,g.blockPosition(),g.goal,g.skill);
        } else PixelStrike.LOGGER.warn("AI spawn rejected {} {}",name,pos);
    }
    static void deploy(net.minecraft.server.level.ServerLevel world,boolean matchPoint) {
        var roomState=state();
        var defenders=roomState.live.values().stream().filter(g->!g.t).toList();
        var attackers=roomState.live.values().stream().filter(g->g.t).toList();
        int light=(int)defenders.stream().filter(g->Shop.weaponValue(g.loadout.primary())<1500).count();
        var bet=roomState.tactics.defend(defenders.size(),light,defenders.stream().allMatch(Guard::twoSites),
                matchPoint,world.random.nextInt(100),roomState.firstDefendsB);
        // Repeated early pressure: shift one spare defender on evenly split setups.
        if(bet==BotTactics.Side.NONE && roomState.seenByCT.expectRush() && defenders.size()>=4
                && defenders.size()%2==0 && !matchPoint && defenders.stream().allMatch(Guard::twoSites)) {
            defenders.get(defenders.size()-1).changeSite();
        }
        if(bet!=BotTactics.Side.NONE) {
            for(int i=0;i<defenders.size();i++) {
                var bot=defenders.get(i);
                boolean chooseB=(bet==BotTactics.Side.B)^(i<BotTactics.anchors(defenders.size()));
                if(chooseB!=bot.siteB) bot.changeSite();
            }
        }
        boolean both=attackers.stream().allMatch(Guard::twoSites);
        var plan=roomState.playbook.choose(BotTactics.select(roomState.style,attackers.size(),both,world.random.nextInt(100)),
                BotTactics.attack(attackers.size(),both,world.random.nextInt(100)),world.random.nextInt(100));
        var wings=new ArrayList<>(attackers);
        wings.removeIf(bot->RoundLoot.current(bot.pack));
        wings.sort(Comparator.comparingInt(g->g.role==BotTactics.Role.LURKER?0:g.role==BotTactics.Role.ENTRY?2:1));
        int index=0;
        for(var bot:wings) {
            if(index==0 || plan==BotTactics.Route.DEFAULT && index%2==0
                    || plan==BotTactics.Route.SPLIT && index<attackers.size()/2) {
                bot.route=plan;
                bot.wing=BotTactics.wing(plan,index);
            }
            bot.escort=bot.route==BotTactics.Route.DIRECT && bot.role!=BotTactics.Role.ENTRY;
            index++;
        }
        if(!wings.isEmpty()) {
            var lead=wings.get(wings.size()-1);
            lead.pointMan=true;
            lead.escort=false;
        }
        Shop.shareWeapons(attackers,roomState.tBuy);
        Shop.shareWeapons(defenders,roomState.ctBuy);
        // Send one spare defender for a short information peek; never empty the site.
        if(bet==BotTactics.Side.NONE && !matchPoint && defenders.size()>=4 && world.random.nextInt(100)<28)
            defenders.stream().filter(g->g.twoSites() && g.role!=BotTactics.Role.SNIPER &&
                    defenders.stream().anyMatch(m->m!=g && m.siteB==g.siteB)).findFirst()
                    .ifPresent(g->g.probeUntil=155);
        PixelStrike.LOGGER.debug("AI round defense={} light={} style={} attack={}",bet,light,roomState.style,plan);
    }

    static void reinforce(BlockPos casualty) {
        reinforce(casualty,false);
    }

    // Only a confirmed death triggers the 75% rolls. A heard shot can draw one scout.
    private static void reinforce(BlockPos casualty,boolean sound) {
        if(!RoundDemo.botPlay() || DemoC4.isActive()) return;
        var candidates=new ArrayList<Guard>();
        int home=0;
        var event=Vec3.atCenterOf(casualty);
        for(var bot:state().live.values()) {
            if(bot.t || !bot.isAlive() || !bot.twoSites()) continue;
            if(!sound && bot.scoutUntil>0 && BotRules.guarding(bot.site,bot.alternateSite,casualty))
                bot.scoutUntil=0; // A casualty confirmed the scout's call.
            if(bot.supporting || !BotRules.guarding(bot.site,bot.alternateSite,bot.blockPosition())
                    || !BotRules.guarding(bot.alternateSite,bot.site,casualty)) continue;
            home++;
            if(bot.focus!=null || bot.guardSpot!=null && bot.tickCount<bot.guardUntil ||
                    bot.clue!=null && bot.tickCount<bot.until &&
                    BotRules.guarding(bot.site,bot.alternateSite,BlockPos.containing(bot.clue))) continue;
            if(sound) {
                if(bot.scoutUntil>0 || bot.clue==null || bot.tickCount>=bot.until || bot.clue.distanceToSqr(event)>36) continue;
            } else if(!BotRules.reinforce(bot.site,bot.alternateSite,bot.blockPosition(),casualty,bot.getRandom())) {
                continue;
            }
            candidates.add(bot);
        }
        if(candidates.isEmpty()) return;
        // Human death callbacks can precede the scoreboard update. Count living teammates here.
        var sample=candidates.get(0);
        int alive=(int)countAlive(false);
        for(var p:((net.minecraft.server.level.ServerLevel)sample.level()).players())
            if(RoundDemo.inPlay(p) && !RoundDemo.attacker(p) && p.isAlive() && !p.isSpectator()) {
                alive++;
                if(BotRules.guarding(sample.site,sample.alternateSite,p.blockPosition())) home++;
            }
        int slots=CtTactics.rotations(home,alive,sound);
        candidates.sort(Comparator.comparingDouble(g->CtTactics.rotateCost(g.role,g.position().distanceTo(event))));
        for(int i=0;i<Math.min(slots,candidates.size());i++) {
            var bot=candidates.get(i);
            bot.changeSite();
            bot.supporting=true;
            bot.scoutUntil=sound?RoundUtility.now()+90:0;
            bot.clue=null;
        }
    }

    static void alertNear(net.minecraft.server.level.ServerLevel w,Vec3 at,boolean team,Vec3 source) {
        var roomState=state();
        if(team && RoundDemo.botPlay() && !DemoC4.isActive()) {
            for(var bot:roomState.live.values()) if(bot.t && bot.twoSites()) {
                var pos=BlockPos.containing(at);
                if(BotRules.guarding(bot.site,bot.alternateSite,pos)) roomState.command.down(bot.siteB,RoundUtility.now());
                else if(BotRules.guarding(bot.alternateSite,bot.site,pos)) roomState.command.down(!bot.siteB,RoundUtility.now());
                break;
            }
        }
        for(var g:roomState.live.values()) if(g.isAlive() && g.t==team && g.level()==w && g.distanceToSqr(at)<=24*24) {
            g.alert(at,60);
        }
    }

    private static BotTactics.GunKind gunKind(ItemStack stack) {
        if(stack==null || stack.isEmpty()) return BotTactics.GunKind.OTHER;
        String key=stack.hasTag()?stack.getTag().getString("GunId"):"";
        if(key.isEmpty()) key=String.valueOf(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem()));
        String s=key.toLowerCase(java.util.Locale.ROOT);
        if(s.contains("awp")||s.contains("m700")||s.contains("kar98")||s.contains("scout")||s.contains("ssg")||s.contains("svd")||s.contains("sniper"))
            return BotTactics.GunKind.SNIPER;
        if(s.contains("m870")||s.contains("m1014")||s.contains("saiga")||s.contains("spas")||s.contains("ksg")||s.contains("shotgun")||s.contains("nova"))
            return BotTactics.GunKind.SHOTGUN;
        if(s.contains("ump45")||s.contains("mp5")||s.contains("p90")||s.contains("uzi")||s.contains("vector")||s.contains("mp7")||s.contains("mp9")||s.contains("mac10")||s.contains("smg"))
            return BotTactics.GunKind.SMG;
        if(s.contains("glock")||s.contains("m1911")||s.contains("cz75")||s.contains("deagle")||s.contains("p320")||s.contains("m9a4")||s.contains("mk23")||s.contains("b93r")||s.contains("pistol"))
            return BotTactics.GunKind.PISTOL;
        if(s.contains("ak47")||s.contains("m4a1")||s.contains("aug")||s.contains("scar")||s.contains("g36")||s.contains("hk416")||s.contains("fn_fal")||s.contains("qbz")||s.contains("rifle")||s.contains("m249"))
            return BotTactics.GunKind.RIFLE;
        return BotTactics.GunKind.OTHER;
    }

    private static HitResult trace(LivingEntity viewer,Vec3 from,Vec3 to) {
        return viewer.level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,viewer));
    }

    // A second ray from the other side distinguishes one barrier from layered cover.
    private static Vec3 hearing(Guard g,LivingEntity source,double radius) {
        var from=g.getEyePosition();
        var to=source.getEyePosition();
        var hit=trace(g,from,to);
        int walls=0;
        if(hit.getType()!=HitResult.Type.MISS) {
            var back=trace(g,to,from);
            walls=hit.getLocation().distanceToSqr(back.getLocation())>2.25?2:1;
        }
        double distance=g.distanceTo(source);
        boolean floor=walls>0 && Math.abs(source.getY()-g.getY())>=2;
        if(distance>BotContact.hearing(radius,walls,floor)) return null;
        double error=Math.min(3,distance*.08)+walls*.85;
        var pos=Vec3.atBottomCenterOf(source.blockPosition());
        return new Vec3(pos.x+(g.getRandom().nextDouble()*2-1)*error,floor?g.getY():pos.y,
                pos.z+(g.getRandom().nextDouble()*2-1)*error);
    }

    // Remember a sound position, never the emitting entity.
    static void sound(LivingEntity source,boolean team,double radius) {
        sound(source,team,radius,false);
    }
    private static void sound(LivingEntity source,boolean team,double radius,boolean reload) {
        boolean ffa=RoundDemo.ffa();
        if(ffa && (!RoundDemo.botCombat() || !FfaMatch.active(source)
                || RoundDemo.state().ffa.rules.shield(source.getUUID())>0)) return;
        var pos=source.blockPosition();
        boolean call=false;
        var kind=!ffa && radius>=40?gunKind(source.getMainHandItem()):null;
        for(var g:state().live.values()) {
            if(g==source || !g.isAlive() || g.level()!=source.level() || g.distanceToSqr(source)>radius*radius) continue;
            if(ffa?!FfaMatch.active(g):g.t==team) continue;
            int expires=BotRules.memory(g.tickCount,radius,g.loudUntil);
            if(expires==0) continue;
            var clue=hearing(g,source,radius);
            if(clue==null) continue;
            if(radius>=20) g.loudUntil=g.tickCount+30;
            g.clue=clue;
            g.until=reload?g.tickCount+26:expires;
            g.heard++;
            if(ffa) continue; // No shared orders or same-seat backup in deathmatch.
            g.jumpPeek.cue(g.tickCount,kind!=null);
            if(kind!=null) {g.heardGun=kind;g.heardGunUntil=g.tickCount+120;}
            if(team && radius>=40 && g.alternateSite!=null && Arena.inside(g.alternateSite,pos,false)) call=true;
        }
        if(call && source.level() instanceof net.minecraft.server.level.ServerLevel w && w.getGameTime()>=state().lastHelp+100) {
            state().lastHelp=w.getGameTime();
            reinforce(pos,true);
        }
    }
    static void reload(LivingEntity source,boolean team) {
        if(RoundDemo.ffa()) {sound(source,team,16,true);return;}
        if(!RoundDemo.botPlay()) return;
        Guard cover=null;
        double nearest=12*12;
        for(var g:state().live.values()) {
            if(g==source || !g.isAlive() || g.level()!=source.level() || g.distanceToSqr(source)>16*16) continue;
            if(g.t!=team) {
                var clue=hearing(g,source,16);
                if(clue==null) continue;
                g.reloadAt=clue;
                g.reloadUntil=g.tickCount+26;
                if(g.focus==null) g.alert(clue,24);
            } else if(g.distanceToSqr(source)<nearest && g.progress==0 && g!=state().defuser && !g.supporting
                    && !RoundLoot.current(g.pack) && g.tickCount>=g.coverUntil && hearing(g,source,12)!=null) {
                cover=g;
                nearest=g.distanceToSqr(source);
            }
        }
        if(cover==null) return;
        var lane=source instanceof Guard bot && bot.focus!=null?bot.lastVisible:null;
        if(lane==null) lane=source.position().add(source.getLookAngle().multiply(1,0,1).scale(9));
        cover.coverUntil=cover.tickCount+30;
        if(cover.focus==null && cover.tickCount>=cover.until) cover.alert(lane,30);
    }
    // One order per squad, on the live round clock. Only teammates and recent sightings are inputs.
    static void direct(net.minecraft.server.level.ServerLevel level,int remaining) {
        var roomState=state();
        int now=RoundUtility.now();
        if(now%5!=0 || roomState.live.isEmpty()) return;
        var attackers=roomState.live.values().stream().filter(g->g.t && g.isAlive() && g.goal!=null).toList();
        if(attackers.isEmpty()) return;
        var lead=attackers.get(0);
        var holder=attackers.stream().filter(g->RoundLoot.current(g.pack)).findFirst().orElse(null);
        var human=holder==null?level.players().stream().filter(p->RoundDemo.inPlay(p) && RoundDemo.attacker(p)
                && RoundLoot.carries(p)).findFirst().orElse(null):null;
        if(holder==null && human==null) return;
        if(human==null) {roomState.humanCarrier=null;roomState.carrierOrigin=null;}
        else if(!human.getUUID().equals(roomState.humanCarrier)) {
            roomState.humanCarrier=human.getUUID();
            roomState.carrierOrigin=human.position();
        }
        var origin=human!=null?human.position():holder.position();
        int ready=0,burst=0;
        boolean breach=false,sealed=false;
        for(var bot:attackers) {
            if(bot.twoSites() && bot.focus==null && Arena.inside(bot.alternateSite,bot.blockPosition(),false))
                roomState.command.clearLane(!bot.siteB,now);
            if(bot.route==BotTactics.Route.FAKE || bot.route==BotTactics.Route.LURK) continue;
            if(bot.distanceToSqr(bot.goal)<=16*16) {
                ready++;
                if(bot.atTargetSite() || bot.focus!=null) breach=true;
                var sight=bot.goal.add(0,1,0);
                if(RoundUtility.clearLine(bot,bot.getEyePosition(),sight)
                        && (RoundUtility.burning(bot.goal) || RoundUtility.obscured(bot.getEyePosition(),sight))) sealed=true;
                burst=Math.max(burst,bot.flashUntil);
            }
        }
        if(lead.twoSites()) {
            double other=origin.distanceTo(lead.alternate);
            boolean intent=human!=null && (Arena.inside(lead.alternateSite,human.blockPosition(),false)
                    || origin.distanceToSqr(roomState.carrierOrigin)>36 && other+5<origin.distanceTo(lead.goal)
                    && other+3<roomState.carrierOrigin.distanceTo(lead.alternate));
            boolean committed=holder!=null && (holder.progress>0 || holder.atTargetSite());
            if(roomState.command.rotate(now,remaining,other,human!=null,intent,sealed,committed)) {
                roomState.attackB=!roomState.attackB;
                for(var bot:attackers) if(bot.twoSites() && bot.siteB!=roomState.attackB) bot.changeSite();
                if(human!=null) roomState.carrierOrigin=origin;
                PixelStrike.LOGGER.debug("AI rotate target={} human={} remaining={}",roomState.attackB?"B":"A",human!=null,remaining);
                return;
            }
        }
        roomState.command.assemble(now,remaining,attackers.size(),ready,breach,burst);
    }
    private static long countAlive(boolean team) {
        return state().live.values().stream().filter(g->g.t==team && g.isAlive()).count();
    }
    private static Guard runner(Vec3 pos,boolean team) {
        Guard best=null;
        double min=Double.MAX_VALUE;
        for(var g:state().live.values()) if(g.t==team && g.isAlive()) {
            double cost=BotRules.recoveryCost(g.position().distanceTo(pos),g.getY()-pos.y,g.tickCount<g.retryAfter);
            if(cost<min) {best=g;min=cost;}
        }
        return best;
    }
    static boolean issue(ItemStack pack) {
        for(var g:state().live.values()) if(g.t) {g.pack=pack; return true;}
        return false;
    }
    static void heardPlant(net.minecraft.server.level.ServerLevel level,Vec3 pos) {
        if(!RoundDemo.botPlay()) return;
        for(var g:state().live.values()) if(!g.t && g.isAlive() && g.level()==level && g.distanceToSqr(pos)<24*24) {
            g.alert(pos,30);
            g.utility.heardObjective(pos);
        }
    }

    // A tap sounds identical to a committed defuse. Only nearby attackers hear it.
    static void heardTap(net.minecraft.server.level.ServerLevel level) {
        if(!RoundDemo.botPlay()) return;
        var bomb=DemoC4.center();
        Guard nearest=null;
        for(var g:state().live.values()) {
            if(!g.t || !g.isAlive() || g.level()!=level || g.distanceToSqr(bomb)>=C4Sound.TAP_RANGE*C4Sound.TAP_RANGE) continue;
            g.alert(bomb,30);
            g.utility.heardObjective(bomb);
            if(nearest==null || g.distanceToSqr(bomb)<nearest.distanceToSqr(bomb)) nearest=g;
        }
        if(nearest!=null && nearest.tickCount>=nearest.tapCooldown) {
            nearest.tapCooldown=nearest.tickCount+45;
            nearest.checkBombAt=nearest.tickCount+5+nearest.getRandom().nextInt(9);
            nearest.checkBombUntil=nearest.checkBombAt+22;
        }
    }

    static boolean defuse(boolean free) {
        var roomState=state();
        if(!free) roomState.defuser=null;
        for(var g:roomState.live.values()) if(!g.t && g.isAlive()) {
            int duration=g.loadout.kit()?HoldClock.KIT_DURATION:HoldClock.DURATION;
            int need=duration-g.progress;
            if(!free || g!=roomState.defuser || !g.closeToBomb() || RoundUtility.burning(g.position())
                    || !("defuse".equals(g.task) || "bait".equals(g.task))
                    || !g.commit(DemoC4.ticksLeft(),need,g.defuseThreat())) {
                if(g==roomState.defuser && g.progress>0) roomState.defuser=null;
                g.progress=0;
                g.baitUntil=0;
                continue;
            }
            if(g.waitForPeek()) continue;
            if(g.progress==0) C4Sound.defuse((net.minecraft.server.level.ServerLevel)g.level());
            if(g.progress==0 && !roomState.tapConsidered) {
                roomState.tapConsidered=true;
                boolean recent=g.lastEnemy!=null && g.tickCount-g.lastEnemyHidden<100
                        || g.clue!=null && g.tickCount<g.until;
                if(BotTactics.fake(DemoC4.ticksLeft(),duration,RoundDemo.survivors(false),
                        RoundDemo.survivors(true),recent,g.getRandom().nextInt(100))) {
                    g.beginTap();
                    PixelStrike.LOGGER.info("AI fake defuse #{} left={} kit={}",number(g.key),DemoC4.ticksLeft(),g.loadout.kit());
                    continue;
                }
            }
            if(g.progress==0) ObjectiveAction.start(g);
            if(++g.progress>=duration) {RoundDemo.botDefused(g.key);return true;}
        }
        return false;
    }

    public static final class Guard extends PathfinderMob implements IEntityAdditionalSpawnData {
        private byte skin;
        public byte skin() {return skin;}
        @Override public Packet<ClientGamePacketListener> getAddEntityPacket() {
            return NetworkHooks.getEntitySpawningPacket(this);
        }
        @Override public void writeSpawnData(FriendlyByteBuf buf) {buf.writeByte(skin);}
        @Override public void readSpawnData(FriendlyByteBuf buf) {
            skin=buf.isReadable()?buf.readByte():0;
        }

        UUID key;
        boolean t;
        Shop.BotLoadout loadout;
        BotGun gun;
        private final BotUtility utility=new BotUtility();
        int shots,hits,reloads,stalls;
        private int skill;
        BotTactics.Role role=BotTactics.Role.RIFLE;
        private BotTactics.Personality persona=BotTactics.Personality.BALANCED;
        BotMind mind=new BotMind();
        private final BotContact.Route routeProgress=new BotContact.Route();
        private int reloadUntil,coverUntil,blockedUntil,shiftUntil,nextShift;
        private Vec3 reloadAt,shiftTo;
        private final Map<LivingEntity,Vec3> visiblePoints=new IdentityHashMap<>();
        private int sampleTick=-1;
        private int retakePenaltyUntil, settleUntil;
        private int retryAfter, until, loudUntil, heard, searches, pickups, swaps;
        private int skipLoot,nextPath, nextPatrol, guardUntil, detourUntil;
        private Vec3 clue, patrol, guardSpot, destination, alertAt, sprayAt;
        private int alertUntil, nextSpray, sprayLeft;
        private BotTactics.GunKind heardGun=BotTactics.GunKind.OTHER;
        private int heardGunUntil;
        private BotTactics.Maneuver maneuver=BotTactics.Maneuver.NONE;
        private final BotContact.JumpPeek jumpPeek=new BotContact.JumpPeek();
        private int maneuverUntil, nextManeuver, maneuverSide;
        private Vec3 maneuverAt;
        private UUID lastEnemy;
        private Vec3 lastEnemyPos, prefireAt;
        private int lastEnemyHidden, repeekCount, previousSeen, reactionTicks, nextRepick, prefireLeft, prefireNext;
        private String task="spawn";
        private ItemEntity loot;
        private boolean searchedResult;
        private final Set<Integer> unreachableLoot=new HashSet<>();
        private boolean entered,escort,supporting;
        private Vec3 enemyBase,escape;
        private int nextEscape;
        private UUID focus;
        ItemStack pack=ItemStack.EMPTY;
        int progress;
        private int liveStart=-1;
        private Vec3 baitLane;
        private int baitUntil,checkBombAt,checkBombUntil,tapCooldown;

        // Show the reach and first contact, then free the hands while watching the lane.
        // This clock must never credit any ticks towards a real defuse.
        private static final int BAIT_TICKS=16, CONTACT_TICKS=7;
        void beginTap() {
            baitUntil=tickCount+BAIT_TICKS;
            ObjectiveAction.start(this);
        }
        int tapElapsed() {
            int elapsed=tickCount+BAIT_TICKS-baitUntil;
            return baitUntil>0 && elapsed>=0 && elapsed<CONTACT_TICKS?elapsed:-1;
        }
        private boolean waitForPeek() {
            if(tickCount>=baitUntil) return false;
            int duration=loadout.kit()?HoldClock.KIT_DURATION:HoldClock.DURATION;
            if(BotTactics.waitAfterTap(DemoC4.ticksLeft(),duration,RoundDemo.survivors(true),baitUntil-tickCount))
                return true;
            baitUntil=0;
            return false;
        }

        private boolean challengeTap() {
            if(!t || tickCount<checkBombAt || tickCount>=checkBombUntil) return false;
            var bomb=DemoC4.center();
            if(GuardPosts.visible(this,position(),bomb)) hold("check-bomb");
            else travel("check-bomb",bomb,1.32);
            lookAtLane(bomb);
            return true;
        }
        int[] site,alternateSite;
        Vec3 goal,alternate;
        private Vec3 post;
        private boolean atBomb;
        private int checkPost;
        private int nextAngle,nextContact;
        private Vec3 preaim,entry;
        private BotAngles angles() {return t?state().attackAngles:state().defenseAngles;}

        private void lookAtLane(Vec3 feet) {
            getLookControl().setLookAt(feet.x,feet.y+1.48,feet.z,10+skill*2,10);
        }

        // Read a few nodes ahead before clearing a turn. Never override combat or a throw.
        private void clearCorner() {
            if(skill==3 || progress>0) return;
            if(clue!=null && tickCount<until) {lookAtLane(clue);return;}
            var path=getNavigation().getPath();
            if(path==null || path.isDone()) return;
            if(tickCount>=nextAngle || preaim==null) {
                nextAngle=tickCount+6;
                int i=Math.min(path.getNextNodeIndex()+4,path.getNodeCount()-1);
                var ahead=path.getEntityPosAtNode(this,i);
                var known=RoundDemo.ffa()?null:angles().approach(position(),ahead);
                preaim=known!=null && GuardPosts.visible(this,position(),known.add(0,1.48,0))?known:ahead;
            }
            if(preaim!=null && distanceToSqr(preaim)>2) lookAtLane(preaim);
        }

        private Vec3 entryFor(Vec3 target) {
            if(enemyBase==null) return null;
            var known=angles().approach(target,enemyBase);
            if(known!=null) return known;
            return GuardPosts.opening(this,target,enemyBase,state().bounds);
        }

        private boolean siteB;
        private boolean twoSites() {return goal!=null && alternate!=null && site!=null && alternateSite!=null;}
        private BotTactics.Route route=BotTactics.Route.DIRECT;
        private int wing;
        private Vec3 staging;
        private Vec3 peek,reported,flashAt,lastVisible;
        private int swingAt,swingEnd,nextCall,flashUntil,nextCheck;
        private Guard partner;
        private boolean pointMan,saving,plantFeint;
        private int probeUntil,fakeStart=-1,checkLaneAt,chooseBy,feintUntil,knifeUntil;
        private Vec3 probe,approach,plantSpot;
        private ItemStack holstered=ItemStack.EMPTY;
        private LivingEntity knifeTarget;
        private int knifeReady,nextKnife;

        boolean silentStep() {
            if(!holstered.isEmpty()) return true;
            return t && focus==null && !DemoC4.isActive() && RoundDemo.botPlay()
                    && (task.equals("lurk") || task.equals("split") && goal!=null && distanceToSqr(goal)<18*18
                    || task.equals("advance") && role==BotTactics.Role.LURKER && RoundUtility.now()<500);
        }
        private boolean knifeOpening(LivingEntity target) {
            if(!target.isAlive() || target.level()!=level() || target.isSpectator() || !canHit(target)
                    || !spot(target) || !BotKnife.approach(target.getX()-getX(),target.getY()-getY(),
                    target.getZ()-getZ(),target.getYRot(),target.getYHeadRot(),facing(target))
                    || !visiblePoint(target.getEyePosition()) || RoundUtility.burning(target.position())
                    || friendlyInLine(target.getEyePosition().subtract(getEyePosition()))) return false;
            // Don't put the gun away in front of a second opponent.
            for(var p:((ServerLevel)level()).players())
                if(p!=target && p.isAlive() && !p.isSpectator() && canHit(p) && spot(p)) return false;
            for(var g:state().live.values()) if(g!=target && g.t!=t && g.isAlive() && spot(g)) return false;
            return true;
        }

        private boolean startKnife(LivingEntity target) {
            if(seen!=1 || tickCount<nextKnife || tickCount<alertUntil || hurtTime>0 || !onGround()
                    || boost!=null || RoundUtility.now()<swingEnd || RoundUtility.now()<flashUntil
                    || ObjectiveAction.busy(this) || distanceToSqr(target)>16 || !knifeOpening(target)) return false;
            nextKnife=tickCount+60; // A brief loss of sight must not reroll the same encounter.
            if(!BotKnife.attempt(seen,random.nextInt(10)) || !gun.canHolster()) return false;
            nextKnife=tickCount+180;
            knifeTarget=target;
            knifeUntil=tickCount+32;
            knifeReady=tickCount+BotKnife.drawTicks(reactionTicks);
            holstered=getMainHandItem();
            setItemSlot(EquipmentSlot.MAINHAND,RoundLoot.startingKnife());
            hold("knife");
            return true;
        }

        private boolean knifeStep() {
            if(tickCount>=knifeUntil || !RoundDemo.botPlay() || DemoC4.isActive() || RoundLoot.current(pack)
                    || ObjectiveAction.busy(this) || RoundUtility.burning(position()) || hurtTime>0
                    || tickCount<alertUntil || supporting || boost!=null) return false;
            if(knifeTarget==null) return true; // Let the swing finish before drawing the gun.
            if(!knifeOpening(knifeTarget)) return false;
            var aim=knifeTarget.getEyePosition().add(0,-.12,0);
            getLookControl().setLookAt(aim.x,aim.y,aim.z,28,24);
            if(distanceToSqr(knifeTarget)>2.3*2.3) {
                var rear=knifeTarget.position().subtract(Vec3.directionFromRotation(0,knifeTarget.getYRot()).scale(1.2));
                var stand=GuardPosts.stand(this,BlockPos.containing(rear),state().bounds);
                if(stand==null || Math.abs(stand.y-knifeTarget.getY())>1 || !GuardPosts.visible(this,stand,aim)) return false;
                travel("knife",stand,.68);
            } else {
                hold("knife");
                if(tickCount>=knifeReady && KnifeCombat.backstab(this,knifeTarget)) {
                    knifeTarget=null;
                    knifeUntil=tickCount+7;
                }
            }
            return true;
        }

        private Vec3 lane(Vec3 site) {
            if(tickCount>=checkLaneAt) {
                approach=entryFor(site);
                checkLaneAt=tickCount+50;
            }
            return approach;
        }
        private boolean probe(int now) {
            if(t || now>=probeUntil || supporting || goal==null || enemyBase==null) return false;
            if(clue!=null && tickCount<until || tickCount<alertUntil || distanceToSqr(goal)>18*18 && now>90) {
                probeUntil=0;
                return false;
            }
            if(probe==null) {
                var door=lane(goal);
                if(door!=null) probe=GuardPosts.reachable(this,door,state().bounds);
                if(probe==null) {probeUntil=0;return false;}
            }
            if(distanceToSqr(probe)>2) travel("scout",probe,1.24);
            else {hold("probe");lookAtLane(enemyBase);}
            return true;
        }

        private boolean entry(int now,boolean carrier) {
            if(goal==null || atTargetSite() || now>=RoundClock.PLAY-200) return false;
            double d=distanceToSqr(goal);
            if(d>26*26) return false;
            if(!carrier && d>64 && !state().command.executing(now) && !loadout.utilities().isEmpty()
                    && utility.execute(this,goal,lane(goal),false)) {
                hold("execute");
                return true;
            }
            if(d>(carrier?16*16:12*12) || !state().command.waitForTeam(now,carrier,pointMan)) return false;
            hold(carrier?"wait-entry":"stage");
            lookAtLane(goal);
            return true;
        }

        private void plant(net.minecraft.server.level.ServerLevel w,boolean result) {
            int now=RoundUtility.now();
            boolean hurry=result || RoundClock.PLAY-now<C4Item.PLANT_TICKS+60;
            if(hurry && progress==0 && twoSites() && !atTargetSite() && Arena.inside(alternateSite,blockPosition(),false))
                changeSite();
            if(!result && progress==0 && !hurry && !atTargetSite() && entry(now,true)) return;
            boolean danger=tickCount<alertUntil || tickCount<until || state().command.defenders(siteB,now)>0;
            if(!hurry && progress==0 && site!=null && goal!=null && plantSpot==null && distanceToSqr(goal)<144) {
                var friends=RoundUtility.targets(w).stream().filter(e->e instanceof Guard g?g.t:
                        e instanceof ServerPlayer human && RoundDemo.attacker(human)).toList();
                plantSpot=BotPlant.choose(this,lane(goal),state().bounds,friends,danger);
                chooseBy=now+50;
            }
            boolean adjust=plantSpot!=null && !hurry && (!danger || !atTargetSite()) && progress==0 && now<chooseBy
                    && !RoundUtility.burning(plantSpot) && distanceToSqr(plantSpot)>1.5;
            if(!atTargetSite() || adjust) {
                progress=0;
                travel("plant-route",adjust?plantSpot:goal,1.4);
                return;
            }
            if(progress==0 && now<feintUntil && !hurry) {
                hold("bait-plant");
                lookAtLane(clue!=null?clue:enemyBase!=null?enemyBase:position());
                return;
            }
            hold("plant");
            if(progress==0) {
                ObjectiveAction.start(this);
                C4Sound.plant(w,position());
                if(!plantFeint && !hurry && danger && RoundDemo.survivors(false)>0
                        && RoundDemo.survivors(false)<=2 && now<RoundClock.PLAY-260 && nearbySupport()!=null
                        && random.nextInt(100)<25) {
                    plantFeint=true;
                    feintUntil=now+24;
                }
            }
            if(++progress>=C4Item.PLANT_TICKS) DemoC4.plant(w,key,position().add(0,.5,0),DemoC4.DEFAULT_SECONDS);
            else if(feintUntil>now && now+16>=feintUntil) progress=0;
        }
        private int clearStep;
        private Vec3 corner;

        private Guard nearbySupport() {
            Guard best=null;
            double nearest=Double.MAX_VALUE;
            int now=RoundUtility.now();
            for(var g:state().live.values()) {
                if(g==this || g.t!=t || !g.isAlive() || g==state().defuser || g.focus!=null) continue;
                double d=distanceToSqr(g);
                if(d<nearest && BotTactics.canAssist(d,g.progress,now<g.swingEnd || now<g.flashUntil,
                        RoundLoot.current(g.pack),g.supporting)) {best=g;nearest=d;}
            }
            return best;
        }

        // A call carries one last-known position. It cannot grant a target or bypass spot().
        private void pair(Vec3 contact,boolean trade) {
            int now=RoundUtility.now();
            if(now<nextCall || !RoundDemo.botPlay() || DemoC4.isActive()) return;
            nextCall=now+48;
            var mate=nearbySupport();
            if(mate==null || mate.distanceToSqr(contact)>24*24) return;
            int sign=(getId()&1)==0?1:-1;
            mate.swing(contact,-sign,now+(trade?1:4));
            if(!trade && mate.swingEnd>now && !RoundLoot.current(pack) && !supporting && this!=state().defuser)
                swing(contact,sign,now+4);
        }

        private void swing(Vec3 contact,int side,int start) {
            var dest=GuardPosts.reachable(this,BotTactics.shoulder(position(),contact,side),state().bounds);
            if(dest==null) dest=GuardPosts.reachable(this,position().lerp(contact,.3),state().bounds);
            if(dest==null) return;
            peek=dest;reported=contact;
            swingAt=start;swingEnd=start+22;
            nextCall=swingEnd+32;
        }

        Guard flashSupport() {return nearbySupport();}

        void callFlash(Vec3 at,int burst,Guard support) {
            utility.prepareTurn(at,burst);
            partner=support;
            if(partner==null || partner.distanceToSqr(at)>32*32) {partner=null;return;}
            partner.flashAt=at;
            partner.flashUntil=burst+4;
            partner.utility.prepareTurn(at,burst);
        }

        void flashBurst(Vec3 at) {
            if(partner!=null && partner.isAlive() && partner.flashAt!=null && partner.flashAt.distanceToSqr(at)<36) {
                partner.flashUntil=0;
                partner.swing(at,(getId()&1)==0?1:-1,RoundUtility.now());
            }
            partner=null;
        }

        private boolean coordinated(int now) {
            if(flashAt!=null && now<flashUntil) {
                hold("wait-flash");
                if(!utility.turnAway(this)) lookAtLane(flashAt);
                return true;
            }
            if(peek==null || now>=swingEnd) return false;
            if(now<swingAt) hold("pair-ready");
            else if(distanceToSqr(peek)>.7 && !RoundUtility.burning(peek)) {
                travel("peek",peek,1.42);
                if(skill!=3 && maneuver==BotTactics.Maneuver.JUMP && peek==maneuverAt) tryJumpPeek();
            }
            else hold("trade");
            lookAtLane(reported);
            return true;
        }

        private boolean openingMove(int now) {
            if(route==BotTactics.Route.DIRECT || !twoSites()) return false;
            boolean fake=route==BotTactics.Route.FAKE;
            boolean lurk=route==BotTactics.Route.LURK;
            int limit=BotTactics.deadline(route);
            if(now>=limit || RoundDemo.survivors(true)<2 || atTargetSite()) {
                route=BotTactics.Route.DIRECT;
                return false;
            }
            if(staging==null) {
                var axis=goal.subtract(position()).multiply(1,0,1).normalize();
                var spot=switch(route) {
                    case FAKE -> position().lerp(alternate,.85);
                    case LURK -> position().lerp(alternate,.55);
                    case DEFAULT -> position().lerp(goal,.45).add(-axis.z*wing*5,0,axis.x*wing*5);
                    default -> position().lerp(goal,.72).add(-axis.z*wing*9,0,axis.x*wing*9);
                };
                staging=GuardPosts.reachable(this,spot,state().bounds);
                if(staging==null) {route=BotTactics.Route.DIRECT;return false;}
            }
            if(fake && distanceToSqr(alternate)<25*25 && !loadout.utilities().isEmpty()
                    && utility.execute(this,alternate,lane(alternate),true)) {
                hold("fake-utility");return true;
            }
            if(distanceToSqr(staging)>4) {
                travel(fake?"fake":lurk?"lurk":route==BotTactics.Route.SPLIT?"split":"default",staging,1.35);
                return true;
            }
            if(fake) {
                if(fakeStart<0) fakeStart=now;
                if(now-fakeStart<40 && !state().command.executing(now)) {
                    hold("fake-contact");
                    var angle=lane(alternate);
                    var at=(angle==null?alternate:angle).add(0,1.35,0);
                    lookAtLane(alternate);
                    if((now-fakeStart)%14==0 && RoundUtility.clearLine(this,getEyePosition(),at)
                            && at.distanceToSqr(getEyePosition())>16) gun.fireAt(at,.25,1,skill);
                    return true;
                }
                if(focus==null && distanceToSqr(alternate)<256 && GuardPosts.visible(this,position(),alternate.add(0,1,0)))
                    state().command.clearLane(!siteB,now);
                checkLaneAt=0;
                route=BotTactics.Route.DIRECT;
                return false;
            }
            if(route==BotTactics.Route.SPLIT) {route=BotTactics.Route.DIRECT;return false;}
            hold(lurk?"lurk":"default");
            lookAtLane(lurk?alternate:goal);
            return true;
        }

        private boolean clearSite(int now) {
            if(goal==null || (clearStep>=2 && now>=nextCheck) || distanceToSqr(goal)>144 || now>RoundClock.PLAY-200) return false;
            if(now>=nextCheck) {
                var forward=goal.subtract(position()).multiply(1,0,1).normalize();
                int side=((getId()+clearStep++)&1)==0?1:-1;
                corner=goal.add(-forward.z*side*4,0,forward.x*side*4);
                nextCheck=now+8;
            }
            hold("clear");
            lookAtLane(corner);
            return true;
        }

        private boolean saveWeapon() {
            if(progress>0 || closeToBomb() || Defuse.humanWorking() || RoundDemo.survivors(false)>1) {
                saving=false;
                return false;
            }
            if(tickCount%10==0) saving=RoundDemo.shouldSave(loadout.kit(),
                    position().distanceTo(DemoC4.center()),Shop.weaponValue(loadout.primary()));
            if(!saving) return false;
            if(tickCount>=nextEscape) {
                nextEscape=tickCount+35;
                var dest=net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(this,14,4,DemoC4.center());
                if(dest!=null && dest.distanceToSqr(DemoC4.center())>distanceToSqr(DemoC4.center())
                        && (state().bounds.length==0 || Arena.inside(state().bounds,BlockPos.containing(dest),true))) escape=dest;
            }
            if(escape!=null) travel("save",escape,1.4);
            else hold("save");
            return true;
        }

        private void changeSite() {
            if(t) {
                clue=null;
                until=prefireLeft=sprayLeft=0;
                prefireAt=null;
                plantFeint=false;
                feintUntil=0;
            }
            plantSpot=null;
            approach=null;
            probe=null;
            probeUntil=0;
            checkLaneAt=0;
            siteB=!siteB;
            route=BotTactics.Route.DIRECT;
            staging=null;
            clearStep=nextCheck=0;
            peek=null;
            flashUntil=swingEnd=0;
            var old=goal;goal=alternate;alternate=old;
            var zone=site;site=alternateSite;alternateSite=zone;
            entered=false;
            post=null;
        }
        private void rotateAttack() {
            state().command.blocked(RoundUtility.now());
        }
        private boolean atTargetSite() {
            return site==null || Arena.inside(site,blockPosition(),false);
        }
        private int scoutUntil,repickAt,groupUntil,smokeRecovery;

        private boolean canFinish() {
            return !RoundUtility.burning(position()) && BotTactics.canFinish(DemoC4.ticksLeft(),
                    loadout.kit(),progress,getEyePosition().distanceTo(Defuse.modelCenter(DemoC4.center())));
        }

        private LivingEntity defuseThreat() {
            LivingEntity nearest=null;
            var w=(net.minecraft.server.level.ServerLevel)level();
            for(var p:w.players()) if(canHit(p) && p.isAlive() && !p.isSpectator() && spot(p)
                    && (nearest==null || distanceToSqr(p)<distanceToSqr(nearest))) nearest=p;
            for(var g:state().live.values()) if(g.t!=t && g.isAlive() && spot(g)
                    && (nearest==null || distanceToSqr(g)<distanceToSqr(nearest))) nearest=g;
            return nearest;
        }

        private boolean covered(LivingEntity threat) {
            for(var mate:state().live.values())
                if(mate!=this && !mate.t && mate.isAlive() && mate.distanceToSqr(this)<=14*14
                        && !RoundUtility.burning(mate.position()) && mate.spot(threat)) return true;
            for(var p:((net.minecraft.server.level.ServerLevel)level()).players())
                if(RoundDemo.participant(p) && !RoundDemo.attacker(p) && RoundDemo.inPlay(p)
                        && p.isAlive() && !p.isSpectator() && p.distanceToSqr(this)<=14*14
                        && TeamRadar.sees(p,threat.getEyePosition())) return true;
            return false;
        }

        private boolean commit(int left,int need,LivingEntity threat) {
            if(RoundUtility.now()<smokeRecovery) return false;
            return BotTactics.defuseSafe(threat==null?Double.POSITIVE_INFINITY:distanceTo(threat),
                    left,need,progress,threat!=null && covered(threat));
        }

        boolean seesEnemy(net.minecraft.server.level.ServerLevel w) {
            for(var e:w.players()) if(e!=null && canHit(e) && e.isAlive() && !e.isSpectator() && spot(e)) return true;
            for(var g:state().live.values()) if(g!=this && g.t!=t && g.isAlive() && spot(g)) return true;
            return false;
        }

        float aggression() {
            float base=persona==BotTactics.Personality.AGGRESSIVE?1f:persona==BotTactics.Personality.CONSERVATIVE?-1f:0f;
            return BotMind.clamp(base+(mind==null?0:mind.aggression()),-1.6f,1.6f);
        }

        void alert(Vec3 at,int ticks) {
            if(at==null) return;
            alertAt=at;
            alertUntil=Math.max(alertUntil,tickCount+ticks);
            clue=at;
            jumpPeek.cue(tickCount,false);
            until=Math.max(until,tickCount+ticks);
        }

        private int turnYaw(int normal) {
            return tickCount<alertUntil?Math.max(normal,40):normal;
        }

        private int turnPitch(int normal) {
            return tickCount<alertUntil?Math.max(normal,35):normal;
        }

        private void tryJumpPeek() {
            if(clue!=reported || tickCount>=until || getNavigation().isDone()
                    || !onGround() || horizontalCollision || onClimbable() || isInWater()) return;
            var step=jumpPeek.stride(tickCount,position(),peek);
            if(step==null) return;
            var target=reported.add(0,1.48,0);
            if(RoundUtility.sees(this,target) && BotContact.JumpPeek.gainsSight(getEyePosition(),target,step,
                    getBoundingBox(),box->level().noCollision(this,box),
                    (from,to)->RoundUtility.clearLine(this,from,to) && !RoundUtility.obscured(from,to)))
                getJumpControl().jump();
        }

        /** Pick a shoulder peek, jump swing or wide swing based on the last heard gun kind. */
        private boolean combatManeuver() {
            if(maneuver!=BotTactics.Maneuver.NONE) {
                if(tickCount>=maneuverUntil || maneuverAt==null || distanceToSqr(maneuverAt)<1) {
                    maneuver=BotTactics.Maneuver.NONE;
                } else {
                    double speed=maneuver==BotTactics.Maneuver.WIDE?1.45:maneuver==BotTactics.Maneuver.JUMP?1.4:1.3;
                    travel(maneuver==BotTactics.Maneuver.WIDE?"wide":maneuver==BotTactics.Maneuver.JUMP?"jump-peek":"peek",maneuverAt,speed);
                    return true;
                }
            }
            if(tickCount<nextManeuver || clue==null || tickCount>=until) return false;
            double d=distanceToSqr(clue);
            if(d<25 || d>900) return false;
            if(RoundUtility.obscured(getEyePosition(),clue.add(0,1.1,0))) return false;
            var kind=tickCount<heardGunUntil?heardGun:BotTactics.GunKind.OTHER;
            nextManeuver=tickCount+40;
            var choice=BotTactics.maneuver(kind,aggression(),getRandom().nextInt(100));
            if(choice==BotTactics.Maneuver.NONE) return false;
            if(skill!=3 && choice==BotTactics.Maneuver.JUMP && !jumpPeek.fresh(tickCount))
                choice=BotTactics.Maneuver.SHOULDER;
            var forward=clue.subtract(position()).multiply(1,0,1);
            if(forward.lengthSqr()<.1) forward=Vec3.directionFromRotation(0,getYRot());
            forward=forward.normalize();
            int side=maneuverSide==0?(getRandom().nextBoolean()?1:-1):-maneuverSide;
            double sideDistance=choice==BotTactics.Maneuver.WIDE?6:choice==BotTactics.Maneuver.JUMP?4:2.5;
            double forwardDistance=choice==BotTactics.Maneuver.WIDE?1:choice==BotTactics.Maneuver.JUMP?2.5:1.5;
            Vec3 dest=null;
            for(int attempt=0;attempt<4 && dest==null;attempt++) {
                int s=attempt%2==0?side:-side;
                double sd=sideDistance*(attempt<2?1:.7);
                double fd=forwardDistance*(attempt<2?1:.6);
                var wanted=position().add(-forward.z*s*sd,0,forward.x*s*sd).add(forward.scale(fd));
                dest=GuardPosts.reachable(this,wanted,state().bounds);
            }
            if(dest==null) return false;
            maneuver=choice;
            maneuverAt=dest;
            maneuverSide=side;
            int duration=choice==BotTactics.Maneuver.WIDE?26:choice==BotTactics.Maneuver.JUMP?22:16;
            maneuverUntil=tickCount+duration;
            nextManeuver=tickCount+60+getRandom().nextInt(50);
            int now=RoundUtility.now();
            peek=dest;
            reported=clue;
            swingAt=now;
            swingEnd=now+duration;
            if(choice==BotTactics.Maneuver.JUMP) {
                if(skill==3) {
                    if(onGround()) getJumpControl().jump();
                } else {
                    jumpPeek.start(tickCount,position());
                    travel("peek",peek,1.42);
                    lookAtLane(reported);
                }
            }
            return true;
        }

        /** Pre-fire the corner when the same enemy peeks from the same spot twice. */
        private boolean counterPeek(net.minecraft.server.level.ServerLevel w) {
            if(prefireLeft>0 && prefireAt!=null && tickCount>=prefireNext) {
                if(tickCount-lastEnemyHidden<=45) {
                    var point=prefireAt.add(0,1.2,0);
                    var clip=w.clip(new net.minecraft.world.level.ClipContext(getEyePosition(),point,
                            net.minecraft.world.level.ClipContext.Block.COLLIDER,
                            net.minecraft.world.level.ClipContext.Fluid.NONE,this));
                    if(clip.getType()!=net.minecraft.world.phys.HitResult.Type.MISS) prefireLeft=0;
                    else {
                        int gap=gun.fireAt(prefireAt.add(0,1.0,0),.45,2.2,skill);
                        prefireNext=tickCount+Math.max(4,gap);
                        prefireLeft--;
                    }
                } else prefireLeft=0;
                if(prefireLeft>0) {hold("prefire");return true;}
            }
            if(repeekCount>=1 && tickCount<lastEnemyHidden+40 && tickCount>=nextRepick) {
                nextRepick=tickCount+80;
                post=null;
            }
            return false;
        }

        /** Blind fire toward a smoke-covered clue. Never tracks the actual entity. */
        private boolean blindSpray(net.minecraft.server.level.ServerLevel w) {
            if(sprayLeft>0) {
                if(sprayAt!=null && tickCount>=nextSpray) {
                    double spread=8+4*Math.max(0,aggression());
                    nextSpray=tickCount+Math.max(5,gun.fireAt(sprayAt,2.4,spread,skill));
                    if(--sprayLeft<=0) nextSpray=tickCount+40+getRandom().nextInt(60);
                }
                hold("spray");
                return true;
            }
            if(tickCount<nextSpray || clue==null || tickCount>=until) return false;
            double d=distanceToSqr(clue);
            if(d<36 || d>900) return false;
            if(Shop.weaponValue(getMainHandItem())>4000) return false;
            var point=clue.add(0,1.1,0);
            if(!RoundUtility.obscured(getEyePosition(),point)) return false;
            var clip=w.clip(new net.minecraft.world.level.ClipContext(getEyePosition(),point,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE,this));
            if(clip.getType()!=net.minecraft.world.phys.HitResult.Type.MISS) return false;
            nextSpray=tickCount+40;
            if(getRandom().nextInt(100)>=22+22*Math.max(0,aggression())) return false;
            sprayAt=point;
            sprayLeft=3+getRandom().nextInt(3);
            nextSpray=tickCount;
            hold("spray");
            return true;
        }

        private boolean scoutDue() {
            float a=aggression();
            int start=a>.5f?300:a<-.4f?900:620;
            int gap=a>.5f?180:a<-.4f?500:300;
            return tickCount>start && (tickCount/gap)%2==0;
        }

        private double chaseLimit() {
            float a=aggression();
            return a>.35f?48*48:a<-.35f?0:24*24;
        }

        private boolean giveUpDefuse() {
            if(canFinish() || Defuse.humanCanFinish(DemoC4.ticksLeft())) return false;
            // A CT without a kit can still protect a successful teammate's attempt.
            for(var mate:state().live.values())
                if(mate!=this && !mate.t && mate.isAlive() && mate.canFinish()) return false;
            int need=(loadout.kit()?HoldClock.KIT_DURATION:HoldClock.DURATION)-progress;
            int margin=switch(persona) {
                case CONSERVATIVE -> 1000;
                case BALANCED -> 60;
                case AGGRESSIVE -> 20;
            };
            return DemoC4.ticksLeft()<=need+margin;
        }

        private Vec3 refuge;
        private int nextRefuge;
        private void evacuate(boolean fire,boolean bomb) {
            String mode=fire?"evade-fire":"escape";
            if(!mode.equals(task) || refuge!=null && RoundUtility.burning(refuge)) {
                refuge=null;
                nextRefuge=tickCount;
            }
            if(tickCount>=nextRefuge && (refuge==null || getNavigation().isDone() || distanceToSqr(refuge)<2)) {
                nextRefuge=tickCount+8;
                var origin=position();
                var away=bomb?origin.subtract(DemoC4.center()).multiply(1,0,1).normalize():Vec3.ZERO;
                if(away.lengthSqr()<.1) away=Vec3.directionFromRotation(0,getYRot());
                refuge=null;
                var wave=bomb && !fire?DemoC4.wave():null;
                if(wave!=null) {
                    // nearest reachable spot with zero expected damage, including cover behind walls
                    for(double range:new double[]{6,10,16,24,34}) {
                        for(int i=0;i<8;i++) {
                            var dir=away.yRot((float)(i*Math.PI/4));
                            var wanted=origin.add(dir.scale(range));
                            if(wave.lossAt(wanted,1000f)>0) continue;
                            var feet=GuardPosts.reachable(this,wanted,state().bounds);
                            if(feet!=null && (refuge==null || feet.distanceToSqr(origin)<refuge.distanceToSqr(origin))) refuge=feet;
                        }
                        if(refuge!=null) break;
                    }
                }
                if(refuge==null) {
                    double bestLoss=Double.MAX_VALUE, bestDist=bomb?distanceToSqr(DemoC4.center()):0;
                    for(int i=0;i<14;i++) {
                        int turn=i%7;
                        double angle=(turn%2==0?1:-1)*((turn+1)/2)*(fire?1.04:.51);
                        var dir=away.yRot((float)angle);
                        double range=fire?(i<7?4:8):(i<7?12:4);
                        var wanted=origin.add(dir.scale(range));
                        if(bomb && !fire && wanted.distanceToSqr(DemoC4.center())<=distanceToSqr(DemoC4.center())) continue;
                        var feet=GuardPosts.reachable(this,wanted,state().bounds);
                        if(feet==null) continue;
                        if(wave==null) {refuge=feet;break;}
                        float loss=wave.lossAt(feet,1000f);
                        double dist=feet.distanceToSqr(DemoC4.center());
                        if(loss<bestLoss || loss==bestLoss && dist>bestDist) {bestLoss=loss;bestDist=dist;refuge=feet;}
                    }
                }
            }
            if(refuge!=null) travel(mode,refuge,1.5);
            else hold(mode);
        }

        private boolean retaking() {
            if(Defuse.humanWorking()) {
                state().defuser=null;
                return false;
            }
            int now=RoundUtility.now();
            if(state().defuser!=null && state().defuser.isAlive() && state().defuser.canFinish() &&
                    (state().defuser.progress>0 || state().defuser.baitUntil>state().defuser.tickCount || now<state().defuser.repickAt))
                return state().defuser==this;
            Guard next=null;
            double best=Double.MAX_VALUE;
            for(var mate:state().live.values()) {
                if(mate.t || !mate.isAlive() || !mate.canFinish()) continue;
                double cost=CtTactics.cost(mate.role,mate==state().defuser,mate.position().distanceTo(DemoC4.center()),
                        mate.loadout.kit(),mate.tickCount<mate.retakePenaltyUntil,mate.closeToBomb(),
                        mate.seesEnemy((net.minecraft.server.level.ServerLevel)mate.level()));
                if(cost<best) {best=cost;next=mate;}
            }
            if(state().defuser!=null && state().defuser!=next) state().defuser.progress=state().defuser.baitUntil=0;
            state().defuser=next;
            if(next!=null) next.repickAt=now+6;
            return state().defuser==this;
        }

        private void returnToBomb() {
            var center=DemoC4.center();
            double distance=position().distanceTo(center);
            int left=DemoC4.ticksLeft(),now=RoundUtility.now();
            int duration=loadout.kit()?HoldClock.KIT_DURATION:HoldClock.DURATION;
            if(CtTactics.smoke(left,duration,UtilityItem.Kind.SMOKE.fuse,distance)
                    && RoundDemo.survivors(true)>0 && !RoundUtility.smothered(center)
                    && utility.setup(this,UtilityItem.Kind.SMOKE,center)) {
                smokeRecovery=now+10;
                hold("throw");
                return;
            }
            if(groupUntil>=0 && clue!=null && tickCount<until) {
                double backup=Double.MAX_VALUE;
                for(var mate:state().live.values()) if(!mate.t && mate!=this && mate.isAlive()
                        && mate.tickCount>=mate.retakePenaltyUntil && mate.distanceToSqr(this)<=9*9)
                    backup=Math.min(backup,mate.position().distanceTo(center));
                for(var p:((net.minecraft.server.level.ServerLevel)level()).players())
                    if(RoundDemo.inPlay(p) && !RoundDemo.attacker(p) && p.isAlive()
                            && !p.isSpectator() && p.distanceToSqr(this)<=9*9)
                        backup=Math.min(backup,p.position().distanceTo(center));
                if(CtTactics.group(left,duration,distance,backup,clue.distanceToSqr(center)<24*24)) {
                    if(groupUntil==0) groupUntil=now+12;
                    if(now<groupUntil) {
                        hold("cover");
                        lookAtLane(clue);
                        return;
                    }
                }
            }
            if(groupUntil>0) groupUntil=-1;
            travel("retake",center,1.42);
        }
        private BotBoost boost;
        private int boostAfter,boostCheck;
        private boolean readyToBoost() {
            return boost==null && tickCount>=boostAfter && isAlive() && onGround() && !supporting
                    && focus==null && tickCount>=until && tickCount>=alertUntil
                    && !isInWater() && !onClimbable() && !ObjectiveAction.busy(this)
                    && !RoundUtility.burning(position()) && getPose()==Pose.STANDING;
        }
        private boolean holdingPost() {
            return destination==null && getNavigation().isDone() && getDeltaMovement().horizontalDistanceSqr()<.004;
        }
        private void tryBoost(Vec3 target,boolean planted,String mode) {
            if(t!=planted || tickCount<boostCheck || !RoundDemo.botPlay() || !readyToBoost()) return;
            boostCheck=tickCount+35;
            var angle=lane(target);
            if(!BotBoost.useful(this,angle)) return;
            for(var mate:state().live.values()) {
                if(mate==this || mate.t!=t || mate.level()!=level() || !mode.equals(mate.task)
                        || mate.atBomb!=planted || !planted && siteB!=mate.siteB
                        || !mate.readyToBoost() || distanceToSqr(mate)>25 || Math.abs(getY()-mate.getY())>.15
                        || mate.skill!=3 && (!holdingPost() || !mate.holdingPost())
                        || !hasLineOfSight(mate)) continue;
                boost=mate.boost=new BotBoost(this,mate,angle,mate.skill==3);
                setPose(Pose.CROUCHING);
                break;
            }
        }
        private void endBoost() {
            var pair=boost;
            pair.base.boost=pair.top.boost=null;
            pair.base.boostAfter=pair.base.tickCount+240;
            pair.top.boostAfter=pair.top.tickCount+240;
            if(!ObjectiveAction.busy(pair.base)) pair.base.leaveCrouch();
        }
        private void watch(Vec3 target,boolean planted) {
            String mode=planted?"protect":"defend";
            if(boost!=null && (t!=planted || supporting || distanceToSqr(target)>18*18)) endBoost();
            if(boost!=null) {
                hold("boost");
                if(this==boost.top && !boost.approach()) {endBoost();return;}
                lookAtLane(boost.lane);
                return;
            }
            if(distanceToSqr(target)>18*18) {travel(mode,target,1.35);return;}
            if(atBomb!=planted) {post=null;atBomb=planted;}
            if(post!=null && tickCount>=checkPost) {
                checkPost=tickCount+30+random.nextInt(16);
                if(RoundUtility.burning(post) || !GuardPosts.visible(this,post,target)) post=null;
                else if(enemyBase!=null) {
                    var learned=angles().approach(target,enemyBase);
                    if(learned!=null && GuardPosts.visible(this,post,learned.add(0,1.48,0))) entry=learned;
                }
            }
            if(post==null) {
                var taken=new ArrayList<Vec3>();
                for(var mate:state().live.values()) if(mate!=this && mate.t==t && mate.isAlive()
                        && mate.post!=null && mate.atBomb==planted) taken.add(mate.post);
                getNavigation().stop();
                entry=entryFor(target);
                boolean settle=tickCount<settleUntil && distanceToSqr(target)<=100 && onGround()
                        && !RoundUtility.burning(position()) && GuardPosts.visible(this,position(),target)
                        && taken.stream().noneMatch(v->distanceToSqr(v)<9);
                post=settle?position():GuardPosts.pick(this,target,planted,state().bounds,taken,entry);
                if(entry!=null && !GuardPosts.visible(this,post,entry.add(0,1.48,0))) entry=null;
                checkPost=tickCount+65+random.nextInt(24);
            }
            if(distanceToSqr(post)>=.45 && !(GuardPosts.closeEnough(position(),post)
                    && !RoundUtility.burning(position()) && GuardPosts.visible(this,position(),target))) {
                travel(mode,post,1.28);return;
            }
            hold(mode);
            tryBoost(target,planted,mode);
            var look=planted || enemyBase==null?target:enemyBase;
            if(clue!=null && tickCount<until && (!planted || clue.distanceToSqr(target)<36)) look=clue;
            else if(entry!=null && (!planted || (tickCount+getId()*7)%80<54)) {
                lookAtLane(entry);
                return;
            }
            getLookControl().setLookAt(look.x,planted?look.y:getEyeY(),look.z,turnYaw(18),turnPitch(15));
        }
        private Vec3 defuseStand() {
            var center=DemoC4.center();
            Vec3 best=null;
            double cost=Double.MAX_VALUE;
            for(int i=0;i<8;i++) {
                double angle=i*Math.PI/4;
                var feet=GuardPosts.reachable(this,center.add(3*Math.cos(angle),0,3*Math.sin(angle)),state().bounds);
                if(feet==null || distanceToSqr(feet)>=cost || !canReachBomb(feet.add(0,getEyeHeight(),0))) continue;
                best=feet;
                cost=distanceToSqr(feet);
            }
            return best;
        }
        boolean closeToBomb() {
            return DemoC4.isActive() && canReachBomb(getEyePosition());
        }
        private boolean canReachBomb(Vec3 eye) {
            var center=Defuse.modelCenter(DemoC4.center());
            return eye.distanceToSqr(center)<=BotTactics.DEFUSE_REACH*BotTactics.DEFUSE_REACH &&
                level().clip(new net.minecraft.world.level.ClipContext(eye,Defuse.bounds(DemoC4.center()).clip(eye,center).orElse(center),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this))
                    .getType()==net.minecraft.world.phys.HitResult.Type.MISS;
        }
        private int seen,cooldown;
        Guard(EntityType<? extends PathfinderMob> type,Level world) {
            super(type,world);
            setPersistenceRequired();
            setDropChance(EquipmentSlot.MAINHAND,0);
        }
        @Override protected float getEquipmentDropChance(EquipmentSlot slot) {return 0;}
        @Override public EntityDimensions getDimensions(Pose pose) {
            return pose==Pose.CROUCHING?EntityDimensions.scalable(.6f,1.5f):super.getDimensions(pose);
        }
        @Override protected float getStandingEyeHeight(Pose pose,EntityDimensions size) {
            return pose==Pose.CROUCHING?1.27f:1.62f;
        }
        void leaveCrouch() {
            if(isAlive() && !isRemoved() && getPose()==Pose.CROUCHING && canEnterPose(Pose.STANDING))
                setPose(Pose.STANDING);
        }
        @Override public void push(Entity other) {
            if(boost!=null && (other==boost.top || other==boost.base)) return;
            super.push(other);
        }
        @Override public void move(MoverType type,Vec3 motion) {
            if(type!=MoverType.SELF || boost==null || boost.top!=this || !boost.base.isAlive()
                    || boost.base.getPose()!=Pose.CROUCHING || motion.y>=0) {
                super.move(type,motion);
                return;
            }
            var box=getBoundingBox();
            double dy=BotBoost.supportedY(box,boost.base.getBoundingBox(),motion.y);
            if(dy>0 && !level().noCollision(this,box.expandTowards(0,dy,0))) dy=motion.y;
            super.move(type,new Vec3(motion.x,dy,motion.z));
            if(boost!=null && boost.raised()) {
                setOnGround(true);
                fallDistance=0;
                setDeltaMovement(getDeltaMovement().multiply(1,0,1));
            }
        }
        @Override protected void registerGoals() {}
        @Override protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
            return new GuardNavigation(this,level);
        }
        @Override public boolean shouldBeSaved() { return false; }
        @Override protected boolean shouldDropLoot() { return false; }
        @Override protected boolean shouldDespawnInPeaceful() { return false; }
        @Override public boolean hasLineOfSight(Entity target) {
            return RoundUtility.sees(this,target.getEyePosition()) && super.hasLineOfSight(target);
        }
        public boolean canHit(LivingEntity target) {
            if(RoundDemo.ffa()) return target!=this && RoundDemo.botCombat() && FfaMatch.active(this) && FfaMatch.active(target);
            return RoundDemo.botCombat() && (target instanceof Guard g && t!=g.t ||
                    target instanceof ServerPlayer p && RoundDemo.participant(p) && RoundDemo.inPlay(p) && RoundDemo.attacker(p)!=t);
        }
        @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount) {
            if(level().isClientSide || !isAlive() || !RoundDemo.botCombat()) return false;
            if(RoundDemo.ffa()) return super.hurt(source,amount);
            var e=source.getEntity();
            UUID killer=id(e);
            if(e instanceof ServerPlayer p && RoundDemo.participant(p) && RoundDemo.attacker(p)!=t
                    && (RoundDemo.inPlay(p) || source instanceof RoundUtility.Damage))
                killer=p.getUUID();
            else if(!(e instanceof Guard other) || other.t==t) return false;
            float before=getHealth();
            boolean hit=super.hurt(source,amount);
            if(hit) {
                // React to a bearing, without learning the attacker's range or elevation.
                var direction=e.position().subtract(position()).multiply(1,0,1).normalize();
                alert(position().add(direction.yRot((random.nextFloat()-.5f)*.5f).scale(10)),60);
                if(e instanceof LivingEntity attacker) {
                    heardGun=gunKind(attacker.getMainHandItem());
                    heardGunUntil=tickCount+120;
                }
                RoundDemo.botHit(killer,key,before-getHealth());
                if(!isAlive()) fallen(killer,source instanceof RoundUtility.Damage hitBy ?
                        hitBy.kind.stack():((LivingEntity)e).getMainHandItem());
            }
            return hit;
        }
        private void fallen(UUID killer,ItemStack weapon) {
            if(mind!=null) mind.death();
            if(post!=null && distanceToSqr(post)<2 && RoundDemo.botPlay()) state().posts.record(post,-1);
            if(focus!=null && lastVisible!=null && tickCount<until) {
                nextCall=0;
                pair(lastVisible,true);
            }
            if(RoundLoot.current(pack)) RoundLoot.dropBot(this,pack);
            pack=ItemStack.EMPTY;
            RoundLoot.dropGun(this,loadout.weapon());
            Shop.botDied(key);
            RoundDemo.botDeath(key,killer,weapon);
        }
        private void hold(String mode) {
            if(boost!=null && !mode.equals("boost") && !mode.equals("fight")) endBoost();
            if(running) setRunning(false);
            task=mode;
            destination=null;
            detourUntil=0;
            getNavigation().stop();
        }
        private double facing(LivingEntity target) {
            var delta=target.getEyePosition().subtract(getEyePosition()).multiply(1,0,1);
            if(delta.lengthSqr()<.01) return 1;
            return Vec3.directionFromRotation(0,getYHeadRot()).dot(delta.normalize());
        }
        private double threat(LivingEntity target) {
            if(skill==3) return distanceToSqr(target);
            return BotTactics.threat(distanceToSqr(target),facing(target),target.getUUID().equals(focus));
        }
        boolean visiblePoint(Vec3 point) {
            return RoundUtility.sees(this,point) && trace(this,getEyePosition(),point).getType()==HitResult.Type.MISS;
        }

        private boolean spot(LivingEntity target) {
            if(distanceToSqr(target)>=(skill==3?128*128:48*48)
                    || skill!=3 && !BotRules.inView(facing(target),target.getUUID().equals(focus))) return false;
            if(sampleTick!=tickCount) {sampleTick=tickCount;visiblePoints.clear();}
            if(!visiblePoints.containsKey(target)) visiblePoints.put(target,BotContact.aim(getEyePosition(),
                    target.getEyePosition(),target.getBoundingBox(),skill==3,this::visiblePoint));
            return visiblePoints.get(target)!=null;
        }

        boolean friendlyInLine(Vec3 shot) {
            if(RoundDemo.ffa()) return false;
            var start=getEyePosition();
            var end=start.add(shot);
            for(var mate:state().live.values()) if(mate!=this && mate.t==t && mate.isAlive()
                    && BotContact.crosses(start,end,mate.getBoundingBox())) {
                blockedUntil=tickCount+9;
                return true;
            }
            for(var p:((ServerLevel)level()).players()) if(RoundDemo.inPlay(p) && RoundDemo.attacker(p)==t
                    && BotContact.crosses(start,end,p.getBoundingBox())) {
                blockedUntil=tickCount+9;
                return true;
            }
            return false;
        }

        private static final UUID RUN_ID=UUID.fromString("2c1f7e6a-5b9d-4e3f-8a0b-7d6c5e4f3a21");
        private static final net.minecraft.world.entity.ai.attributes.AttributeModifier RUN_MOD=
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(RUN_ID,"pixelstrike.run",.3,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL);
        private static final Set<String> RUN_TASKS=Set.of("advance","scout","contact","retake","recover","search","upgrade",
                "escape","evade-fire","save","plant-route","default","split","fake","lurk","defend","protect","guard","cover","escort",
                "peek","double-peek","jump-peek","wide");
        private boolean running;

        private void setRunning(boolean on) {
            if(running==on) return;
            running=on;
            var attr=getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            if(attr!=null) {
                if(on) {if(attr.getModifier(RUN_ID)==null) attr.addTransientModifier(RUN_MOD);}
                else if(attr.getModifier(RUN_ID)!=null) attr.removeModifier(RUN_ID);
            }
            setSprinting(on);
        }

        private void locomotion() {
            boolean moving=destination!=null && !getNavigation().isDone() && distanceToSqr(destination)>1;
            boolean allowed=moving && RUN_TASKS.contains(task)
                    && (focus==null || Set.of("escape","evade-fire","save","retake","contact").contains(task));
            setRunning(allowed);
            if(!allowed || !onGround() || isInWater() || onClimbable()) return;
            if(horizontalCollision) {
                if(tickCount%4==0) getJumpControl().jump();
                return;
            }
            float a=aggression();
            int interval=Math.max(8,Math.min(18,Math.round(14-3*a)));
            var above=blockPosition().above(2);
            if(tickCount%interval==getId()%interval
                    && level().getBlockState(above).getCollisionShape(level(),above).isEmpty())
                getJumpControl().jump();
        }

        // Give the front player room on a ladder or in a doorway. A player never has
        // to yield to a bot. A bounded wait still allows the usual stuck recovery.
        boolean yieldToMate(Vec3 next,boolean ladder) {
            if(RoundDemo.ffa()) return false;
            if(RoundUtility.burning(position()) || task.equals("escape") || task.equals("evade-fire")) return false;
            var course=next.subtract(position());
            for(var mate:state().live.values()) {
                if(mate==this || mate.t!=t || !mate.isAlive() || distanceToSqr(mate)>10) continue;
                boolean opposed=mate.destination!=null && mate.destination.subtract(mate.position()).dot(course)<0;
                if(BotContact.yieldLane(getId(),mate.getId(),ladder,opposed,course,mate.position().subtract(position()))) return true;
            }
            for(var p:((ServerLevel)level()).players()) {
                if(RoundDemo.inPlay(p) && !p.isSpectator() && RoundDemo.attacker(p)==t && distanceToSqr(p)<=10
                        && BotContact.yieldLane(getId(),p.getId(),ladder,false,course,p.position().subtract(position()))) return true;
            }
            return false;
        }

        private boolean changeAngle(Vec3 target,double pressure) {
            if(onClimbable() || !onGround()) return false;
            if(tickCount<shiftUntil && shiftTo!=null && distanceToSqr(shiftTo)>.7 && !RoundUtility.burning(shiftTo)) {
                travel("sidestep",shiftTo,1.27);
                return true;
            }
            boolean blocked=tickCount<blockedUntil;
            if(tickCount<nextShift || !blocked && (seen<24+pressure*10 || tickCount<coverUntil)) return false;
            nextShift=tickCount+(blocked?10:48+random.nextInt(24));
            var toward=target.subtract(position()).multiply(1,0,1).normalize();
            double side=random.nextBoolean()?1:-1;
            var start=position().add(toward.scale(blocked?0:pressure*1.7));
            var offset=new Vec3(-toward.z,0,toward.x).scale(side*(blocked?1.5:2.5));
            for(var candidate:List.of(start.add(offset),start.subtract(offset))) {
                var next=GuardPosts.reachable(this,candidate,state().bounds);
                if(next==null || distanceToSqr(next)<1 || Math.abs(next.y-getY())>1.25) continue;
                if(pressure>=0 && !GuardPosts.visible(this,next,target)) continue;
                shiftUntil=tickCount+14;
                shiftTo=next;
                travel("sidestep",shiftTo,1.27);
                return true;
            }
            return false;
        }

        private void travel(String mode,Vec3 dest,double speed) {
            if(boost!=null) endBoost();
            if(dest==null || distanceToSqr(dest)<.45) {hold(mode);return;}
            if(tickCount<coverUntil && focus==null && clue!=null && !RoundLoot.current(pack)
                    && (mode.equals("advance") || mode.equals("search") || mode.equals("scout"))) {
                hold("cover-reload");
                lookAtLane(clue);
                return;
            }
            var nav=getNavigation();
            // A moving escort target must not cancel the escape path on the next tick.
            if(mode.equals(task) && tickCount<detourUntil && !nav.isDone()) return;
            boolean changed=!mode.equals(task) || destination==null || destination.distanceToSqr(dest)>9;
            if(changed) {
                if(mode.equals("search") && !task.equals(mode)) searches++;
                task=mode;
                destination=dest;
                routeProgress.begin(tickCount,position(),dest);
                nextAngle=tickCount;preaim=null;
                nextPath=tickCount;
                detourUntil=0;
                nav.stop();
            }
            if(silentStep()) speed=.68;
            nav.setSpeedModifier(speed);
            if(routeProgress.stalled(tickCount,position(),dest)) {
                    stalls++;
                    if(mode.equals("recover")) retryAfter=tickCount+100;
                    if(mode.equals("retake") && state().defuser==this) {
                        // Reassign if possible, but never disqualify the last viable CT.
                        state().defuser=null;
                        retakePenaltyUntil=tickCount+40;
                    }
                    if(mode.equals("defend") || mode.equals("protect")) {
                        settleUntil=tickCount+80;
                        if(post!=null && dest.distanceToSqr(post)<1) state().posts.record(post,-3);
                        post=null;
                    }
                    if(staging!=null && dest.distanceToSqr(staging)<1) route=BotTactics.Route.DIRECT;
                    if(mode.equals("plant-route") && alternate!=null && routeProgress.failures()%3==0) {
                        rotateAttack();
                    }
                    if(mode.equals("sweep") || mode.equals("guard") || mode.equals("cover")) patrol=null;
                    if(mode.equals("upgrade")) {
                        if(RoundDemo.resultPhase()) {skipUnreachable();return;}
                        loot=null;skipLoot=tickCount+100;
                    }
                    nav.stop();
                    if(mode.equals("search")) {clue=null;until=0;}
                    var detour=mode.equals("retake")?defuseStand():null;
                    if(detour==null) detour=GuardPosts.detour(this,dest,state().bounds,routeProgress.failures());
                    if(detour==null) {
                        var randomStep=net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(this,8,4);
                        if(randomStep!=null) detour=GuardPosts.reachable(this,randomStep,state().bounds);
                    }
                    if(stalls<=4) PixelStrike.LOGGER.info("AI reroute {} task={} at={} goal={} detour={}",key,mode,blockPosition(),BlockPos.containing(dest),detour);
                    // Ground navigation handles climbable steps on the selected path.
                    if(detour!=null && nav.moveTo(detour.x,detour.y,detour.z,speed)) {
                        detourUntil=tickCount+25;
                        return;
                    }
            }
            if(detourUntil>0 && nav.isDone()) detourUntil=0;
            if(focus==null && tickCount>=alertUntil) clearCorner();
            if(tickCount<detourUntil || tickCount<nextPath) return;
            if(detourUntil>0) {nav.stop();detourUntil=0;}
            if(!nav.isDone()) return;
            nextPath=tickCount+12;
            nav.setMaxVisitedNodesMultiplier(routeProgress.failures()>0?4f:1.75f);
            var path=nav.createPath(BlockPos.containing(dest),0);
            if(mode.equals("upgrade") && RoundDemo.resultPhase() && (path==null || !path.canReach())) {
                skipUnreachable();
                return;
            }
            if(path!=null && (path.canReach() || path.getNodeCount()>1)) nav.moveTo(path,speed);
            else if(mode.equals("search")) {clue=null;until=0;}
        }
        private void patrol(Vec3 anchor,int radius,String mode) {
            if(anchor==null) {hold(mode);return;}
            // Once in cover, watch an approach until combat, sound or a new objective interrupts.
            if(mode.equals("guard") || mode.equals("defend")
                    || mode.equals("cover") || mode.equals("escort")) {
                double distance=distanceToSqr(anchor);
                int leash=mode.equals("escort")?6:radius;
                if(distance>leash*leash) {travel(mode,anchor,1.27);return;}
                hold(mode);
                if(clue!=null && tickCount<until) {
                    getLookControl().setLookAt(clue.x,getEyeY(),clue.z,turnYaw(16),turnPitch(14));
                } else if(enemyBase!=null) {
                    var facing=enemyBase.subtract(position()).multiply(1,0,1).normalize()
                            .yRot((number(key)%3-1)*.48f);
                    getLookControl().setLookAt(getX()+facing.x*10,getEyeY(),getZ()+facing.z*10,18,15);
                }
                return;
            }
            if(distanceToSqr(anchor)>radius*radius*1.5) {patrol=null;travel(mode,anchor,1.27);return;}
            if(tickCount>=nextPatrol || !mode.equals(task) || patrol==null) {
                nextPatrol=tickCount+60+random.nextInt(50);
                patrol=anchor;
                for(int i=0;i<5;i++) {
                    var v=net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(this,radius,4);
                    if(v!=null && v.distanceToSqr(anchor)<radius*radius) {patrol=v;break;}
                }
            }
            travel(mode,patrol,1.15);
        }
        private void listen(net.minecraft.server.level.ServerLevel world) {
            if(tickCount%10!=0) return;
            if(!silentStep() && onGround() && getDeltaMovement().horizontalDistanceSqr()>.003) sound(this,t,13);
            // Server player velocity does not reliably include client movement.
            if(state().live.values().stream().filter(g->g.isAlive() && !g.isSpectator()).findFirst().orElse(null)!=this) return;
            for(var p:world.players()) {
                if(!p.isAlive() || !RoundDemo.participant(p) || !RoundDemo.inPlay(p)) {
                    state().lastSteps.remove(p.getUUID());
                    continue;
                }
                var prev=state().lastSteps.put(p.getUUID(),p.position());
                if(prev==null || MatchMovement.quietForBots(p) || !p.onGround()) continue;
                double moved=p.position().subtract(prev).horizontalDistanceSqr();
                if(moved>.16 && moved<36) sound(p,RoundDemo.attacker(p),p.isSprinting()?18:10);
            }
        }
        private void skipUnreachable() {
            if(loot!=null) unreachableLoot.add(loot.getId());
            loot=null;
            hold("result");
        }
        private int keepValue(ItemStack stack) {
            var tag=stack.getTag();
            if(tag==null) return 0;
            int rounds=tag.getInt("GunCurrentAmmoCount")+tag.getInt("DummyAmmo")+(tag.getBoolean("HasBulletInBarrel")?1:0);
            return BotRules.keepValue(Shop.weaponValue(stack),role,gunKind(stack),rounds);
        }
        double upgradeScore(ItemEntity e) {
            boolean result=RoundDemo.resultPhase();
            int radius=result?BotRules.LOOT_RANGE:12;
            if(!e.isAlive() || e.level()!=level() || !e.onGround() || distanceToSqr(e)>radius*radius) return 0;
            var candidate=e.getItem();
            if(!Shop.issued(candidate) || Shop.stale(candidate) || !RoundLoot.gun(candidate)
                    || !Shop.botMayPickUp(t,candidate) || RoundUtility.burning(e.position())) return 0;
            boolean pistol=Shop.sidearm(candidate);
            var old=pistol?loadout.pistol():loadout.primary();
            if(!result) return BotRules.upgrade(Shop.weaponValue(old),Shop.weaponValue(candidate),pistol,
                    Shop.weaponValue(loadout.primary())>0,distanceTo(e));
            if(unreachableLoot.contains(e.getId()) || state().bounds!=null && state().bounds.length>0 && !Arena.inside(state().bounds,e.blockPosition(),true)) return 0;
            for(var mate:state().live.values()) if(mate!=this && mate.t==t && mate.isAlive()
                    && mate.loot==e && "upgrade".equals(mate.task)) return 0;
            return BotRules.resultUpgrade(keepValue(old),keepValue(candidate),pistol,distanceTo(e),RoundDemo.resultTicks());
        }
        private boolean scavenge() {
            boolean result=RoundDemo.resultPhase();
            if(!result && tickCount<skipLoot) return false;
            if((tickCount+getId())%10==0 || result && !searchedResult) {
                loot=RoundLoot.upgrade(this);
                searchedResult=result;
            }
            if(loot==null || !loot.isAlive() || !loot.onGround() || !hasLineOfSight(loot) || RoundUtility.burning(loot.position())) return false;
            if(distanceToSqr(loot)>3) {travel("upgrade",loot.position(),1.3);return true;}
            if(upgradeScore(loot)<=0) return false;
            var next=loot.getItem().copy();
            var previous=Shop.exchange(this,next);
            loot.discard();loot=null;
            RoundLoot.dropGun(this,previous);
            gun.equip(loadout.weapon());
            swaps++;
            PixelStrike.LOGGER.info("AI upgrade {} gun={} at={} postRound={}",key,next.getTag().getString("GunId"),blockPosition(),RoundDemo.resultPhase());
            return false;
        }
        // Reuse the synced vanilla flags so both sides agree on hit tests even
        // while the same entity is kept around for the next life.
        private boolean waitingToRespawn() {return isNoAi() && isNoGravity();}
        @Override public boolean isSpectator() {return waitingToRespawn() || super.isSpectator();}
        @Override public boolean isPickable() {return !waitingToRespawn() && super.isPickable();}
        @Override public boolean isPushable() {return !waitingToRespawn() && super.isPushable();}
        void suspendFfa() {
            hold("out");
            focus=null;
            clue=patrol=null;
            until=loudUntil=nextPatrol=0;
            cooldown=0;
            sampleTick=-1;
            visiblePoints.clear();
            setNoAi(true);
            setNoGravity(true);
            setInvisible(true);
            noPhysics=true;
            setDeltaMovement(Vec3.ZERO);
            setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
        }
        void resumeFfa() {
            noPhysics=false;
            setNoGravity(false);
            setNoAi(false);
            setInvisible(false);
            setYBodyRot(getYRot());
            setXRot(0);
        }
        private void searchFfa() {
            if(clue!=null && tickCount<until) {
                var at=clue;
                if(distanceToSqr(at)>2.25 && Arena.inside(state().bounds,BlockPos.containing(at),true)) {
                    travel("search",at,1.15);
                } else {
                    hold("check");
                    until=Math.min(until,tickCount+12);
                }
                lookAtLane(at);
                return;
            }
            clue=null;
            if(patrol==null || tickCount>=nextPatrol || distanceToSqr(patrol)<2.25) {
                // Patrol the map's opening positions, not the live opponents.
                // Never idle for a full patrol interval by rolling our own feet.
                patrol=null;
                int count=0;
                for(var spot:RoundDemo.state().spawns.values()) {
                    if(distanceToSqr(spot.pos())<2.25) continue;
                    if(random.nextInt(++count)==0) patrol=spot.pos();
                }
                nextPatrol=tickCount+100;
            }
            if(patrol==null) hold("idle");
            else travel("sweep",patrol,1.12);
        }
        void deathmatch() {
            if(!RoundDemo.botCombat() || !FfaMatch.active(this)) {hold("out");return;}
            MatchSupply.deathmatch(getMainHandItem());
            listen((ServerLevel)level());
            var rules=RoundDemo.state().ffa.rules;
            var target=FfaMatch.fighters().stream().filter(e->e!=this && rules.shield(e.getUUID())==0 && spot(e))
                    .min(Comparator.comparingDouble(this::threat)).orElse(null);
            if(target==null) {
                focus=null;
                searchFfa();
                return;
            }
            if(!target.getUUID().equals(focus)) {
                focus=target.getUUID();
                cooldown=skill==3?0:12-3*skill;
            }
            var aim=gun.track(target,visiblePoints.get(target),skill);
            getLookControl().setLookAt(aim.x,aim.y,aim.z,20+skill*10,25);
            boolean ranged=RoundLoot.gun(getMainHandItem());
            if(distanceToSqr(target)>(ranged?64:4)) travel("contact",target.position(),1.15);
            else hold("fight");
            if(--cooldown>0) return;
            if(ranged) cooldown=gun.fire(aim,skill);
            else if(distanceToSqr(target)<6.25) {
                target.hurt(damageSources().mobAttack(this),5);
                cooldown=12;
            }
        }

        @Override public void tick() {
            super.tick();
            if(level().isClientSide || !isAlive() || gun==null) return;
            if(RoundDemo.ffa()) {deathmatch();return;}
            if(boost!=null && (!boost.valid() || DemoC4.isActive()!=t || supporting)) endBoost();
            if(boost==null && isCrouching() && !ObjectiveAction.busy(this)) leaveCrouch();
            if(!holstered.isEmpty()) {
                if(knifeStep()) {
                    listen((ServerLevel)level());
                    return;
                }
                gun.equip(holstered);
                holstered=ItemStack.EMPTY;
                knifeTarget=null;
            }
            MatchSupply.tick(getMainHandItem());
            var w=(net.minecraft.server.level.ServerLevel)level();
            if(!RoundDemo.botCombat()) {hold("paused");setDeltaMovement(Vec3.ZERO);return;}
            if(liveStart<0 && RoundDemo.botPlay()) liveStart=tickCount;
            if(skill==3) locomotion();
            boolean fire=RoundUtility.burning(position());
            boolean bomb=DemoC4.isActive() && (!RoundDemo.resultPhase() || DemoC4.ticksLeft()<=RoundDemo.resultTicks());
            boolean flee=bomb && (RoundDemo.resultPhase() || (t?DemoC4.ticksLeft()<=BotTactics.escapeLead(persona):giveUpDefuse()));
            if(fire || flee) {
                baitUntil=0;
                progress=0;
                evacuate(fire,bomb);
                return;
            }
            boolean result=RoundDemo.resultPhase();
            listen(w);
            boolean planted=DemoC4.isActive();
            boolean canPlant=!result || t && RoundDemo.afterWin() && RoundDemo.resultTicks()>=C4Item.PLANT_TICKS-progress;
            if(result && (!canPlant || planted)) progress=0;
            var dropped=planted || !canPlant?null:RoundLoot.onFloor();
            if(dropped!=null && distanceToSqr(dropped)<48*48 && hasLineOfSight(dropped)) {
                if(t && pack.isEmpty() && distanceToSqr(dropped)<3.24) {
                    pack=dropped.getItem().copy();
                    dropped.discard();dropped=null;
                    pickups++;
                    RoundLoot.recovered(null,getName().getString());
                    PixelStrike.LOGGER.info("AI recovered {} at={}",key,blockPosition());
                } else if(!t) {
                    for(var mate:state().live.values()) if(!mate.t && mate.isAlive()) {
                        mate.guardSpot=dropped.position();mate.guardUntil=mate.tickCount+160;
                    }
                }
            }
            if(planted || (guardSpot!=null && distanceToSqr(guardSpot)<4 && dropped==null)) guardSpot=null;
            boolean carrier=t && canPlant && RoundLoot.current(pack) && !planted;
            boolean urgent=carrier && (result || RoundClock.PLAY-RoundUtility.now()<C4Item.PLANT_TICKS+60);
            if(urgent && (progress>0 || atTargetSite()) && RoundClock.PLAY-RoundUtility.now()<=C4Item.PLANT_TICKS-progress+10) {
                plant(w,result);
                return;
            }
            boolean recovery=t && dropped!=null && runner(dropped.position(),true)==this;
            boolean guard=!result && !t && guardSpot!=null && tickCount<guardUntil && runner(guardSpot,false)==this;
            if(!t && !planted && !result && scoutUntil>0) {
                if(focus!=null) scoutUntil=0;
                else if(RoundUtility.now()>=scoutUntil) {
                    changeSite();
                    supporting=false;
                    scoutUntil=0;
                    clue=null;
                }
            }
            boolean retake=!result && !t && planted && retaking();
            LivingEntity threat=retake?defuseThreat():null;
            if(retake && closeToBomb()) {
                int need=(loadout.kit()?HoldClock.KIT_DURATION:HoldClock.DURATION)-progress;
                if(commit(DemoC4.ticksLeft()-1,need,threat)) {
                    if(waitForPeek()) {
                        hold("bait");
                        if(tapElapsed()>=0) {
                            var center=Defuse.modelCenter(DemoC4.center());
                            getLookControl().setLookAt(center.x,center.y,center.z,45,45);
                            return;
                        }
                        if(baitLane==null) baitLane=entryFor(DemoC4.center());
                        var lane=clue!=null && tickCount<until?clue:baitLane;
                        if(lane!=null) lookAtLane(lane);
                    } else {
                        hold("defuse");
                        var center=Defuse.modelCenter(DemoC4.center());
                        getLookControl().setLookAt(center.x,center.y,center.z,45,45);
                    }
                    return;
                }
            }
            if(retake && threat!=null) {
                if(progress>0) state().defuser=null;
                retake=false;
            }
            else if(retake && RoundUtility.now()<smokeRecovery) {hold("throw");return;}
            // Leaving the hold to fight must break the CT channel before any shot.
            if(!t) progress=0;
            if(alertAt!=null && tickCount<alertUntil)
                getLookControl().setLookAt(alertAt.x,alertAt.y+1.2,alertAt.z,45,45);
            LivingEntity p=null;
            double best=Double.MAX_VALUE;
            for(var human:w.players()) if(canHit(human) && human.isAlive() && !human.isSpectator() && spot(human)) {
                double score=threat(human);
                if(score<best) {p=human;best=score;}
            }
            for(var g:state().live.values()) if(g.t!=t && g.isAlive() && spot(g)) {
                double score=threat(g);
                if(score<best) {p=g;best=score;}
            }
            double range=p==null?Double.MAX_VALUE:distanceToSqr(p);
            if(p!=null) {
                baitUntil=0;
                sprayLeft=0;
                if(!planted && twoSites() && RoundDemo.botPlay()) {
                    var pos=p.blockPosition();
                    boolean here=BotRules.guarding(site,alternateSite,pos);
                    if(here || BotRules.guarding(alternateSite,site,pos)) {
                        (t?state().seenByT:state().seenByCT).see(p.getUUID(),here==siteB);
                        if(t) state().command.seen(p.getUUID(),here==siteB,RoundUtility.now());
                        if(!t && tickCount-liveStart<=400) state().seenByCT.earlyContact();
                    }
                }
                if(t) progress=0;
                if(!p.getUUID().equals(focus)) {
                    boolean same=focus==null && lastEnemy!=null && p.getUUID().equals(lastEnemy) && lastEnemyPos!=null
                            && p.position().distanceToSqr(lastEnemyPos)<16
                            && tickCount-lastEnemyHidden<=90;
                    reactionTicks=BotTactics.reaction(skill,same?previousSeen:0,tickCount-lastEnemyHidden,facing(p));
                    prefireLeft=0;
                    if(same && tickCount-lastEnemyHidden>=6) {
                        repeekCount++;
                        if(repeekCount>=2) {prefireAt=lastEnemyPos;prefireLeft=2;prefireNext=tickCount;}
                    } else if(!p.getUUID().equals(lastEnemy) || tickCount-lastEnemyHidden>90) repeekCount=0;
                }
                if(!p.getUUID().equals(focus)) {seen=0;focus=p.getUUID();nextContact=tickCount;}
                if(tickCount>=nextContact && RoundDemo.botPlay()) {
                    angles().seen(p.position(),w.getGameTime());
                    nextContact=tickCount+60;
                }
                lastVisible=p.position();
                if(seen==0 && range>16 && range<20*20 && !planted && !recovery && !guard
                        && RoundUtility.now()>=swingEnd) pair(lastVisible,false);
                seen++;
                clue=p.position();until=tickCount+120;
                jumpPeek.cue(tickCount,true);
            } else {
                if(focus!=null && lastVisible!=null) {
                    previousSeen=seen;
                    lastEnemy=focus;
                    lastEnemyPos=lastVisible;
                    lastEnemyHidden=tickCount;
                }
                seen=0;focus=null;
            }
            if(!result) {
                utility.observe(p,tickCount<until?clue:null);
                if(p==null && progress==0 && !recovery && !retake && !urgent && !(carrier && atTargetSite())) {
                    if(utility.avoidFlash(this,skill)) {hold("turn-flash");return;}
                    if(utility.deny(this)) {hold("deny");return;}
                    if(utility.coverBreach(this)) {hold("cover");return;}
                }
            }
            if(p==null && !result && planted && challengeTap()) return;
            Vec3 remembered=null;
            if(p==null && lastEnemy!=null && lastVisible!=null && tickCount-lastEnemyHidden<=60) {
                var lastPlayer=w.getPlayerByUUID(lastEnemy);
                var lastBot=Guards.body(lastEnemy);
                if((lastPlayer instanceof net.minecraft.server.level.ServerPlayer lastHuman && lastHuman.isAlive()
                        && !lastHuman.isSpectator() && RoundDemo.inPlay(lastHuman))
                        || (lastBot!=null && lastBot.isAlive())) remembered=lastVisible;
            }
            if(p==null && !retake && !recovery && !urgent && !(carrier && atTargetSite()) && (remembered==null || tickCount-lastEnemyHidden>=16)
                    && RoundDemo.botPlay() && RoundUtility.now()>=flashUntil && RoundUtility.now()>=swingEnd
                    && progress==0
                    && utility.act(this,remembered,skill)) {
                hold("throw");
                return;
            }
            if(p!=null) {
                if(!result && !planted && !carrier && !recovery && !guard && !supporting && startKnife(p)) return;
                var aim=gun.track(p,visiblePoints.get(p),skill);
                if(skill==3) getLookControl().setLookAt(aim.x,aim.y,aim.z,180,180);
                else getLookControl().setLookAt(aim.x,aim.y,aim.z,
                        turnYaw(7+skill*3),turnPitch(9+skill*2));
                boolean opening=tickCount<reloadUntil && reloadAt!=null && reloadAt.distanceToSqr(p.position())<25;
                double pressure=BotContact.pressure(aggression(),getHealth()/getMaxHealth(),
                        RoundDemo.survivors(t),RoundDemo.survivors(!t),opening);
                if(boost!=null && boost.raised()) hold("fight");
                else if(recovery && range>144) travel("recover",dropped.position(),1.42);
                else if(retake && !saving) travel("retake",DemoC4.center(),1.4);
                else if(!planted && !carrier && !guard && !recovery && peek!=null
                        && RoundUtility.now()>=swingAt && RoundUtility.now()<swingEnd
                        && !RoundUtility.burning(peek) && distanceToSqr(peek)>.7) travel("double-peek",peek,1.32);
                else if(!carrier && !recovery && changeAngle(aim,pressure)) {
                    // Keep firing while changing angle.
                } else if(pressure>-.35 && tickCount>=coverUntil && range>(opening?36:144)
                        && range<(opening?24*24:chaseLimit()) && !guard && !carrier && !planted && !supporting
                        && (t || !entered && runner(p.position(),false)==this))
                    travel("contact",p.position(),1.1+.24*pressure);
                else hold("fight");
                if((skill==3 || seen>=reactionTicks && BotRules.linedUp(facing(p))) && --cooldown<=0)
                    cooldown=gun.fire(aim,skill);
                return;
            }
            // Ordinary round results still allow combat. A real threat or a viable post-win
            // plant takes priority over saving a gun. Never start a new CT retake here.
            if(result && !carrier && !recovery) {
                if(remembered!=null && tickCount-lastEnemyHidden<16) {
                    hold("cover");
                    lookAtLane(remembered);
                } else if(alertAt!=null && tickCount<alertUntil && RoundDemo.survivors(!t)>0) {
                    hold("cover");
                } else if(!scavenge()) {
                    // Search only the last known contact; hidden drops are not navigation targets.
                    if(clue!=null && tickCount<until && distanceToSqr(clue)>4
                            && distanceToSqr(clue)<24*24 && !RoundUtility.burning(clue)) travel("search",clue,1.25);
                    else hold("result");
                }
                return;
            }
            if(retake && saveWeapon()) return;
            if(retake) {returnToBomb();return;}
            if(planted) {
                watch(DemoC4.center(),true);
                if(!t && (state().defuser!=null || Defuse.humanWorking()) && "protect".equals(task)
                        && getNavigation().isDone()) {
                    var lane=clue!=null && tickCount<until?clue:entry;
                    if(lane!=null) lookAtLane(lane);
                }
                return;
            }
            if(carrier) {
                if(!urgent && progress==0 && Shop.weaponValue(loadout.primary())==0 && !RoundDemo.atSite(blockPosition())
                        && scavenge()) return;
                plant(w,result);
                return;
            }
            if(t) progress=0;
            if(recovery) {travel("recover",dropped.position(),1.42);return;}
            if(guard) {
                if(distanceToSqr(guardSpot)>64 || !scavenge()) patrol(guardSpot,6,"guard");
                return;
            }
            if(!supporting && coordinated(RoundUtility.now())) return;
            if(supporting) {
                if(BotRules.guarding(site,alternateSite,blockPosition())) {
                    entered=true;
                    supporting=false;
                }
                watch(goal,false);
                return;
            }
            if(blindSpray(w)) return;
            if(counterPeek(w)) return;
            if(combatManeuver()) return;
            if(clue!=null && tickCount<until && distanceToSqr(clue)>4
                    && (t || !entered || goal==null || clue.distanceToSqr(goal)<144)
                    && (t || runner(clue,false)==this)
                    && (t || post==null || distanceToSqr(post)>2 || countAlive(false)<=1
                        || !GuardPosts.visible(this,post,clue.add(0,1.48,0)))) {
                travel("search",clue,1.35);return;
            }
            if(clue!=null && tickCount<until)
                getLookControl().setLookAt(clue.x,getEyeY(),clue.z,turnYaw(16),turnPitch(14));
            else clue=null;
            if(!t && !guard && dropped==null && probe(RoundUtility.now())) return;
            if(t && dropped==null && (clue==null || tickCount>=until)) {
                int now=RoundUtility.now();
                if(openingMove(now)) return;
                if(entry(now,false)) return;
                if(clearSite(now)) return;
            }
            if(scavenge()) return;
            if(t && (escort || dropped!=null || RoundDemo.survivors(true)<=2 && !pointMan)) {
                for(var mate:state().live.values()) if(mate.isAlive() && RoundLoot.current(mate.pack)) {
                    patrol(mate.position(),10,"escort");return;
                }
                for(var human:w.players()) if(RoundDemo.attacker(human) && RoundDemo.inPlay(human) && RoundLoot.carries(human)) {
                    patrol(human.position(),12,"escort");return;
                }
                if(dropped!=null) {patrol(dropped.position(),10,"cover");return;}
            }
            if(goal!=null && distanceToSqr(goal)<64) entered=true;
            if(entered && t && atTargetSite()) {
                patrol(goal,9,"defend");return;
            }
            if(!t && goal!=null) watch(goal,false);
            else if(!entered) travel("advance",goal,1.35);
            else if(enemyBase!=null && countAlive(t)>1 && !escort && scoutDue())
                travel("scout",enemyBase,1.25);
            else patrol(goal,20,"sweep");
        }
    }
}
