package io.github.scsowo.pixelstrike.demo;

import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class MatchSupplyGameTest {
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
