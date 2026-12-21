package io.github.scsowo.pixelstrike.demo;

import net.minecraft.gametest.framework.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class KnifeLoadoutGameTest {
    @GameTest(template="rollback",timeoutTicks=60)
    public static void designAndIssuance(GameTestHelper h) {
        var source=new ItemStack(Items.STICK,16);
        source.setHoverName(Component.literal("Test blade"));
        var n=source.getOrCreateTag();
        n.putInt("CustomModelData",1234);
        n.putString("private","not a skin");
        n.putString("MeleeWeaponId","pack:foreign");
        n.putString("DisplayId","pack:foreign");
        n.put("BlockEntityTag",new CompoundTag());
        n.put("Enchantments",new ListTag());
        var copy=KnifeLoadout.make(KnifeLoadout.design(source));
        h.assertTrue(copy.is(Items.STICK) && copy.getCount()==1 && RoundLoot.matchKnife(copy),"knife copy");
        h.assertTrue(copy.getHoverName().getString().equals("Test blade")
                && copy.getTag().getInt("CustomModelData")==1234,"custom model");
        h.assertTrue(!copy.getTag().contains("MeleeWeaponId") && !copy.getTag().contains("DisplayId")
                && !copy.getTag().contains("private") && !copy.getTag().contains("BlockEntityTag")
                && !copy.getTag().contains("Enchantments"),"item data leaked");
        h.assertTrue(source.getCount()==16 && !RoundLoot.matchKnife(source),"original modified");
        h.assertTrue(KnifeLoadout.design(ItemStack.EMPTY)==null
                && KnifeLoadout.design(new ItemStack(PixelStrikeItems.C4.get()))==null
                && KnifeLoadout.design(new ItemStack(Items.SHEARS))==null,"reserved gear");
        for(var k:UtilityItem.Kind.values()) h.assertTrue(KnifeLoadout.design(k.stack())==null,"utility");
        var sword=KnifeLoadout.make(KnifeLoadout.design(new ItemStack(Items.DIAMOND_SWORD)));
        h.assertTrue(RoundLoot.matchKnife(sword) && !RoundLoot.gun(sword),"sword");
        var tagged=new ItemStack(Items.FLINT);
        tagged.getOrCreateTag().putBoolean("pixelstrike:knife",true);
        tagged.getTag().putString("GunId","pack:knife");
        var opted=KnifeLoadout.make(KnifeLoadout.design(tagged));
        h.assertTrue(opted.getTag().getString("GunId").equals("pack:knife") && !RoundLoot.gun(opted),"pack");
        BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("lrtactical:melee")).ifPresent(item->{
            var lr=new ItemStack(item);
            lr.getOrCreateTag().putString("MeleeWeaponId","lrtactical:dagger");
            lr.getOrCreateTag().putString("DisplayId","lrtactical:karambit");
            lr.getOrCreateTag().putString("private","owner");
            var rebuilt=KnifeLoadout.make(KnifeLoadout.design(lr));
            h.assertTrue(rebuilt.is(item) && RoundLoot.matchKnife(rebuilt)
                    && rebuilt.getTag().getString("MeleeWeaponId").equals("lrtactical:dagger")
                    && rebuilt.getTag().getString("DisplayId").equals("lrtactical:karambit")
                    && !rebuilt.getTag().contains("private"),"LR Tactical knife identity");
        });
        h.assertTrue(KnifeLoadout.make(new KnifeCatalog.Entry("missing:knife","",null,"")).isEmpty(),"missing pack");
        h.succeed();
    }
}
