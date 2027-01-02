package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.*;
import java.util.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class RoomInstanceGameTest {
    @GameTest(template="rollback",timeoutTicks=200)
    public static void duplicateArena(GameTestHelper h) {
        var server=h.getLevel().getServer();
        var template=server.overworld();
        var first=server.getLevel(Rooms.key(1));
        var second=server.getLevel(Rooms.key(2));
        h.assertTrue(first!=null && second!=null && first!=second,"void dimensions missing");
        var pos=h.absolutePos(new BlockPos(3,3,3));
        var saved=template.getBlockState(pos);
        var bounds=Arena.zone(pos,pos);
        try {
            template.setBlockAndUpdate(pos,Blocks.GOLD_BLOCK.defaultBlockState());
            for(var world:java.util.List.of(first,second)) {
                var job=new ArenaCopy(template,world,bounds);
                while(!job.step(Long.MAX_VALUE)) {}
                h.assertTrue(world.getBlockState(pos).is(Blocks.GOLD_BLOCK),"copy missing");
            }
            first.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
            h.assertTrue(template.getBlockState(pos).is(Blocks.GOLD_BLOCK) &&
                    second.getBlockState(pos).is(Blocks.GOLD_BLOCK),"shared template or copy");
            var next=new ArenaCopy(template,second,Arena.zone(pos.east(),pos.east()));
            while(!next.step(Long.MAX_VALUE)) {}
            h.assertTrue(second.getBlockState(pos).isAir(),"old footprint remained");
        } finally {template.setBlockAndUpdate(pos,saved);}
        var previous=RoomScope.enter(new RoomScope());
        try {
            var uid=UUID.randomUUID();
            RoundDemo.state().teams.put(uid,true);
            RoundDemo.state().clock.phase=RoundClock.Phase.LIVE;
            DemoC4.state().active=true;
            RoundLoot.state().token=uid;
            Shop.state().half=uid;
            RoundDemo.state().level=first;
            BlockSnapshot.record(first,pos,first.getBlockState(pos));
            var one=RoomScope.enter(new RoomScope());
            h.assertTrue(!RoundDemo.running() && RoundDemo.count(true)==0 && !DemoC4.isActive()
                    && RoundLoot.state().token==null && Shop.state().half==null && BlockSnapshot.size()==0,"cross-room state");
            RoundDemo.reset();
            RoomScope.enter(one);
            h.assertTrue(RoundDemo.count(true)==1 && RoundDemo.running() && DemoC4.isActive()
                    && uid.equals(Shop.state().half) && BlockSnapshot.size()==1,"reset crossed rooms");
        } finally {RoomScope.enter(previous);}
        h.succeed();
    }

    // Fake clients have no chunk tracker. Keep level changes and camera targets local.
    private static final class Guest extends FakePlayer {
        private net.minecraft.world.entity.Entity camera;
        @Override public net.minecraft.world.entity.Entity getCamera() {return camera==null?this:camera;}
        @Override public void setCamera(net.minecraft.world.entity.Entity target) {camera=target;}
        Guest(ServerLevel level,String name) {
            super(level,new GameProfile(UUID.randomUUID(),name));
            new ServerGamePacketListenerImpl(level.getServer(),new Connection(PacketFlow.SERVERBOUND),this);
            getInventory().setItem(7,new ItemStack(Items.EMERALD,3));
        }
        // Forge FakePlayer disables PvP, refuses all damage and never ticks down login protection.
        @Override public boolean canHarmPlayer(net.minecraft.world.entity.player.Player player) {return true;}
        @Override public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {return false;}
        @Override public void teleportTo(ServerLevel w,double x,double y,double z,float yaw,float pitch) {
            if(w!=serverLevel()) {
                serverLevel().players().remove(this);
                setServerLevel(w);
                w.players().add(this);
            }
            moveTo(x,y,z,yaw,pitch);
        }
    }

    private static final class CameraConnection extends Connection {
        CompoundTag frame;
        CameraConnection() {super(PacketFlow.SERVERBOUND);}
        @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {
            if(!(packet instanceof net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket payload)
                    || !payload.getIdentifier().getNamespace().equals("pixelstrike")) return;
            var buf=payload.getData();
            try {
                if(buf.readVarInt()!=13) return;
                buf.readInt();
                frame=buf.isReadable()?buf.readNbt():null;
            } finally {buf.release();}
        }
    }

    private static void watchFfa(GameTestHelper h,ServerLevel home,Guest host,net.minecraft.world.entity.LivingEntity bot) {
        var viewer=new Guest(home,"Camera");
        var wire=new CameraConnection();
        new ServerGamePacketListenerImpl(home.getServer(),wire,viewer);
        home.players().add(viewer);
        try {
            h.assertTrue(Rooms.action(viewer,"watch",Rooms.roomId(host)),"FFA watch join");
            RoundDemo.broadcastView();
            h.assertTrue(RoundDemo.state().viewers.contains(viewer.getUUID()),"FFA watch roster");
            for(var target:List.of(host,bot)) {
                viewer.setCamera(target);
                RoundDemo.spectators();
                h.assertTrue(wire.frame!=null && wire.frame.getInt("camera")==target.getId()
                        && wire.frame.getCompound("bar").getBoolean("ffa"),"missing FFA first-person frame");
            }
            var out=RoundDemo.state().out;
            out.add(bot.getUUID());
            try {
                RoundDemo.spectators();
                h.assertTrue(wire.frame==null,"kept following eliminated bot");
            } finally {out.remove(bot.getUUID());}
            RoundDemo.spectators();
            h.assertTrue(wire.frame!=null && wire.frame.contains("bar"),"missing first-person recovery frame");
            h.assertTrue(Rooms.action(viewer,"leave",0) && !RoundDemo.state().viewers.contains(viewer.getUUID())
                    && wire.frame==null && viewer.serverLevel()==home,"FFA viewer retained in old room");
        } finally {
            try(var scope=Rooms.bind(viewer)) {Rooms.logout(viewer);}
            viewer.serverLevel().players().remove(viewer);
        }
    }

    // Two rounds of the same gun land in reverse order, after the shooter has
    // switched back. Re-reading the selector at impact gets at least one wrong.
    private static void selectorInFlight(GameTestHelper h,Guest shooter,Guest victim) {
        var hand=shooter.getMainHandItem();
        var tag=hand.getOrCreateTag();
        h.assertTrue("AUTO".equals(tag.getString("GunFireMode")),"lost selected auto mode");
        var automatic=new Arrow(shooter.serverLevel(),shooter);
        var semi=new Arrow(shooter.serverLevel(),shooter);
        var autoCurve=FfaCalibration.analyze(hand);
        MinecraftForge.EVENT_BUS.post(new EntityJoinLevelEvent(automatic,shooter.serverLevel()));
        tag.putString("GunFireMode","SEMI");
        var semiCurve=FfaCalibration.analyze(hand);
        MinecraftForge.EVENT_BUS.post(new EntityJoinLevelEvent(semi,shooter.serverLevel()));
        tag.putString("GunFireMode","AUTO");
        double distance=shooter.distanceTo(victim);
        h.assertTrue(semiCurve.body(distance)>autoCurve.body(distance),"fixture needs distinct damage");
        for(var round:List.of(semi,automatic)) {
            var source=shooter.damageSources().arrow(round,shooter);
            HeadshotSoundGameTest.postTaczHit(round,shooter,victim,"tacz:fn_fal",false,source);
            float expected=(round==semi?semiCurve:autoCurve).body(distance);
            float actual=RoundDemo.state().ffa.impact(round,shooter,victim,1)*100/victim.getMaxHealth();
            h.assertTrue(Math.abs(expected-actual)<.001,"mid-flight selector changed damage "+expected+" vs "+actual);
        }
    }

    // Exercise TaCZ's actual 1.2 packet handler in and out of a running room. A
    // successful pre-game edit proves that cancellation is specific to the match.
    private static void checkRailEdit(GameTestHelper h,Guest user,boolean locked) {
        try {
            var message=Class.forName("com.tacz.guns.network.message.ClientMessageSetSlotAdapter");
            var slot=Class.forName("com.tacz.guns.api.item.attachment.AttachmentType");
            var key=net.minecraft.resources.ResourceLocation.tryParse("tacz:riser_rail_mid");
            var packet=message.getConstructor(int.class,slot,key.getClass())
                    .newInstance(0,slot.getField("SCOPE").get(null),key);
            var method=message.getDeclaredMethod("handleServer",message,ServerPlayer.class);
            method.setAccessible(true);
            method.invoke(null,packet,user);
            var tag=user.getInventory().getItem(0).getOrCreateTag();
            h.assertTrue(locked?!tag.contains("SlotAdapters"):key.toString().equals(tag.getCompound("SlotAdapters").getString("SCOPE")),
                    "TaCZ adapter edit, locked="+locked);
        } catch(ClassNotFoundException olderTaCZ) {
            // TaCZ 1.1 has no rail adapters.
        } catch(ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }
    private static void checkFfaSpawns(GameTestHelper h,CompoundTag map,Guest first,Guest second) {
        var level=first.serverLevel();
        h.assertTrue(Rooms.instance(level) && second.serverLevel()==level && Arena.get(level).selected==9002
                && RoundDemo.state().arena.equals(map),"wrong bounds-only FFA instance");
        for(var player:List.of(first,second))
            h.assertTrue(Arena.inside(map.getIntArray("bounds"),player.blockPosition(),true)
                    && SpawnPoints.safe(level,player.position()),"unsafe FFA spawn "+player.position());
        h.assertTrue(first.distanceToSqr(second)>=2.5*2.5,"FFA players spawned together");
    }

    @GameTest(template="rollback",batch="room_session",timeoutTicks=340)
    @SuppressWarnings("unchecked")
    public static void twoMatches(GameTestHelper h) throws Exception {
        var server=h.getLevel().getServer();
        var w=server.overworld();
        var maps=Arena.get(w);
        boolean tacz=net.minecraftforge.fml.ModList.get().isLoaded("tacz");
        var map=new CompoundTag();
        var pos=h.absolutePos(new BlockPos(3,3,3));
        for(var at:BlockPos.betweenClosed(pos.offset(-2,-1,-2),pos.offset(2,2,2)))
            w.setBlockAndUpdate(at,(at.getY()<pos.getY()?Blocks.STONE:Blocks.AIR).defaultBlockState());
        map.putIntArray("bounds",Arena.zone(pos.offset(-2,0,-2),pos.offset(2,0,2)));
        for(String key:List.of("a","b","t","ct")) {
            var spot=key.equals("ct")?pos.east():pos.west();
            map.putIntArray(key,Arena.zone(spot,spot));
        }
        h.assertTrue(Arena.allowsDefusal(map) && !Arena.allowsFfa(map),"legacy defusal pool");
        map.putString("pool","ffa");
        h.assertTrue(!Arena.allowsDefusal(map) && Arena.allowsFfa(map),"exclusive FFA pool");
        map.putString("pool","both");
        var previous=maps.slots.get("9001");
        maps.slots.put("9001",map);
        var boundsOnly=new CompoundTag();
        boundsOnly.putIntArray("bounds",Arena.zone(pos.offset(-2,0,-2),pos.offset(1,0,2)));
        var previousFfa=maps.slots.get("9002");
        maps.slots.put("9002",boundsOnly);
        var field=PlayerList.class.getDeclaredField("playersByUUID");
        field.setAccessible(true);
        var players=(Map<UUID,ServerPlayer>)field.get(server.getPlayerList());
        var guests=List.of(new Guest(w,"Ruby"),new Guest(w,"Rose"),new Guest(w,"Sky"),new Guest(w,"Blue"),
                new Guest(w,"Mint"),new Guest(w,"Peach"),new Guest(w,"Plum"));
        for(var p:guests) {players.put(p.getUUID(),p);w.players().add(p);}
        guests.get(5).setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
        guests.get(5).addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE,600,4));
        Runnable cleanup=()->{
            for(var p:guests) try(var binding=Rooms.bind(p)) {
                if(RoundDemo.running()) RoundDemo.stop();
                RoundDemo.withdraw(p);
                Rooms.logout(p);
                players.remove(p.getUUID());
                p.serverLevel().players().remove(p);
            }
            if(previous==null) maps.slots.remove("9001");else maps.slots.put("9001",previous);
            if(previousFfa==null) maps.slots.remove("9002");else maps.slots.put("9002",previousFfa);
        };
        int recycled;
        String stale;
        try {
            var first=guests.get(0);
            var second=guests.get(1);
            var emptyMenu=new CompoundTag();
            Rooms.describe(first,emptyMenu,maps);
            h.assertTrue(emptyMenu.getList("rooms",10).isEmpty(),"idle public room in directory");
            h.assertTrue(Rooms.action(first,"t",0) && Rooms.action(second,"ct",0),"public seats");
            h.assertTrue(Rooms.action(second,"ready",0) && Rooms.action(first,"ready",0),"public ready");
            try(var binding=Rooms.bind(first)) {
                var menu=new CompoundTag();
                Rooms.describe(first,menu,maps);
                h.assertTrue(menu.getBoolean("canStart") && menu.getList("presets",10).size()==3 && menu.getUUID("ownerId").equals(first.getUUID())
                        && menu.getList("maps",10).stream().anyMatch(t->((CompoundTag)t).getInt("slot")==9001),"public host menu");
                h.assertTrue(menu.getList("maps",10).stream().anyMatch(t->((CompoundTag)t).getInt("slot")==9002
                        && ((CompoundTag)t).getBoolean("ffaOnly")),"bounds-only map missing from host choices");
                h.assertFalse(Rooms.action(first,"start:competitive",9002),"competitive accepted bounds-only map");
                h.assertFalse(Rooms.action(first,"start:casual",9002),"casual accepted bounds-only map");
                h.assertTrue(menu.getBoolean("roomActions") && !menu.getBoolean("participant") && !menu.getBoolean("watching")
                        && menu.getList("rooms",10).stream().anyMatch(t->((CompoundTag)t).getInt("id")==1
                        && "Ruby".equals(((CompoundTag)t).getString("ownerName"))),"directory host and lobby status");
                var guest=guests.get(2);
                h.assertTrue(Rooms.action(first,"start:competitive",9001) && Rooms.locked(),"public copy lock");
                h.assertFalse(Rooms.action(first,"leave",0),"seated host left a locked room");
                h.assertTrue(Rooms.action(guest,"create",0) && Rooms.roomId(guest)!=1,"public bystander cannot create");
                h.assertFalse(Rooms.action(guest,"join",1),"joined a locked room");
                recycled=Rooms.roomId(guest);
                var snapshot=new CompoundTag();
                Rooms.describe(first,snapshot,maps);
                stale=snapshot.getList("rooms",10).stream().map(t->(CompoundTag)t)
                        .filter(t->t.getInt("id")==recycled).findFirst().orElseThrow().getString("instance");
                h.assertTrue(Rooms.matchesInstance(recycled,stale),"current instance missing");
                h.assertTrue(Rooms.action(guest,"leave",0) && Rooms.roomId(guest)==1 && "-".equals(RoundDemo.team(guest)),
                        "returning to the directory must not require a free public room");
                h.assertTrue(Rooms.action(first,"unready",0) && !Rooms.locked(),"cancel public copy");
                h.assertTrue(Rooms.action(first,"leave",0),"public host leave");
                var next=new CompoundTag();
                Rooms.describe(second,next,maps);
                h.assertTrue(next.getBoolean("roomOwner") && !next.getBoolean("ready") && !next.getBoolean("canStart"),"public handover");
                h.assertTrue(Rooms.action(second,"leave",0),"public cleanup");
            }
            for(int i=0;i<4;i++) {
                var p=guests.get(i);
                if(i==2) h.assertTrue(Rooms.action(p,"create",0) && Rooms.action(p,"create",0),"waiting rooms");
                h.assertTrue(Rooms.action(p,i%2==0?"create":"join",Rooms.roomId(guests.get(i/2*2))),"join "+i);
                if(i==2) h.assertTrue(Rooms.roomId(p)>4,"logical room capped at dimension count");
                h.assertTrue(Rooms.action(p,i%2==0?"t":"ct",0),"seat "+i);
            }
            var solo=guests.get(4);
            var rival=guests.get(5);
            h.assertTrue(Rooms.action(solo,"create",0) && Rooms.action(rival,"join",Rooms.roomId(solo)),"FFA room");
            h.assertFalse(Rooms.action(rival,"ffa",0),"guest changed mode");
            h.assertTrue(Rooms.action(solo,"ffa",0) && Rooms.action(solo,"roomMap",9002),"preselect FFA");
            try(var binding=Rooms.bind(solo)) {
                var menu=new CompoundTag();
                Rooms.describe(solo,menu,maps);
                h.assertTrue(menu.getInt("matchMap")==9002 && "ffa".equals(menu.getString("preset")),"FFA selection lost");
            }
            h.assertTrue(Rooms.action(solo,"competitive",0) && !Rooms.action(solo,"roomMap",9002),"defusal accepted FFA slot");
            h.assertTrue(Rooms.action(solo,"t",0) && Rooms.action(rival,"t",0),"same side seats");
            if(tacz) try(var binding=Rooms.bind(solo)) {
                for(var user:List.of(solo,rival)) {
                    var held=Shop.cleanGun(w,user==solo?"tacz:m4a1":"tacz:fn_fal");
                    if(user==rival) held.getOrCreateTag().putString("GunFireMode","AUTO");
                    held.getOrCreateTag().putInt("GunCurrentAmmoCount",3);
                    if(user==solo) {
                        var build=new CompoundTag();
                        build.putString("GunId","tacz:m4a1");
                        var scope=new CompoundTag();
                        scope.putString("AttachmentId","tacz:sight_552");
                        build.put("SCOPE",scope);
                        h.assertTrue(GunBuild.apply(held,build),"scope fixture");
                        user.getInventory().setItem(0,held.copy());
                        checkRailEdit(h,user,false);
                    }
                    user.getInventory().setItem(0,held);
                    int id=Rooms.roomId(user);
                    Rooms.ffaKit(user,id,"preview:check");
                    Rooms.ffaKit(user,id+1,"equip:check");
                    h.assertFalse(Rooms.current().loadouts.equipped(user.getUUID()),"cross-room FFA request");
                    Rooms.ffaKit(user,id,"equip:check");
                    h.assertTrue(Rooms.current().loadouts.equipped(user.getUUID()),"FFA equip rejected");
                }
                var boat=new Boat(w,rival.getX(),rival.getY(),rival.getZ());
                try {
                    h.assertTrue(rival.startRiding(boat,true),"passenger fixture");
                    Rooms.describe(solo,new CompoundTag(),maps);
                    for(var user:List.of(solo,rival)) h.assertTrue(Rooms.current().loadouts.equipped(user.getUUID()),
                            "temporary launch restriction discarded a seated player's kit");
                } finally {rival.stopRiding();boat.discard();}
            }
            h.assertTrue(Rooms.action(solo,"ready",0) && Rooms.action(rival,"ready",0),"FFA ready");
            h.assertFalse(Rooms.action(rival,"start:ffa:2:1",9001),"guest changed FFA rules");
            h.assertFalse(Rooms.action(solo,"start:ffa:2:0",9001),"zero kill limit");
            h.assertFalse(Rooms.action(solo,"start:competitive",9001),"one sided defusal");
            h.assertTrue(Rooms.action(solo,"start:ffa:2:2",9002),"host start bounds-only FFA");
            var botHost=guests.get(6);
            h.assertTrue(Rooms.action(botHost,"create",0) && Rooms.action(botHost,"t",0)
                    && Rooms.action(botHost,"bot",2) && Rooms.action(botHost,"ready",0)
                    && Rooms.action(botHost,"start:ffa",9001),"FFA bot room");
            var host=guests.get(0);
            h.assertFalse(Rooms.action(host,"start",9001),"started before ready");
            for(var p:guests.subList(0,4)) h.assertTrue(Rooms.action(p,"ready",0),"ready");
            h.assertFalse(Rooms.action(guests.get(1),"start:casual",9001),"guest started");
            h.assertFalse(Rooms.action(host,"start:competitive",0),"sandbox slot accepted");
            h.assertTrue(Rooms.action(guests.get(1),"unready",0),"unready");
            h.assertFalse(Rooms.action(host,"start:competitive",9001),"stale host menu");
            h.assertTrue(Rooms.action(guests.get(1),"ready",0),"ready again");
            h.assertFalse(Rooms.action(host,"start:unknown",9001),"unknown preset");
            h.assertTrue(Rooms.action(host,"start:casual",9001),"host start casual");
            h.assertFalse(Rooms.action(host,"start:competitive",9001),"double start");
            h.assertTrue(Rooms.action(guests.get(2),"start:competitive",9001),"host start competitive");
        } catch(Throwable e) {cleanup.run();throw e;}
        var delayed=new ArrayList<Arrow>();
        h.runAfterDelay(125,()->{
            try {
                for(int i=0;i<4;i++) {
                    var p=guests.get(i);
                    try(var binding=Rooms.bind(p)) {
                        h.assertTrue(RoundDemo.casual()==(i<2) && RoundDemo.limit(true)==(i<2?10:5),"preset leaked");
                        h.assertTrue(Rooms.instance(p.serverLevel()) && p.serverLevel()==guests.get(i/2*2).serverLevel()
                            && RoundDemo.participant(p),"missing participant "+i+" "+Rooms.current().flow.phase());
                        var menu=new CompoundTag();
                        Rooms.describe(p,menu,maps);
                        h.assertTrue(menu.getBoolean("participant") && !menu.getBoolean("watching")
                                && "PLAYING".equals(menu.getString("roomPhase")),"participant menu "+i);
                    }
                }
                h.assertTrue(guests.get(0).serverLevel()!=guests.get(2).serverLevel(),"shared lease");
                var solo=guests.get(4);
                var rival=guests.get(5);
                // A normal attack arrives outside the room's tick scope.
                solo.getInventory().selected=tacz?2:0;
                h.assertTrue(RoundLoot.matchKnife(solo.getMainHandItem()),"missing deathmatch knife");
                h.assertTrue(MinecraftForge.EVENT_BUS.post(new AttackEntityEvent(solo,rival)),"unbound room knife");
                solo.getInventory().selected=0;
                if(tacz) checkRailEdit(h,solo,true);
                try(var binding=Rooms.bind(solo)) {
                    var s=RoundDemo.state();
                    h.assertTrue(RoundDemo.ffa() && s.ffa.rules.duration==2400 && s.ffa.rules.limit==2,"FFA rules");
                    h.assertFalse(rival.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE),"carry-in resistance");
                    checkFfaSpawns(h,boundsOnly,solo,rival);
                    if(tacz) {
                        var stack=solo.getMainHandItem();
                        h.assertTrue(Shop.issued(stack) && "tacz:m4a1".equals(stack.getTag().getString("GunId")),"wrong fixed kit");
                        var curve=FfaCalibration.analyze(stack);
                        var arrow=new net.minecraft.world.entity.projectile.Arrow(solo.serverLevel(),solo);
                        var damage=solo.damageSources().arrow(arrow,solo);
                        FfaMatch.fire(rival);
                        float full=rival.getMaxHealth();
                        MinecraftForge.EVENT_BUS.post(new EntityJoinLevelEvent(arrow,solo.serverLevel()));
                        HeadshotSoundGameTest.postTaczHit(arrow,solo,rival,"tacz:m4a1",false,damage);
                        rival.invulnerableTime=0;
                        rival.hurt(damage,1);
                        rival.invulnerableTime=0;
                        rival.hurt(damage,1);
                        rival.invulnerableTime=0;
                        h.assertTrue(Math.abs(100*(full-rival.getHealth())/full-curve.body(10))<.001,
                                "split damage did not match the preview");
                        selectorInFlight(h,rival,solo);
                    }
                    h.assertTrue(!RoundLoot.carries(solo) && !RoundDemo.shopAccess(solo).inZone(),"FFA equipment");
                    var hit=solo.damageSources().playerAttack(solo);
                    s.ffa.rules.spawn(rival.getUUID());
                    // FFA caps damage per burst. Exercise lethal hits with a wounded target.
                    rival.setHealth(1);
                    rival.hurt(hit,100);
                    h.assertTrue(!RoundDemo.eliminated(rival) && rival.getHealth()==1,"spawn protection");
                    var arrow=new Arrow(rival.serverLevel(),rival);
                    delayed.add(arrow);
                    MinecraftForge.EVENT_BUS.post(new EntityJoinLevelEvent(arrow,rival.serverLevel()));
                    h.assertTrue(s.ffa.rules.shield(rival.getUUID())==0,"projectile did not break own shield");
                    boolean hitAccepted=rival.hurt(hit,100);
                    h.assertTrue(RoundDemo.eliminated(rival) && rival.isAlive(),"virtual death, hit="+hitAccepted
                            +" health="+rival.getHealth()+" participants="+FfaMatch.fighters().size());
                    h.assertTrue(s.stats.row(solo.getUUID()).kills==1 && s.stats.row(rival.getUUID()).deaths==1,"same side score");
                    var recap=RoundDemo.boardInfo(rival);
                    h.assertTrue(rival.isSpectator() && recap.getInt("ffaRespawn")==15
                            && recap.getUUID("ffaKiller").equals(solo.getUUID()) && recap.getInt("ffaTaken")==5
                            && !RoundDemo.boardInfo(solo).contains("ffaKiller"),"private death recap or temporary spectator");
                    rival.hurt(hit,100);
                    h.assertTrue(s.stats.row(solo.getUUID()).kills==1,"duplicate death");
                    // A real respawn must move the fake client off the opponent, even without team zones.
                    rival.moveTo(solo.getX(),solo.getY(),solo.getZ(),0,0);
                    solo.setHealth(2);
                    if(tacz) {
                        solo.getMainHandItem().getOrCreateTag().putInt("GunCurrentAmmoCount",4);
                        solo.inventoryMenu.getSlot(1).set(solo.getInventory().removeItemNoUpdate(0));
                    }
                    for(var user:List.of(solo,rival)) {
                        RoundDemo.disconnect(user);
                        Rooms.logout(user);
                        Rooms.recover(user);
                        RoundLoot.restore(user);
                        RoundDemo.reconnect(user);
                    }
                }
                var botHost=guests.get(6);
                try(var binding=Rooms.bind(botHost)) {
                    var guard=(Guards.Guard)Guards.body(RoundDemo.seat(1));
                    h.assertTrue(guard!=null && guard.canHit(botHost),"same-side FFA bot");
                    h.assertTrue(guard.getMainHandItem().is(botHost.getMainHandItem().getItem()),"identical weapon");
                    var s=RoundDemo.state();
                    var rules=s.ffa.rules;
                    guard.setHealth(10);
                    botHost.setHealth(10);
                    botHost.heal(1);
                    h.assertTrue(botHost.getHealth()==10,"natural regen allowed");
                    for(int i=0;i<100;i++) rules.advance();
                    while(rules.remaining()%20!=1) rules.advance();
                    s.ffa.tick();
                    h.assertTrue(rules.recover(botHost.getUUID()) && guard.getHealth()==12 && botHost.getHealth()==12,
                            "recovery differs for human and bot");
                    for(int i=0;i<2;i++) rules.death(s.stats,guard.getUUID(),botHost.getUUID());
                    FfaMatch.fire(guard);
                    guard.setHealth(1);
                    guard.hurt(botHost.damageSources().playerAttack(botHost),100);
                    h.assertTrue(s.stats.row(botHost.getUUID()).kills==3 && botHost.getHealth()==17,"missing streak recovery");
                    h.assertTrue(!guard.isPickable() && guard.isSpectator() && !guard.isPushable()
                            && guard.getMainHandItem().isEmpty(),"downed bot still blocks shots");
                }
                var viewer=new Guest(w,"Observer");
                w.players().add(viewer);
                try {
                    h.assertTrue(Rooms.action(viewer,"watch",Rooms.roomId(guests.get(0))) && viewer.isSpectator()
                            && viewer.serverLevel()==guests.get(0).serverLevel(),"watch wrong instance");
                    try(var binding=Rooms.bind(viewer)) {
                        var menu=new CompoundTag();
                        Rooms.describe(viewer,menu,maps);
                        h.assertTrue(menu.getBoolean("watching") && !menu.getBoolean("participant")
                                && menu.getInt("roomId")==Rooms.roomId(guests.get(0)),"spectator menu");
                    }
                    h.assertTrue(Rooms.action(viewer,"leave",0) && viewer.serverLevel()==w
                            && !viewer.isSpectator() && !Rooms.watching(viewer) && Rooms.roomId(viewer)==1,"watch return");
                } finally {
                    Rooms.logout(viewer);
                    viewer.serverLevel().players().remove(viewer);
                }
                try(var binding=Rooms.bind(guests.get(0))) {RoundDemo.stop();}
                h.assertTrue(guests.get(0).serverLevel()==w &&
                        guests.get(0).getInventory().getItem(7).getCount()==3,"locker or return");
                try(var binding=Rooms.bind(guests.get(2))) {
                    h.assertTrue(RoundDemo.running() && RoundDemo.participant(guests.get(3)),"other room stopped");
                    h.assertTrue(!guests.get(2).getInventory().getItem(7).is(Items.EMERALD),"other locker opened");
                }
                try(var binding=Rooms.bind(guests.get(0))) {
                    h.assertTrue(RoundDemo.count(true)==1 && !Rooms.current().flow.ready(guests.get(0).getUUID()),"rematch seats");
                }
            } catch(Throwable e) {cleanup.run();throw e;}
        });
        h.runAfterDelay(132,()->{
            var solo=guests.get(4);
            try(var binding=Rooms.bind(solo)) {
                var s=RoundDemo.state();
                h.assertTrue(RoundDemo.eliminated(guests.get(5)),"reconnect skipped respawn delay");
                h.assertTrue(!RoundDemo.eliminated(solo) && solo.getHealth()==2 && s.ffa.rules.shield(solo.getUUID())==0
                        && s.stats.row(solo.getUUID()).deaths==0,"reconnect reset living player");
                if(tacz) h.assertTrue(solo.getMainHandItem().getOrCreateTag().getInt("GunCurrentAmmoCount")==4,
                        "reconnect reloaded gun");
            } catch(Throwable e) {cleanup.run();throw e;}
        });
        h.runAfterDelay(145,()->{
            try(var binding=Rooms.bind(guests.get(6))) {
                var bot=Guards.body(RoundDemo.seat(1));
                h.assertTrue(FfaMatch.active(bot),"FFA bot respawn");
                h.assertTrue(bot.isPickable() && bot.isPushable() && !bot.getMainHandItem().isEmpty(),"respawn left bot inactive");
                var host=guests.get(6);
                watchFfa(h,w,host,bot);
                var match=RoundDemo.state().ffa;
                var rules=match.rules;
                int skip=rules.untilRotation()-100;
                h.assertTrue(skip>0,"unexpected first rotation");
                for(int i=0;i<skip;i++) rules.advance();
                var info=RoundDemo.boardInfo(host);
                String next=info.getString("ffaNext");
                h.assertTrue(tacz?!next.isEmpty() && info.getInt("ffaRotate")==100:next.isEmpty(),
                        "rotation preview differs from gun availability");
                var previousGun=host.getInventory().getItem(0).copy();
                var arrow=new net.minecraft.world.entity.projectile.Arrow(host.serverLevel(),host);
                MinecraftForge.EVENT_BUS.post(new EntityJoinLevelEvent(arrow,host.serverLevel()));
                for(int i=0;i<99;i++) rules.advance();
                match.tick();
                h.assertFalse(RoundDemo.boardInfo(host).contains("ffaNext"),"stale rotation preview");
                if(tacz) {
                    var gun=BehaviorLog.item(previousGun);
                    h.assertTrue(!gun.equals(next) && next.equals(BehaviorLog.item(host.getMainHandItem())),
                            "rotation did not issue the previewed gun");
                    var profile=FfaCalibration.analyze(previousGun);
                    if(profile!=null) {
                        HeadshotSoundGameTest.postTaczHit(arrow,host,bot,gun,false,host.damageSources().arrow(arrow,host));
                        float expected=profile.body(host.distanceTo(bot))*bot.getMaxHealth()/(100*profile.pellets());
                        h.assertTrue(Math.abs(match.impact(arrow,host,bot,1)-expected)<.001,
                                "mid-flight rotation changed projectile damage");
                    }
                }
                RoundDemo.stop();
            } catch(Throwable e) {cleanup.run();throw e;}
            var solo=guests.get(4);
            var rival=guests.get(5);
            try(var binding=Rooms.bind(solo)) {
                h.assertTrue(!RoundDemo.eliminated(rival) && !rival.isSpectator()
                        && rival.getHealth()==rival.getMaxHealth() && !RoundDemo.boardInfo(rival).contains("ffaRespawn"),"FFA respawn");
                checkFfaSpawns(h,boundsOnly,solo,rival);
                var rules=RoundDemo.state().ffa.rules;
                int before=rules.shield(rival.getUUID());
                var oldShot=rival.damageSources().arrow(delayed.get(0),rival);
                h.assertFalse(solo.hurt(solo.damageSources().thrown(delayed.get(0),null),3),
                        "unresolved projectile owner bypassed FFA damage rules");
                h.assertTrue(before>0 && !solo.hurt(oldShot,3) && rules.shield(rival.getUUID())==before
                        && !RoundDemo.eliminated(solo),"stale bullet affected new life");
                h.assertTrue(RoundDemo.boardInfo(solo).getCompound("ffaShields").getByte(rival.getStringUUID())==before,
                        "spawn protection marker");
                if(tacz) h.assertTrue("tacz:fn_fal".equals(rival.getMainHandItem().getOrCreateTag().getString("GunId"))
                        && "AUTO".equals(rival.getMainHandItem().getTag().getString("GunFireMode")),
                        "fixed kit changed on respawn");
                FfaMatch.fire(rival);
                rival.setHealth(1);
                rival.hurt(solo.damageSources().playerAttack(solo),100);
                h.assertTrue(RoundDemo.resultPhase() && RoundDemo.state().stats.row(solo.getUUID()).kills==2,"FFA kill limit");
                RoundDemo.disconnect(rival);
                Rooms.logout(rival);
                rival.serverLevel().players().remove(rival);
                players.remove(rival.getUUID());
            } catch(Throwable e) {cleanup.run();throw e;}
        });
        h.runAfterDelay(295,()->{
            try {
                var returning=guests.get(5);
                players.put(returning.getUUID(),returning);
                try(var binding=Rooms.bind(returning)) {
                    Rooms.recover(returning);
                    RoundLoot.restore(returning);
                    RoundDemo.reconnect(returning);
                    h.assertTrue(returning.gameMode.getGameModeForPlayer()==net.minecraft.world.level.GameType.ADVENTURE
                            && returning.getHealth()==returning.getMaxHealth(),"offline finish left spectator or match health");
                    h.assertTrue(returning.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE),
                            "lost lobby effect after offline finish");
                    returning.setHealth(10);
                    RoundDemo.reconnect(returning);
                    h.assertTrue(returning.getHealth()==10,"replayed lobby health restoration");
                }
                for(var p:guests.subList(4,6))
                    h.assertTrue(p.serverLevel()==w && p.getInventory().getItem(7).getCount()==3,"FFA locker restore");
                if(tacz) for(var p:guests.subList(4,6))
                    h.assertTrue(p.getInventory().getItem(0).getOrCreateTag().getInt("GunCurrentAmmoCount")==3,"lost real gun");
                h.assertTrue(Rooms.action(returning,"create",0) && Rooms.roomId(returning)==recycled,"lowest free room not reused");
                h.assertFalse(Rooms.matchesInstance(recycled,stale),"stale directory target accepted");
                try(var binding=Rooms.bind(guests.get(2))) {
                    h.assertTrue(RoundDemo.running() && !RoundDemo.ffa(),"FFA leaked to competitive");
                }
            } finally {cleanup.run();}
            h.succeed();
        });
    }
}
