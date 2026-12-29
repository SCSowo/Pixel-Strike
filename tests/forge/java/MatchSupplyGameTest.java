package io.github.scsowo.pixelstrike.demo;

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
    @GameTest(template="rollback",timeoutTicks=40)
    public static void soloLoan(GameTestHelper h) {
        var p=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(),"Loan"));
        var original=new ItemStack(Items.STICK);
        original.getOrCreateTag().putString("GunId","tacz:m4a1");
        original.getOrCreateTag().putInt("GunCurrentAmmoCount",7);
        p.getInventory().setItem(4,original.copy());
        RoundLoot.loanRifle(p,4,new ItemStack(Items.BOW));
        h.assertTrue(p.getInventory().getItem(4).is(Items.BOW),"missing loan");
        p.getInventory().removeItemNoUpdate(4);
        RoundLoot.unlock(p);
        h.assertTrue(ItemStack.matches(original,p.getInventory().getItem(4)),"original data lost");
        p.getInventory().removeItemNoUpdate(4);
        RoundLoot.unlock(p);
        h.assertTrue(p.getInventory().isEmpty(),"loan returned twice");
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void competitiveCatalog(GameTestHelper h) throws ReflectiveOperationException {
        h.assertTrue(!RoundDemo.running(),"cannot isolate shop during a match");
        var level=h.getLevel();
        boolean installed=net.minecraftforge.fml.ModList.get().isLoaded("tacz");
        try {
            Shop.beginHalf(level,java.util.Set.of());
            for(String id:new String[]{"tacz:ak47","tacz:m4a1",CompetitiveGuns.AK,CompetitiveGuns.M4,CompetitiveGuns.M4A4}) {
                var tag=new CompoundTag();
                Shop.putIcon(tag,"",id,null);
                var stack=ItemStack.of(tag.getCompound("icon"));
                var rifle=CompetitiveGuns.get(id);
                h.assertTrue(stack.isEmpty()==(!installed || rifle==null),id+" catalog availability");
                if(stack.isEmpty()) continue;
                h.assertTrue(id.equals(stack.getTag().getString("GunId")),id+" unexpected replacement");
                h.assertTrue(Shop.weaponValue(stack)==rifle.rules().price(),id+" market price");
                MatchSupply.refill(stack,UUID.randomUUID());
                var n=stack.getTag();
                if(id.equals(CompetitiveGuns.M4)) {
                    var stock=n.getCompound("AttachmentSTOCK").getCompound("tag");
                    h.assertTrue("pixelstrike:m4a1_s_stock".equals(stock.getString("AttachmentId")),id+" stock");
                    var muzzle=n.getCompound("AttachmentMUZZLE").getCompound("tag");
                    h.assertTrue("pixelstrike:m4a1_s_suppressor".equals(muzzle.getString("AttachmentId")),id+" muzzle");
                } else h.assertTrue(!n.contains("AttachmentSTOCK") && !n.contains("AttachmentMUZZLE"),id+" unexpected attachments");
                h.assertTrue(n.getInt("GunCurrentAmmoCount")+1==rifle.supply().size()
                        && n.getBoolean("HasBulletInBarrel") && n.getInt("DummyAmmo")==rifle.supply().reserve(),id+" ammo");
                // A visible built-in muzzle alone is insufficient. Check TaCZ's effective sound flag.
                var index=Shop.gunIndex(ResourceLocation.tryParse(id)).orElseThrow();
                var data=index.getClass().getMethod("getGunData").invoke(index);
                h.assertTrue((float)data.getClass().getMethod("getPutAwayTime").invoke(data)==0,id+" holster delay");
                h.assertTrue((float)data.getClass().getMethod("getDrawTime").invoke(data)==.9f,id+" draw time");
                if(id.equals(CompetitiveGuns.AK)) {
                    var bullet=data.getClass().getMethod("getBulletData").invoke(data);
                    var extra=bullet.getClass().getMethod("getExtraDamage").invoke(bullet);
                    h.assertTrue((float)extra.getClass().getMethod("getHeadShotMultiplier").invoke(extra)==6f,id+" 600% headshot");
                }
                var type=Class.forName("com.tacz.guns.resource.modifier.AttachmentCacheProperty");
                var cache=type.getConstructor().newInstance();
                type.getMethod("eval",ItemStack.class,data.getClass()).invoke(cache,stack,data);
                var silence=(it.unimi.dsi.fastutil.Pair<?,?>)type.getMethod("getCache",String.class).invoke(cache,"silence");
                h.assertTrue(Boolean.valueOf(id.equals(CompetitiveGuns.M4)).equals(silence.right()),id+" suppressor");
                if(id.equals(CompetitiveGuns.M4) || id.equals(CompetitiveGuns.M4A4)) {
                    var weightKey=Class.forName("com.tacz.guns.resource.modifier.custom.WeightModifier").getField("ID").get(null);
                    float weight=(Float)type.getMethod("getCache",String.class).invoke(cache,weightKey);
                    h.assertTrue(Math.abs(weight-3.25f)<.001f,id+" equipped weight "+weight);
                }
            }
        } finally {
            Shop.clear(level);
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
            for(String id:new String[]{"tacz:aug",CompetitiveGuns.AK,"tacz:m4a1",CompetitiveGuns.M4,"tacz:ak47",CompetitiveGuns.M4A4}) {
                var stack=new ItemStack(gun);
                stack.getOrCreateTag().putString("GunId",id);
                shooter.getInventory().setItem(0,stack);
                aim.invoke(shooter,true);
                h.assertTrue(aiming.getBoolean(state)==id.startsWith("tacz:"),id+" server aim");
            }
            aim.invoke(shooter,false);
            h.assertTrue(!aiming.getBoolean(state),"aim release");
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
            check(h,item.get(),"pixelstrike:ak47",30,false);
            check(h,item.get(),"pixelstrike:m4a1_s",20,false);
            check(h,item.get(),"pixelstrike:m4a4",30,false);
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
