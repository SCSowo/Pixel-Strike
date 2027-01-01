package io.github.scsowo.pixelstrike.demo;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class MatchSupplyGameTest {
    private static final List<String> RETIRED=List.of(CompetitiveGuns.AK,CompetitiveGuns.M4,CompetitiveGuns.M4A4);

    @GameTest(template="rollback",timeoutTicks=40)
    public static void soloStorage(GameTestHelper h) {
        var p=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(),"Storage"));
        var gun=BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("tacz:modern_kinetic_gun"));
        var inv=p.getInventory();
        var ids=List.of(CompetitiveGuns.AK,"tacz:ak47",CompetitiveGuns.M4,"tacz:m4a1",CompetitiveGuns.M4A4);
        var originals=new ItemStack[ids.size()];
        for(int i=0;i<ids.size();i++) {
            var item=new ItemStack(gun.orElse(Items.STICK));
            item.getOrCreateTag().putString("GunId",ids.get(i));
            item.getOrCreateTag().putInt("GunCurrentAmmoCount",7+i);
            originals[i]=item.copy();
            inv.setItem(i,item);
        }
        Shop.storeRetiredRifles(p);
        for(int i=0;i<ids.size();i++)
            h.assertTrue(RETIRED.contains(ids.get(i))?inv.getItem(i).isEmpty():ItemStack.matches(originals[i],inv.getItem(i)),
                    "unexpected solo replacement "+ids.get(i));
        RoundLoot.unlock(p);
        for(int i=0;i<ids.size();i++) {
            h.assertTrue(ItemStack.matches(originals[i],inv.getItem(i)),"original data lost "+ids.get(i));
            inv.removeItemNoUpdate(i);
        }
        RoundLoot.unlock(p);
        h.assertTrue(inv.isEmpty(),"stored rifle returned twice");
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void competitiveCatalog(GameTestHelper h) throws ReflectiveOperationException {
        h.assertTrue(!RoundDemo.running(),"cannot isolate shop during a match");
        var level=h.getLevel();
        boolean installed=net.minecraftforge.fml.ModList.get().isLoaded("tacz");
        // Keep old customizations intact even when the corresponding pack is absent.
        var saved=new GunCatalog();
        for(String id:RETIRED) {
            var pool=id.equals(CompetitiveGuns.AK)?GunCatalog.Pool.T_PRIMARY:GunCatalog.Pool.CT_PRIMARY;
            h.assertTrue(saved.put(new GunCatalog.Entry(id,pool.team,3410,74,410)),id+" legacy setting");
            saved.select(pool,id,true);
            saved.starter(pool,id,true);
        }
        var original=saved.save(new CompoundTag());
        var catalog=GunCatalog.load(original.copy());
        var store=level.getServer().overworld().getDataStorage();
        var previous=GunCatalog.get(level);
        var scope=RoomScope.enter(new RoomScope());
        try {
            store.set("pixelstrike_guns",catalog);
            Shop.beginHalf(level,java.util.Set.of());
            for(String id:RETIRED) {
                var stale=new ItemStack(Items.STICK);
                stale.getOrCreateTag().putString("GunId",id);
                h.assertTrue(CompetitiveGuns.retired(stale) && CompetitiveGuns.get(id)==null
                        && !CompetitiveGuns.hipFireOnly(stale),id+" still enabled");
                h.assertFalse(Shop.botMayPickUp(true,stale) || Shop.botMayPickUp(false,stale),id+" AI pickup");
                h.assertFalse(Shop.catalogGun(level,id),id+" resolved from an old save");
                var icon=new CompoundTag();
                Shop.putIcon(icon,"",id,null);
                h.assertFalse(icon.contains("icon"),id+" unexpected shop icon");
            }
            for(String id:List.of("tacz:ak47","tacz:m4a1")) {
                var tag=new CompoundTag();
                Shop.putIcon(tag,"",id,null);
                var stack=ItemStack.of(tag.getCompound("icon"));
                boolean ak=id.equals("tacz:ak47");
                h.assertTrue(Shop.catalogGun(level,id)==installed && stack.isEmpty()!=installed,id+" catalog availability");
                if(stack.isEmpty()) continue;
                h.assertTrue(id.equals(stack.getTag().getString("GunId")),id+" unexpected replacement");
                h.assertFalse(CompetitiveGuns.retired(stack),id+" stock rifle disabled");
                h.assertTrue(Shop.weaponValue(stack)==(ak?2700:2900),id+" market price");
                MatchSupply.refill(stack,UUID.randomUUID());
                var n=stack.getTag();
                h.assertTrue(n.getInt("GunCurrentAmmoCount")==29 && n.getBoolean("HasBulletInBarrel")
                        && n.getInt("DummyAmmo")==(ak?90:120),id+" ammo");
            }
            // Inspect every candidate, including those from TaCZ's index before lazy resolution.
            var ffa=new Shop.FfaPool();
            var candidates=Shop.FfaPool.class.getDeclaredField("keys");
            candidates.setAccessible(true);
            var keys=(List<?>)candidates.get(ffa);
            for(String id:RETIRED) h.assertFalse(keys.contains(id),id+" leaked into FFA");
            if(installed) h.assertTrue(keys.contains("ak47") && keys.contains("m4a1"),"missing stock FFA rifles");
            h.assertTrue(catalog.save(new CompoundTag()).equals(original),"old settings changed on catalog rebuild");
        } finally {
            store.set("pixelstrike_guns",previous);
            RoomScope.enter(scope);
        }
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void rifleAim(GameTestHelper h) throws ReflectiveOperationException {
        if(net.minecraftforge.fml.ModList.get().isLoaded("tacz")) {
            var shooter=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),
                    new com.mojang.authlib.GameProfile(UUID.randomUUID(),"RifleAim"));
            var operator=Class.forName("com.tacz.guns.api.entity.IGunOperator");
            var aim=operator.getMethod("aim",boolean.class);
            var state=operator.getMethod("getDataHolder").invoke(shooter);
            var aiming=state.getClass().getField("isAiming");
            var gun=BuiltInRegistries.ITEM.get(ResourceLocation.tryParse("tacz:modern_kinetic_gun"));
            for(String id:List.of("tacz:aug","tacz:m4a1","tacz:ak47")) {
                var stack=new ItemStack(gun);
                stack.getOrCreateTag().putString("GunId",id);
                shooter.getInventory().setItem(0,stack);
                aim.invoke(shooter,true);
                h.assertTrue(aiming.getBoolean(state),id+" server aim");
                aim.invoke(shooter,false);
                h.assertTrue(!aiming.getBoolean(state),id+" aim release");
            }
        }
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void fullMagazine(GameTestHelper h) {
        var item=BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("tacz:modern_kinetic_gun"));
        if(item.isPresent()) {
            check(h,item.get(),"tacz:uzi",20,true);
            check(h,item.get(),"tacz:m249",75,true);
            check(h,item.get(),"tacz:ak47",30,false);
            check(h,item.get(),"tacz:m4a1",30,false);
            check(h,item.get(),"tacz:ai_awp",5,false);
        }
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=40)
    public static void partialReload(GameTestHelper h) {
        // Exercise the tick path even on the standalone Forge server without a gun pack.
        var stack=new ItemStack(Items.STICK);
        var n=stack.getOrCreateTag();
        n.putString("GunId","tacz:ak47");
        n.putUUID("pixelstrike:supply",UUID.randomUUID());
        MatchSupply.fill(n,KitRules.supply("tacz:ak47"),false);
        for(int left:new int[]{89,89,76,46,16,0}) {
            n.putInt("DummyAmmo",left);
            MatchSupply.tick(stack);
            h.assertTrue(n.getInt("DummyAmmo")==left,"reserve should stay at "+left);
        }
        n.putInt("DummyAmmo",90);
        MatchSupply.tick(stack);
        h.assertTrue(n.getInt("DummyAmmo")==0,"reserve grew outside refill");
        h.succeed();
    }

    private static void check(GameTestHelper h,Item gun,String id,int size,boolean open) {
        var stack=new ItemStack(gun);
        var n=stack.getOrCreateTag();
        n.putString("GunId",id);
        n.putInt("pixelstrike:mag",size);
        n.putInt(MatchSupply.CONFIGURED_RESERVE,95);
        n.putInt("GunCurrentAmmoCount",2);
        n.putBoolean("HasBulletInBarrel",true);
        var original=n.copy();
        var half=UUID.randomUUID();
        for(int round=0;round<2;round++) {
            MatchSupply.refill(stack,half);
            MatchSupply.tick(stack);
            int magazine=n.getInt("GunCurrentAmmoCount");
            boolean chamber=n.getBoolean("HasBulletInBarrel");
            h.assertTrue(chamber!=open && magazine==MatchSupply.capacity(stack),id+" chamber");
            h.assertTrue(magazine+(!open && chamber?1:0)==size && n.getInt("DummyAmmo")==95,id+" HUD");
            n.putInt("GunCurrentAmmoCount",magazine-1);
            MatchSupply.tick(stack);
            h.assertTrue(n.getInt("GunCurrentAmmoCount")==magazine-1,id+" spent round");
            n.putInt("DummyAmmo",94);
            MatchSupply.tick(stack);
            h.assertTrue(n.getInt("DummyAmmo")==94,id+" reload cost");
        }
        MatchSupply.restore(stack,null);
        h.assertTrue(original.equals(n),id+" original ammo restored");
    }
}
