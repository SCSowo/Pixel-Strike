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
import net.minecraftforge.common.util.FakePlayer;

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

    // Fake clients have no network or chunk tracker. Emulate only their change of level.
    private static final class Guest extends FakePlayer {
        Guest(ServerLevel level,String name) {
            super(level,new GameProfile(UUID.randomUUID(),name));
            new ServerGamePacketListenerImpl(level.getServer(),new Connection(PacketFlow.SERVERBOUND),this);
            getInventory().setItem(7,new ItemStack(Items.EMERALD,3));
        }
        @Override public void teleportTo(ServerLevel w,double x,double y,double z,float yaw,float pitch) {
            if(w!=serverLevel()) {
                serverLevel().players().remove(this);
                setServerLevel(w);
                w.players().add(this);
            }
            moveTo(x,y,z,yaw,pitch);
        }
    }

    @GameTest(template="rollback",batch="room_session",timeoutTicks=220)
    @SuppressWarnings("unchecked")
    public static void twoMatches(GameTestHelper h) throws Exception {
        var server=h.getLevel().getServer();
        var w=server.overworld();
        var maps=Arena.get(w);
        var map=new CompoundTag();
        var pos=h.absolutePos(new BlockPos(3,3,3));
        for(var at:BlockPos.betweenClosed(pos.offset(-2,-1,-2),pos.offset(2,2,2)))
            w.setBlockAndUpdate(at,(at.getY()<pos.getY()?Blocks.STONE:Blocks.AIR).defaultBlockState());
        map.putIntArray("bounds",Arena.zone(pos.offset(-2,0,-2),pos.offset(2,0,2)));
        for(String key:List.of("a","b","t","ct")) {
            var spot=key.equals("ct")?pos.east():pos.west();
            map.putIntArray(key,Arena.zone(spot,spot));
        }
        var previous=maps.slots.get("9001");
        maps.slots.put("9001",map);
        var field=PlayerList.class.getDeclaredField("playersByUUID");
        field.setAccessible(true);
        var players=(Map<UUID,ServerPlayer>)field.get(server.getPlayerList());
        var guests=List.of(new Guest(w,"Ruby"),new Guest(w,"Rose"),new Guest(w,"Sky"),new Guest(w,"Blue"));
        for(var p:guests) {players.put(p.getUUID(),p);w.players().add(p);}
        Runnable cleanup=()->{
            for(var p:guests) try(var binding=Rooms.bind(p)) {
                if(RoundDemo.running()) RoundDemo.stop();
                RoundDemo.withdraw(p);
                Rooms.logout(p);
                players.remove(p.getUUID());
                p.serverLevel().players().remove(p);
            }
            if(previous==null) maps.slots.remove("9001");else maps.slots.put("9001",previous);
        };
        try {
            var first=guests.get(0);
            var second=guests.get(1);
            h.assertTrue(Rooms.action(first,"t",0) && Rooms.action(second,"ct",0),"public seats");
            h.assertTrue(Rooms.action(second,"ready",0) && Rooms.action(first,"ready",0),"public ready");
            try(var binding=Rooms.bind(first)) {
                var menu=new CompoundTag();
                Rooms.describe(first,menu,maps);
                h.assertTrue(menu.getBoolean("canStart") && menu.getList("presets",10).size()==2 && menu.getUUID("ownerId").equals(first.getUUID())
                        && menu.getList("maps",10).stream().anyMatch(t->((CompoundTag)t).getInt("slot")==9001),"public host menu");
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
            var host=guests.get(0);
            h.assertFalse(Rooms.action(host,"start",9001),"started before ready");
            for(var p:guests) h.assertTrue(Rooms.action(p,"ready",0),"ready");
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
        h.runAfterDelay(125,()->{
            try {
                for(int i=0;i<4;i++) {
                    var p=guests.get(i);
                    try(var binding=Rooms.bind(p)) {
                        h.assertTrue(RoundDemo.casual()==(i<2) && RoundDemo.limit(true)==(i<2?10:5),"preset leaked");
                        h.assertTrue(Rooms.instance(p.serverLevel()) && p.serverLevel()==guests.get(i/2*2).serverLevel()
                            && RoundDemo.participant(p),"missing participant "+i+" "+Rooms.current().flow.phase());
                    }
                }
                h.assertTrue(guests.get(0).serverLevel()!=guests.get(2).serverLevel(),"shared lease");
                var viewer=new Guest(w,"Observer");
                w.players().add(viewer);
                try {
                    h.assertTrue(Rooms.action(viewer,"watch",Rooms.roomId(guests.get(0))) && viewer.isSpectator()
                            && viewer.serverLevel()==guests.get(0).serverLevel(),"watch wrong instance");
                    h.assertTrue(Rooms.action(viewer,"leave",0) && viewer.serverLevel()==w
                            && !viewer.isSpectator(),"watch return");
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
            } finally {cleanup.run();}
            h.succeed();
        });
    }
}
