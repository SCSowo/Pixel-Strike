package io.github.scsowo.pixelstrike.demo;

import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class GunBuildGameTest {
    private static ItemStack stack(String item,String key,String id) {
        var stack=new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(item)).orElseThrow());
        stack.getOrCreateTag().putString(key,id);
        return stack;
    }

    private static ItemStack gun() {
        return stack("tacz:modern_kinetic_gun","GunId","tacz:m4a1");
    }

    private static void reject(GameTestHelper h,ItemStack clean,CompoundTag invalid,String reason) {
        var before=clean.copy();
        h.assertFalse(GunBuild.apply(clean,invalid),reason);
        h.assertTrue(ItemStack.matches(before,clean),"partial application: "+reason);
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void sanitizedGunBuild(GameTestHelper h) throws ReflectiveOperationException {
        var fake=new ItemStack(Items.STICK);
        fake.getOrCreateTag().putString("GunId","tacz:m4a1");
        h.assertTrue(GunBuild.capture(fake)==null && GunBuild.capacity(fake)==0,"fake gun");
        reject(h,fake,new CompoundTag(),"non-gun template");
        if(!net.minecraftforge.fml.ModList.get().isLoaded("tacz")) {
            h.succeed();
            return;
        }

        var held=gun();
        var source=held.getTag();
        source.putInt("GunCurrentAmmoCount",3);
        source.putInt("DummyAmmo",999);
        source.putBoolean("HasBulletInBarrel",true);
        source.putString("pixelstrike:owner","player");
        source.putBoolean("pixelstrike:copy",true);
        source.put("ForgeCaps",new CompoundTag());
        h.assertTrue(new CompoundTag().equals(GunBuild.capture(held)) && GunBuild.capacity(held)==30,"plain M4A1");

        var scope=stack("tacz:attachment","AttachmentId","tacz:scope_elcan_4x");
        scope.getTag().putString("Skin","test:scope_forest");
        scope.getTag().putInt("ZoomNumber",1);
        scope.getTag().putString("owner","private");
        scope.getTag().put("BlockEntityTag",new CompoundTag());
        var mag=stack("tacz:attachment","AttachmentId","tacz:extended_mag_1");
        var install=Class.forName("com.tacz.guns.api.item.IGun").getMethod("installAttachment",ItemStack.class,ItemStack.class);
        install.invoke(held.getItem(),held,scope);
        install.invoke(held.getItem(),held,mag);
        source.putString("GunDisplayId","test:m4a1_forest");
        source.putInt("LaserColor",0xff66cc22);
        var before=held.copy();
        var build=GunBuild.capture(held);
        h.assertTrue(ItemStack.matches(before,held),"capture changed original stack");
        h.assertTrue(build!=null && build.getAllKeys().equals(Set.of("GunId","GunDisplayId","LaserColor","SCOPE","EXTENDED_MAG")),
                "missing attachment or leaked player data: "+build);
        h.assertTrue(build.getCompound("SCOPE").getAllKeys().equals(Set.of("AttachmentId","Skin","ZoomNumber")),
                "unexpected scope fields");
        var clean=gun();
        clean.getTag().putInt("GunCurrentAmmoCount",30);
        h.assertTrue(GunBuild.apply(clean,build) && GunBuild.capacity(clean)==40,"expanded M4A1");
        h.assertTrue(build.equals(GunBuild.capture(clean)) && clean.getTag().getInt("GunCurrentAmmoCount")==30
                && !clean.getTag().contains("DummyAmmo") && !clean.getTag().contains("pixelstrike:owner")
                && !clean.getTag().getCompound("AttachmentSCOPE").getCompound("tag").contains("owner"),"unsafe round trip");

        clean=gun();
        for(String part:new String[]{"tacz:missing","tacz:light_extended_mag_1","tacz:sight_552","test:"+"x".repeat(140)}) {
            var bad=build.copy();
            bad.getCompound("EXTENDED_MAG").putString("AttachmentId",part);
            reject(h,clean,bad,part);
        }
        var extra=build.copy();
        extra.getCompound("SCOPE").putInt("GunCurrentAmmoCount",9999);
        reject(h,clean,extra,"nested extra tag");
        var wrong=build.copy();
        wrong.putString("GunId","tacz:ak47");
        reject(h,clean,wrong,"different gun");
        var corrupt=build.copy();
        corrupt.getCompound("SCOPE").putString("Skin","invalid id");
        reject(h,clean,corrupt,"invalid skin");
        var variant=build.copy();
        variant.getCompound("SCOPE").putString("Variant","test:missing");
        reject(h,clean,variant,"unavailable variant");
        var oem=build.copy();
        oem.getCompound("SCOPE").putBoolean("VirtualOemAttachment",true);
        reject(h,clean,oem,"unapproved virtual factory part");
        var adapter=new CompoundTag();
        adapter.putString("SCOPE","tacz:riser_rail_mid");
        var adapted=build.copy();
        adapted.put("SlotAdapters",adapter);
        adapted.getCompound("SCOPE").putString("AttachmentId","tacz:sight_552");
        adapted.getCompound("SCOPE").remove("ZoomNumber");
        try {
            Class.forName("com.tacz.guns.util.SlotAdapterHelper");
            h.assertTrue(GunBuild.apply(clean,adapted) && adapted.equals(GunBuild.capture(clean)),"1.2 rail adapter");
            oem.getCompound("SCOPE").putString("AttachmentId","tacz:oem_sight_1");
            oem.getCompound("SCOPE").remove("ZoomNumber");
            var factory=gun();
            h.assertTrue(GunBuild.apply(factory,oem) && oem.equals(GunBuild.capture(factory)),"1.2 virtual sight");
        } catch(ClassNotFoundException olderTaCZ) {
            reject(h,clean,adapted,"adapter on 1.1.8");
        }
        source.getCompound("AttachmentEXTENDED_MAG").getCompound("tag").putString("AttachmentId","tacz:light_extended_mag_1");
        h.assertTrue(GunBuild.capture(held)==null,"forged attachment bypassed the pack allow-list");
        h.succeed();
    }
}
