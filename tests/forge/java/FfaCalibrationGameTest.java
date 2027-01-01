package io.github.scsowo.pixelstrike.demo;

import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class FfaCalibrationGameTest {
    @GameTest(template="rollback",timeoutTicks=60)
    public static void ffaShotProfiles(GameTestHelper h) throws ReflectiveOperationException {
        var fake=new ItemStack(Items.STICK);
        fake.getOrCreateTag().putString("GunId","tacz:ak47");
        h.assertTrue(FfaCalibration.analyze(ItemStack.EMPTY)==null && FfaCalibration.analyze(fake)==null,
                "Accepted a non-gun");
        if(ModList.get().isLoaded("tacz")) {
            var base=gun("ak47",false);
            var original=base.copy();
            var rifle=FfaCalibration.analyze(base);
            h.assertTrue(rifle!=null && rifle.type().equals("rifle") && rifle.pellets()==1 && rifle.rpm()==600,
                    "Default rifle with a reload script was not resolved");
            h.assertTrue(ItemStack.matches(base,original),"Preview mutated the gun");
            h.assertTrue(rifle.raw(10)>rifle.raw(30) && rifle.raw(30)>rifle.raw(60) && rifle.raw(60)>0,
                    "TaCZ damage cutoffs are exclusive");
            var fitted=gun("ak47",true);
            var copy=fitted.copy();
            var silenced=FfaCalibration.analyze(fitted);
            h.assertTrue(silenced!=null && silenced.rpm()<rifle.rpm() && silenced.raw(35)==rifle.raw(10),
                    "Attachment RPM and first range cutoff were not applied");
            // Phantom S1 changes RPM by -5% or -10% depending on the TaCZ version.
            for(int distance:new int[]{10,25,45})
                h.assertTrue(Math.ceil(100/silenced.body(distance))==Math.ceil(100/rifle.body(distance)),
                        "Small attachment rate change crossed a hit-count threshold");
            h.assertTrue(ItemStack.matches(fitted,copy) && FfaCalibration.analyze(base).rpm()==rifle.rpm(),
                    "Attachment preview leaked into the base profile");
            var shotgun=FfaCalibration.analyze(gun("m870",false));
            h.assertTrue(shotgun!=null && shotgun.pellets()==9 && Math.abs(shotgun.raw(10)-4*rifle.raw(10))<.01,
                    "TaCZ shotgun damage is already a whole-shot total");
            h.assertTrue(FfaCalibration.analyze(gun("rpg7",false))==null,"Accepted explosive projectiles");
        }
        h.succeed();
    }

    private static ItemStack gun(String key,boolean silencer) throws ReflectiveOperationException {
        var id=ResourceLocation.tryParse("tacz:"+key);
        var index=Shop.gunIndex(id).orElseThrow();
        var data=index.getClass().getMethod("getGunData").invoke(index);
        var modes=(java.util.List<?>)data.getClass().getMethod("getFireModeSet").invoke(data);
        var builder=Class.forName("com.tacz.guns.api.item.builder.GunItemBuilder");
        var instance=builder.getMethod("create").invoke(null);
        builder.getMethod("setId",ResourceLocation.class).invoke(instance,id);
        builder.getMethod("setFireMode",Class.forName("com.tacz.guns.api.item.gun.FireMode")).invoke(instance,modes.get(0));
        if(silencer) {
            var slot=Class.forName("com.tacz.guns.api.item.attachment.AttachmentType");
            builder.getMethod("putAttachment",slot,ResourceLocation.class).invoke(instance,slot.getField("MUZZLE").get(null),
                    ResourceLocation.tryParse("tacz:muzzle_silencer_phantom_s1"));
        }
        return (ItemStack)builder.getMethod("build").invoke(instance);
    }
}
