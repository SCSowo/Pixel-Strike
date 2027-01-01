package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import java.util.UUID;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;
import static io.github.scsowo.pixelstrike.network.ArenaPackets.GUN_ADMIN_CODE;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class GunRemovalGameTest {
    private static final String KEY="m4a1";

    private static final class Capture extends Connection {
        CompoundTag menu=new CompoundTag();
        Capture() {super(PacketFlow.SERVERBOUND);}
        @Override public void send(Packet<?> packet) {
            if(packet instanceof ClientboundCustomPayloadPacket payload
                    && payload.getIdentifier().getNamespace().equals("pixelstrike")) {
                var buf=payload.getData();
                try {
                    if(buf.readVarInt()==8) menu=buf.readNbt();
                } finally {buf.release();}
            }
        }
        CompoundTag rifle() {return gun(KEY);}
        CompoundTag gun(String key) {
            for(var row:menu.getList("items",Tag.TAG_COMPOUND))
                if(key.equals(((CompoundTag)row).getString("key"))) return (CompoundTag)row;
            return new CompoundTag();
        }
        void checkAdmin(GameTestHelper h,int count) {
            h.assertTrue(menu.getString("msg").equals("loadout") && menu.getString("group").equals("gunAdmin")
                    && menu.getInt("code")==GUN_ADMIN_CODE && menu.getBoolean("editGuns"),"missing admin catalog");
            h.assertTrue(!menu.contains("knifeTab") && !menu.contains("knives"),"personal tabs in gun catalog");
            var keys=new java.util.HashSet<String>();
            for(var value:menu.getList("items",Tag.TAG_COMPOUND)) {
                var row=(CompoundTag)value;
                h.assertTrue(keys.add(row.getString("key")) && row.getBoolean("canRemove")
                        && row.contains("price") && row.contains("reserve") && row.contains("reward")
                        && row.contains("group") && row.contains("team") && row.contains("stack"),"duplicate or incomplete gun");
                h.assertTrue(!row.contains("slot") && !row.contains("T") && !row.contains("CT")
                        && !row.contains("startT") && !row.contains("startCT"),"personal slots in gun catalog");
            }
            h.assertTrue(keys.size()==count && keys.contains("ump45") && keys.contains("ak47"),
                    "expected all categories and teams");
            h.assertTrue(keys.stream().noneMatch(CompetitiveGuns::isBuiltInRifle),"retired rifle in gun catalog");
        }
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void botBoard(GameTestHelper h) throws ReflectiveOperationException {
        if(!net.minecraftforge.fml.ModList.get().isLoaded("tacz")) {h.succeed();return;}
        var level=h.getLevel();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BotEditor")) {
            boolean op;
            @Override public boolean hasPermissions(int level) {return op && level<=2;}
        };
        var capture=new Capture();
        new ServerGamePacketListenerImpl(level.getServer(),capture,player);
        var handle=ArenaPackets.class.getDeclaredMethod("handle",ServerPlayer.class,ArenaPackets.Request.class);
        handle.setAccessible(true);
        // Keep both the shared catalog and per-room wallets isolated from other game tests.
        var store=level.getServer().overworld().getDataStorage();
        var previous=GunCatalog.get(level);
        var scope=RoomScope.enter(new RoomScope());
        try {
            var catalog=new GunCatalog();
            store.set("pixelstrike_guns",catalog);
            var manual=new ArenaPackets.Request("botAll",0,"");
            handle.invoke(null,player,manual);
            h.assertTrue(catalog.botAll() && capture.menu.isEmpty(),"non-OP changed AI configuration");
            player.op=true;
            handle.invoke(null,player,new ArenaPackets.Request("botBoard",0,""));
            h.assertTrue(capture.menu.getString("group").equals("botBoard") && capture.menu.getBoolean("all")
                    && capture.menu.getList("items",Tag.TAG_COMPOUND).size()==Shop.gunCount(level),"missing AI catalog");
            h.assertTrue(capture.rifle().getString("team").equals("CT") && capture.rifle().getInt("price")==2900
                    && capture.gun("ak47").getString("team").equals("T") && capture.gun("ak47").getInt("price")==2700,
                    "wrong default rifle teams or prices");
            for(String id:new String[]{CompetitiveGuns.AK,CompetitiveGuns.M4,CompetitiveGuns.M4A4})
                h.assertTrue(capture.gun(id).isEmpty(),"retired rifle in bot board "+id);
            handle.invoke(null,player,manual);
            handle.invoke(null,player,new ArenaPackets.Request("botAdd",0,KEY));
            handle.invoke(null,player,new ArenaPackets.Request("botAdd",0,"ump45"));
            handle.invoke(null,player,new ArenaPackets.Request("botAdd",1,KEY));
            h.assertTrue(capture.rifle().getBoolean("ctSelected") && !capture.rifle().getBoolean("tSelected")
                    && capture.gun("ump45").getBoolean("tSelected") && !capture.gun("ump45").getBoolean("ctSelected"),
                    "team restrictions or independent selections lost");
            var saved=capture.menu.getList("items",Tag.TAG_COMPOUND).copy();
            var ump=ItemStack.of(capture.gun("ump45").getCompound("stack"));
            var pistol=ItemStack.of(capture.gun("deagle").getCompound("stack"));
            h.assertTrue(Shop.botMayPickUp(true,ump) && !Shop.botMayPickUp(false,ump)
                    && !Shop.botMayPickUp(false,pistol),"empty category became unrestricted");
            handle.invoke(null,player,new ArenaPackets.Request("botAll",1,""));
            var drop=new ArenaPackets.Request("botDrop",1,KEY);
            handle.invoke(null,player,drop);
            handle.invoke(null,player,new ArenaPackets.Request("botAdd",1,"ump45"));
            h.assertTrue(capture.menu.getBoolean("all") && Shop.botMayPickUp(false,ump)
                    && Shop.botMayPickUp(false,pistol),"all did not unlock both weapon types");
            handle.invoke(null,player,manual);
            h.assertTrue(!capture.menu.getBoolean("all") && saved.equals(capture.menu.get("items"))
                    && !Shop.botMayPickUp(false,ump),"all overwrote saved choices");
            var ct=UUID.randomUUID();
            var t=UUID.randomUUID();
            Shop.beginHalf(level,java.util.Set.of(ct,t),true);
            var defender=Shop.equipBot(ct,false);
            h.assertTrue("tacz:m4a1".equals(defender.primary().getOrCreateTag().getString("GunId"))
                    && "tacz:m1911".equals(defender.pistol().getOrCreateTag().getString("GunId")),"CT buy");
            h.assertTrue("tacz:ump45".equals(Shop.equipBot(t,true).primary().getOrCreateTag().getString("GunId")),"T buy");
            handle.invoke(null,player,drop);
            h.assertTrue(!Shop.botMayPickUp(false,defender.primary()) && Shop.botMayPickUp(true,ump),
                    "removing the final CT gun enabled fallback or changed T");
            // Even with an old pack installed, an OP holding its item cannot re-register it.
            for(String id:new String[]{CompetitiveGuns.AK,CompetitiveGuns.M4,CompetitiveGuns.M4A4}) {
                var stale=defender.primary().copy();
                stale.getOrCreateTag().putString("GunId",id);
                player.getInventory().setItem(0,stale);
                Shop.editGun(player,new ArenaPackets.GunEdit(GUN_ADMIN_CODE,true,id,"",3000,90,300));
                h.assertTrue("gunAdmin".equals(capture.menu.getString("group")) && !capture.menu.contains("heldGun")
                        && capture.gun(id).isEmpty() && catalog.entries().isEmpty(),"re-registered retired rifle "+id);
            }
        } finally {
            store.set("pixelstrike_guns",previous);
            RoomScope.enter(scope);
        }
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void savedAttachments(GameTestHelper h) {
        if(!net.minecraftforge.fml.ModList.get().isLoaded("tacz")) {h.succeed();return;}
        var level=h.getLevel();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BuildEditor")) {
            @Override public boolean hasPermissions(int level) {return level<=2;}
        };
        var capture=new Capture();
        new ServerGamePacketListenerImpl(level.getServer(),capture,player);
        var store=level.getServer().overworld().getDataStorage();
        var previous=GunCatalog.get(level);
        var scope=RoomScope.enter(new RoomScope());
        try {
            var catalog=new GunCatalog();
            store.set("pixelstrike_guns",catalog);
            var bare=Shop.cleanGun(level,"tacz:m4a1");
            var fitted=bare.copy();
            var build=new CompoundTag();
            build.putString("GunId","tacz:m4a1");
            var mag=new CompoundTag();
            mag.putString("AttachmentId","tacz:extended_mag_1");
            build.put("EXTENDED_MAG",mag);
            h.assertTrue(GunBuild.apply(fitted,build) && GunBuild.capacity(fitted)==40,"missing extended M4A1");
            fitted.getOrCreateTag().putString("private","do not export");
            fitted.getOrCreateTag().putInt("GunCurrentAmmoCount",4);
            player.getInventory().setItem(0,fitted);
            Shop.gunAdmin(player,"");
            var preview=ItemStack.of(capture.menu.getCompound("heldGun").getCompound("stack"));
            h.assertTrue(GunBuild.capacity(preview)==40 && !preview.getOrCreateTag().contains("private"),
                    "held preview did not rebuild a clean fitted model");
            var add=new ArenaPackets.GunEdit(GUN_ADMIN_CODE,true,KEY,"CT",2900,120,300);
            Shop.editGun(player,add);
            var saved=catalog.entry(KEY).build();
            h.assertTrue(saved.contains("EXTENDED_MAG") && !saved.contains("private"),"missing or unsafe saved build");
            h.assertTrue(fitted.getTag().getInt("GunCurrentAmmoCount")==4,"registration changed main hand");
            // Changing prices must not capture a bare gun now in the editor's hand.
            player.getInventory().setItem(0,bare.copy());
            Shop.editGun(player,new ArenaPackets.GunEdit(GUN_ADMIN_CODE,false,KEY,"CT",3000,77,350));
            h.assertTrue(saved.equals(catalog.entry(KEY).build()),"price edit cleared attachments");
            catalog=GunCatalog.load(catalog.save(new CompoundTag()));
            store.set("pixelstrike_guns",catalog);
            Shop.roomStock(player,"roomStock",0,"");
            var model=ItemStack.of(capture.rifle().getCompound("stack"));
            h.assertTrue(GunBuild.capacity(model)==40 && !model.getOrCreateTag().contains("private")
                    && capture.rifle().getInt("reserve")==77,"inventory preview lost build");
            catalog.botAll(false);
            catalog.botSelect(GunCatalog.Pool.CT_PRIMARY,KEY,true);
            catalog.starter(GunCatalog.Pool.CT_PRIMARY,KEY,true);
            var ct=UUID.randomUUID();
            Shop.beginHalf(level,java.util.Set.of(ct,player.getUUID()),true);
            var bot=Shop.equipBot(ct,false).primary();
            player.getInventory().setItem(0,ItemStack.EMPTY);
            Shop.prepare(player);
            var starter=player.getInventory().items.stream().filter(RoundLoot::gun)
                    .filter(g->"tacz:m4a1".equals(g.getOrCreateTag().getString("GunId"))).findFirst().orElseThrow();
            for(var gun:java.util.List.of(bot,starter)) {
                MatchSupply.tick(gun);
                // CapacityMixin excludes the chamber on an issued, tracked gun.
                h.assertTrue(saved.equals(GunBuild.capture(gun)) && MatchSupply.capacity(gun)==39
                        && gun.getOrCreateTag().getInt("GunCurrentAmmoCount")==39
                        && gun.getTag().getBoolean("HasBulletInBarrel") && gun.getTag().getInt("DummyAmmo")==77,
                        (gun==bot?"bot":"starter")+" received incorrect magazine or reserve");
            }
            var clean=Shop.cleanGun(level,"tacz:m4a1");
            h.assertTrue(GunBuild.capacity(clean)==30 && !clean.getOrCreateTag().contains(MatchSupply.CONFIGURED_RESERVE),
                    "defusal build leaked into FFA");
            h.assertTrue(GunBuild.apply(clean,build),"FFA attachment");
            clean.getOrCreateTag().putInt(MatchSupply.MAGAZINE,40);
            var issued=Shop.issueFfa(clean);
            h.assertTrue(!Shop.issued(clean) && Shop.issued(issued) && MatchSupply.capacity(issued)==39
                    && issued.getOrCreateTag().getInt("DummyAmmo")==120,"FFA issue altered the template or lost capacity");
            player.getInventory().setItem(0,bare);
            h.assertTrue(Shop.addHeld(player,"CT",3000,77,350)==1 && catalog.entry(KEY).build().isEmpty(),
                    "re-registering a bare gun kept the old attachments");
            player.getInventory().setItem(0,fitted);
            Shop.editGun(player,new ArenaPackets.GunEdit(GUN_ADMIN_CODE,true,KEY,"CT",3000,77,350));
            h.assertTrue(catalog.entry(KEY).build().equals(saved),"same-price re-registration ignored the build");
            Shop.removeGun(player,GUN_ADMIN_CODE,KEY);
            h.assertTrue(catalog.entry(KEY)==null && Shop.cleanGun(level,"tacz:m4a1").isEmpty(),"removed gun still available");
            Shop.editGun(player,add);
            h.assertTrue(catalog.entry(KEY).build().equals(saved),"preset restoration discarded the new build");
        } finally {
            store.set("pixelstrike_guns",previous);
            RoomScope.enter(scope);
        }
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void removeAndRestorePreset(GameTestHelper h) throws ReflectiveOperationException {
        if(!net.minecraftforge.fml.ModList.get().isLoaded("tacz")) {h.succeed();return;}
        var level=h.getLevel();
        var catalog=GunCatalog.get(level);
        h.assertTrue(!RoundDemo.running() && !catalog.removed(KEY) &&
                catalog.entries().stream().noneMatch(e->KEY.equals(e.key())),"requires unmodified TaCZ M4A1");
        for(var pool:GunCatalog.Pool.values()) for(boolean start:new boolean[]{false,true})
            h.assertTrue(!catalog.choices(pool,start).contains(KEY),"requires unassigned TaCZ M4A1");
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"GunEditor")) {
            boolean op;
            @Override public boolean hasPermissions(int level) {return op && level<=2;}
        };
        var capture=new Capture();
        new ServerGamePacketListenerImpl(level.getServer(),capture,player);
        var handle=ArenaPackets.class.getDeclaredMethod("handle",ServerPlayer.class,ArenaPackets.Request.class);
        handle.setAccessible(true);
        var remove=new ArenaPackets.Request("gunRemove",50,KEY);
        var admin=new ArenaPackets.Request("gunAdmin",0,"");
        var adminRemove=new ArenaPackets.Request("gunRemove",GUN_ADMIN_CODE,KEY);
        var edit=new ArenaPackets.GunEdit(GUN_ADMIN_CODE,false,KEY,"",3210,88,440);
        try {
            handle.invoke(null,player,admin);
            handle.invoke(null,player,adminRemove);
            Shop.editGun(player,edit);
            h.assertTrue(capture.menu.isEmpty() && !catalog.removed(KEY)
                    && catalog.entries().stream().noneMatch(e->KEY.equals(e.key())),"non-OP catalog access");
            Shop.loadout(player,50,"");
            h.assertTrue(!capture.rifle().getBoolean("canRemove"),"player allowed to remove");
            handle.invoke(null,player,remove);
            player.op=true;
            for(int wrong:new int[]{-1,20,40,55,61}) Shop.removeGun(player,wrong,KEY);
            Shop.loadout(player,50,"");
            var before=capture.rifle();
            h.assertTrue(before.getBoolean("canRemove") && before.getInt("slot")>=0,"missing admin action");
            var original=ItemStack.of(before.getCompound("stack"));
            player.getInventory().setItem(0,original.copy());
            int count=Shop.gunCount(level);
            handle.invoke(null,player,remove);
            h.assertTrue(capture.rifle().isEmpty() && catalog.removed(KEY) && Shop.gunCount(level)==count-1,"remove");
            var held=capture.menu.getCompound("heldGun");
            h.assertTrue(held.getBoolean("new") && !held.getBoolean("canRemove")
                    && held.getInt("price")==before.getInt("price") && held.getString("team").equals("CT"),"restore defaults");
            Shop.clear(level);
            h.assertTrue(Shop.gunCount(level)==count-1,"preset returned on rebuild");
            Shop.editGun(player,new ArenaPackets.GunEdit(50,true,KEY,"CT",held.getInt("price"),
                    held.getInt("reserve"),held.getInt("reward")));
            h.assertTrue(capture.rifle().equals(before) && Shop.gunCount(level)==count,"original slot and settings");
            h.assertTrue(ItemStack.matches(original,player.getMainHandItem()),"main hand changed");
            // Admin actions must leave the player's saved lineup intact, even for a gun in use.
            var slots=new ListTag();
            slots.add(StringTag.valueOf(KEY));
            MatchArchive.profile(player).put("pixelstrike:CT_rifles",slots);
            var personal=MatchArchive.profile(player).copy();
            handle.invoke(null,player,admin);
            capture.checkAdmin(h,count);
            Shop.editGun(player,edit);
            capture.checkAdmin(h,count);
            h.assertTrue(capture.rifle().getInt("price")==3210 && capture.rifle().getString("team").isEmpty()
                    && KEY.equals(capture.menu.getString("focus")),"edited shared gun missing");
            handle.invoke(null,player,adminRemove);
            capture.checkAdmin(h,count-1);
            h.assertTrue(catalog.removed(KEY) && capture.rifle().isEmpty()
                    && capture.menu.getCompound("heldGun").getBoolean("new"),"admin remove");
            Shop.editGun(player,new ArenaPackets.GunEdit(GUN_ADMIN_CODE,true,KEY,"CT",held.getInt("price"),
                    held.getInt("reserve"),held.getInt("reward")));
            capture.checkAdmin(h,count);
            h.assertTrue(!catalog.removed(KEY) && capture.rifle().getInt("price")==before.getInt("price"),"admin restore");
            h.assertTrue(personal.equals(MatchArchive.profile(player)),"admin changed personal loadout");
        } finally {
            if(catalog.entries().stream().anyMatch(e->KEY.equals(e.key()))) catalog.remove(KEY,true);
            catalog.restorePreset(KEY);
            Shop.clear(level);
        }
        h.succeed();
    }
}
