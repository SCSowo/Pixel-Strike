package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class MatchHudGameTest {
    private static java.lang.reflect.Field field(String name) throws ReflectiveOperationException {
        var field=RoundDemo.State.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static FakePlayer player(GameTestHelper h,String name) {
        var level=h.getLevel();
        var p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),name));
        new ServerGamePacketListenerImpl(level.getServer(),new Connection(PacketFlow.SERVERBOUND),p);
        var pos=h.absolutePos(new BlockPos(3,3,3));
        p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        return p;
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void spectatorHotbar(GameTestHelper h) {
        var player=player(h,"TestWatch");
        var inv=player.getInventory();
        inv.selected=8;
        inv.setItem(8,new ItemStack(Items.COMPASS));
        inv.offhand.set(0,new ItemStack(Items.SHIELD));
        var human=WatchFrame.bar(player);
        h.assertTrue(human.getInt("selected")==8 && ItemStack.of(human.getCompound("8")).is(Items.COMPASS)
                && ItemStack.of(human.getCompound("9")).is(Items.SHIELD),"player selection or offhand moved");

        var rifle=new ItemStack(Items.CROSSBOW);
        var tag=rifle.getOrCreateTag();
        tag.putString("GunId","test:rifle");
        tag.putString("GunFireMode","AUTO");
        tag.putInt("GunCurrentAmmoCount",11);
        tag.putInt("DummyAmmo",47);
        tag.putBoolean("HasBulletInBarrel",true);
        tag.putUUID("pixelstrike:supply",UUID.randomUUID());
        tag.putInt(MatchSupply.MAGAZINE,41);
        tag.putString("private","not for the observer");
        inv.setItem(8,rifle);
        var icon=ItemStack.of(WatchFrame.bar(player).getCompound("8")).getTag();
        h.assertTrue(icon!=null && icon.getInt("GunCurrentAmmoCount")==11 && icon.getInt("DummyAmmo")==47
                && icon.getBoolean("HasBulletInBarrel") && icon.getInt("ammoCapacity")==40
                && icon.getString("GunFireMode").equals("AUTO"),"observer ammo, chamber or fitted capacity");
        h.assertTrue(!icon.contains("private") && !icon.contains("pixelstrike:supply") && !tag.contains("ammoCapacity"),
                "watch frame must not leak or mutate the original gun");

        var bot=Guards.TYPE.get().create(h.getLevel());
        var primary=new ItemStack(Items.CROSSBOW);
        var pistol=new ItemStack(Items.BOW);
        var grenades=EnumSet.allOf(UtilityItem.Kind.class);
        bot.loadout=new Shop.BotLoadout(primary,pistol,true,grenades);
        bot.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,pistol);
        var ct=WatchFrame.bar(bot);
        h.assertTrue(ct.getInt("selected")==1 && ItemStack.of(ct.getCompound("0")).is(Items.CROSSBOW)
                && ItemStack.of(ct.getCompound("1")).is(Items.BOW),"sidearm selection while carrying a primary");
        h.assertTrue(RoundLoot.blade(ItemStack.of(ct.getCompound("2"))) && ItemStack.of(ct.getCompound("3")).is(Items.SHEARS)
                && !ct.contains("8"),"CT knife, kit or spare slot");
        int i=4;
        for(var kind:grenades)
            h.assertTrue(ItemStack.of(ct.getCompound(Integer.toString(i++))).is(kind.stack().getItem()),"utility moved");
        grenades.clear();
        bot.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,primary);
        var empty=WatchFrame.bar(bot);
        h.assertTrue(empty.getInt("selected")==0 && !empty.contains("4")
                && ItemStack.of(empty.getCompound("3")).is(Items.SHEARS),"kit shifted after throwing");
        bot.t=true;
        bot.pack=new ItemStack(PixelStrikeItems.C4.get());
        bot.progress=1;
        var t=WatchFrame.bar(bot);
        h.assertTrue(t.getInt("selected")==3 && ItemStack.of(t.getCompound("3")).is(PixelStrikeItems.C4.get()),
                "planting must select the bomb in slot 4");
        h.succeed();
    }

    // Use isolated inventories on the Forge test server, without starting a world-wide match.
    @GameTest(template="rollback",timeoutTicks=60)
    @SuppressWarnings("unchecked")
    public static void roundEquipment(GameTestHelper h) throws ReflectiveOperationException {
        var level=h.getLevel();
        var t=player(h,"TestCarry");
        var ct=player(h,"TestKit");
        var spawns=(Map<UUID,SpawnPoints.Spawn>)field("spawns").get(RoundDemo.state());
        var teams=(Map<UUID,Boolean>)field("teams").get(RoundDemo.state());
        var originalClock=field("clock").get(RoundDemo.state());
        var originalPause=field("pause").get(RoundDemo.state());
        var originalLevel=field("level").get(RoundDemo.state());
        var clock=new RoundClock();
        var pause=new MatchPause();
        try {
            field("level").set(RoundDemo.state(),level);
            field("clock").set(RoundDemo.state(),clock);
            field("pause").set(RoundDemo.state(),pause);
            clock.begin();
            for(var p:List.of(t,ct)) {
                spawns.put(p.getUUID(),new SpawnPoints.Spawn(p.position(),0,0));
                teams.put(p.getUUID(),p==t);
                p.getInventory().setItem(3,new ItemStack(Items.DIAMOND,3));
            }
            RoundLoot.start(level);
            RoundLoot.issuePending(t);
            h.assertTrue(RoundLoot.current(t.getInventory().getItem(3)),"C4 must occupy slot 4");
            h.assertTrue(RoundLoot.displace(ct,new ItemStack(Items.SHEARS)),"drop kit");
            int id=RoundLoot.manualIds()[0];
            var kit=(ItemEntity)level.getEntity(id);
            kit.setPos(t.getEyePosition().add(0,0,1.25));
            RoundLoot.pickup(t,id);
            h.assertTrue(kit.isAlive() && t.getInventory().countItem(Items.SHEARS)==0,"T took the kit");
            RoundLoot.pickup(ct,id);
            h.assertTrue(!kit.isAlive() && ct.getInventory().getItem(3).is(Items.SHEARS),"CT kit missing from slot 4");
            for(var p:List.of(t,ct)) {
                var inv=p.getInventory();
                inv.offhand.set(0,inv.items.set(3,ItemStack.EMPTY));
                RoundLoot.arrange(p);
                h.assertTrue(inv.offhand.get(0).isEmpty() && !inv.getItem(3).isEmpty(),"offhand swap");
                h.assertTrue(inv.countItem(Items.DIAMOND)==3,"slot 4 contents lost");
            }

            clock.phase=RoundClock.Phase.LIVE;
            DamageReport.shot(t,t,ct,"tacz:ak47",false);
            DamageReport.hit(ct,ct.damageSources().playerAttack(t),23);
            DamageReport.death(t.getUUID(),ct.getUUID());
            ct.setPos(t.position().add(0,0,-2));
            TeamRadar.died(List.of(t),ct,false);
            var marker=TeamRadar.markers(false,false).getIntArray(0);
            ct.setPos(ct.position().add(3,0,0));
            h.assertTrue(Arrays.equals(TeamRadar.markers(false,false).getIntArray(0),marker)
                    && marker[3]==0 && marker[1]!=Math.round(ct.getX()*8),"moving ally cross");
            h.assertTrue(TeamRadar.markers(true,false).getIntArray(0).length==1,"hidden enemy position leaked");
            h.assertTrue(TeamRadar.markers(true,true).getIntArray(0).length==5,"broadcast cross");
            ct.setPos(t.position().add(0,0,2));
            TeamRadar.died(List.of(t),ct,false);
            var enemy=TeamRadar.markers(true,false).getIntArray(0);
            h.assertTrue(enemy.length==5 && enemy[3]==1 && enemy[2]==Math.round(ct.getZ()*8),"missing witnessed enemy cross");
            TeamRadar.clear();
            h.assertTrue(TeamRadar.markers(true,true).isEmpty(),"old cross");

            clock.begin();
            pause.disconnect(UUID.randomUUID(),true,false,clock.phase);
            h.assertTrue(RoundDemo.paused() && RoundDemo.shopAccess(t).inZone() && RoundDemo.buyTime(t)>0,"no shop in technical pause");
            h.assertTrue(!RoundDemo.canTakeLoot(ct,true),"pause unlocked pickups");
            var state=new CompoundTag();
            RoundDemo.report(ct,state);
            var row=state.getList("report",10).getCompound(0);
            h.assertTrue(state.getBoolean("previous") && row.getBoolean("death")
                    && row.getInt("hp")==23 && row.getString("weapon").equals("AK47"),"lost previous report");
            t.moveTo(t.position().add(8,0,0));
            h.assertTrue(!RoundDemo.shopAccess(t).inZone() && RoundDemo.buyTime(t)==0,"buy outside spawn");
        } finally {
            TeamRadar.clear();
            DamageReport.clear();
            RoundLoot.clear();
            for(var p:List.of(t,ct)) {
                spawns.remove(p.getUUID());teams.remove(p.getUUID());
            }
            field("clock").set(RoundDemo.state(),originalClock);
            field("pause").set(RoundDemo.state(),originalPause);
            field("level").set(RoundDemo.state(),originalLevel);
        }
        h.succeed();
    }
}
