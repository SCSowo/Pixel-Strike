package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class FfaLoadoutsGameTest {
    @GameTest(template="rollback",timeoutTicks=60)
    public static void personalDeathmatchLoadouts(GameTestHelper h) {
        if(!ModList.get().isLoaded("tacz")) {h.succeed();return;}
        var world=h.getLevel();
        var store=world.getServer().overworld().getDataStorage();
        var previous=GunCatalog.get(world);
        var scope=RoomScope.enter(new RoomScope());
        try {
            var catalog=new GunCatalog();
            store.set("pixelstrike_guns",catalog);
            Shop.state().half=UUID.randomUUID();
            var player=new FakePlayer(world,new GameProfile(UUID.randomUUID(),"FfaKit"));
            var other=new FakePlayer(world,new GameProfile(UUID.randomUUID(),"FfaGuest"));
            var id=player.getUUID();
            var room=new FfaLoadouts();
            var second=new FfaLoadouts();
            h.assertTrue(room.request(player,"preview","empty").getBoolean("noGun"),"empty hand was accepted");
            var bare=Shop.cleanGun(world,"tacz:m4a1");
            var fitted=bare.copy();
            var build=new CompoundTag();
            build.putString("GunId","tacz:m4a1");
            var mag=new CompoundTag();
            mag.putString("AttachmentId","tacz:extended_mag_1");
            build.put("EXTENDED_MAG",mag);
            h.assertTrue(GunBuild.apply(fitted,build) && GunBuild.capacity(fitted)==40,"missing TaCZ extended magazine");
            fitted.getTag().putInt("GunCurrentAmmoCount",3);
            fitted.getTag().putInt("DummyAmmo",777);
            fitted.getTag().putString("private","original");
            player.getInventory().setItem(0,fitted);
            var original=fitted.copy();
            var preview=room.request(player,"preview","first");
            var shown=ItemStack.of(preview.getCompound("gun"));
            h.assertTrue("first".equals(preview.getString("token")) && !preview.getBoolean("equipped")
                    && GunBuild.capacity(shown)==40 && !shown.getTag().contains("private")
                    && shown.getTag().getInt("DummyAmmo")!=777,"invalid preview or leaked private NBT");
            h.assertTrue(preview.getInt("rpm")>0 && preview.getInt("pellets")==1
                    && preview.getFloat("raw10")>0 && preview.getFloat("body25")>0
                    && preview.getFloat("head45")>=preview.getFloat("body45"),"missing server damage profile");
            h.assertTrue(room.request(player,"equip","empty")==null && room.request(other,"equip","first")==null
                    && second.request(player,"equip","first")==null,"stale, foreign or cross-room token accepted");

            player.getInventory().setItem(0,Shop.cleanGun(world,"tacz:ak47"));
            var changed=room.request(player,"equip","first");
            h.assertTrue(changed.getBoolean("changed") && !room.equipped(id)
                    && "tacz:ak47".equals(ItemStack.of(changed.getCompound("gun")).getTag().getString("GunId")),
                    "gun switch after preview was not rejected");
            player.getInventory().setItem(0,fitted);
            room.request(player,"preview","new");
            var selected=room.request(player,"equip","new");
            h.assertTrue(selected.getBoolean("equipped") && !selected.contains("selectedStats") && room.equipped(id)
                    && GunBuild.capacity(ItemStack.of(selected.getCompound("selected")))==40,"selection lost the magazine");
            h.assertTrue(!room.request(other,"preview","new").contains("selected")
                    && !second.request(player,"preview","new").contains("selected")
                    && second.snapshot(world,Set.of(id)).isEmpty(),"private kit leaked to another player or room");
            h.assertTrue(room.request(player,"clear","first")==null && room.equipped(id),"stale clear accepted");
            player.getInventory().setItem(0,bare);
            var swapped=room.request(player,"equip","new");
            h.assertTrue(swapped.getBoolean("changed") && !swapped.getBoolean("equipped")
                    && GunBuild.capacity(ItemStack.of(swapped.getCompound("selected")))==40,"attachment switch replaced kit");
            var saved=swapped.getCompound("selectedStats");
            h.assertTrue(saved.getInt("rpm")==selected.getInt("rpm") && saved.getInt("pellets")==1
                    && saved.getFloat("body10")==selected.getFloat("body10")
                    && saved.getFloat("head45")==selected.getFloat("head45")
                    && GunBuild.capacity(ItemStack.of(swapped.getCompound("gun")))==30,
                    "same-model preview missing selected configuration or showing the wrong magazine");
            player.getInventory().setItem(0,Shop.cleanGun(world,"tacz:ak47"));
            var alternate=room.request(player,"preview","new");
            h.assertTrue(!alternate.getBoolean("equipped") && alternate.getCompound("selectedStats").equals(saved)
                    && alternate.getInt("rpm")!=saved.getInt("rpm"),"preview replaced selected stats");
            player.getInventory().setItem(0,ItemStack.EMPTY);
            var empty=room.request(player,"preview","new");
            h.assertTrue(empty.getBoolean("noGun") && empty.getCompound("selectedStats").equals(saved)
                    && !empty.contains("gun"),"saved profile not accessible without held gun");

            var kits=room.snapshot(world,Set.of(id,other.getUUID()));
            h.assertTrue(kits.keySet().equals(Set.of(id)) && room.request(player,"clear","new")==null,
                    "snapshot did not expire preview tokens");
            var kit=kits.get(id);
            var issued=kit.issue();
            h.assertTrue(Shop.issued(issued) && MatchSupply.tracked(issued) && MatchSupply.capacity(issued)==39
                    && build.equals(GunBuild.capture(issued))
                    && issued.getTag().getInt("GunCurrentAmmoCount")==39 && issued.getTag().getBoolean("HasBulletInBarrel")
                    && issued.getTag().getInt("DummyAmmo")==120 && !issued.getTag().contains("private"),"invalid issued kit");
            issued.getTag().putInt("GunCurrentAmmoCount",0);
            h.assertTrue(FfaLoadouts.analyze(world,issued)==null && !Shop.issued(kit.template())
                    && kit.issue().getTag().getInt("GunCurrentAmmoCount")==39,"issued gun reused as a template");
            player.getInventory().setItem(0,fitted);
            room.request(player,"preview","again");
            var cleared=room.request(player,"clear","again");
            h.assertTrue(!cleared.contains("selected") && !cleared.contains("selectedStats")
                    && !room.equipped(id),"clear left a selected weapon");
            room.request(player,"preview","last");
            h.assertTrue(room.request(player,"equip","last").getBoolean("equipped"),"could not re-equip");
            h.assertTrue(catalog.remove("m4a1",true) && room.snapshot(world,Set.of(id)).isEmpty()
                    && !room.equipped(id),"removed weapon survived launch validation");
            h.assertTrue(ItemStack.matches(player.getMainHandItem(),original),"FFA changed the player's real weapon");
        } finally {
            store.set("pixelstrike_guns",previous);
            RoomScope.enter(scope);
        }
        h.succeed();
    }
}
