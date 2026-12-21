package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

public class KnifeCatalogTest {
    private static void tacticalVariants() {
        var pool=new KnifeCatalog();
        String item="lrtactical:melee";
        var dagger=new KnifeCatalog.Entry(item,"",null,"","lrtactical:dagger","");
        var karambit=new KnifeCatalog.Entry(item,"",null,"","lrtactical:karambit","");
        var skin=new KnifeCatalog.Entry(item,"",null,"","lrtactical:dagger","pack:ice");
        assert pool.add(dagger) && pool.add(karambit) && pool.add(skin);
        assert !pool.add(dagger);
        assert !pool.add(new KnifeCatalog.Entry(item,"",null,""));
        assert !pool.add(new KnifeCatalog.Entry(item,"",null,"","lrtactical:empty",""));
        assert !pool.add(new KnifeCatalog.Entry(item,"",null,"","bad id",""));
        assert !pool.add(new KnifeCatalog.Entry(item,"",null,"","pack:blade","bad id"));
        assert !pool.add(new KnifeCatalog.Entry("minecraft:stick","",null,"","pack:blade",""));

        var profile=new CompoundTag();
        pool.select(profile,false,dagger.key());
        pool.select(profile,true,skin.key());
        var data=pool.save(new CompoundTag());
        var broken=new CompoundTag();
        broken.putString("item",item);
        ((ListTag)data.get("knives")).add(broken);
        var saved=KnifeCatalog.load(data);
        assert saved.entries().size()==3;
        assert dagger.equals(saved.find(profile.getString(KnifeCatalog.profileKey(false))));
        assert skin.equals(saved.find(profile.getString(KnifeCatalog.profileKey(true))));
        assert karambit.equals(saved.find(karambit.key()));
    }

    public static void main(String[] args) {
        tacticalVariants();
        var pool=new KnifeCatalog();
        var a=new KnifeCatalog.Entry("minecraft:stick","月影",17,"");
        var b=new KnifeCatalog.Entry("minecraft:stick","月影",18,"");
        var c=new KnifeCatalog.Entry("tacz:modern_kinetic_gun","",null,"pack:knife");
        assert pool.add(a) && pool.add(b) && pool.add(c);
        assert !pool.add(a) && pool.entries().size()==3 && pool.isDirty();
        assert a.key().length()==32 && !a.key().equals(b.key());
        assert a.key().equals(java.util.UUID.nameUUIDFromBytes("minecraft:stick||17|月影"
                .getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString().replace("-",""));
        assert !a.key().equals(new KnifeCatalog.Entry(a.item(),"",a.model(),"").key());
        assert !c.key().equals(new KnifeCatalog.Entry(c.item(),"",null,"pack:knife2").key());
        assert !pool.add(new KnifeCatalog.Entry("minecraft:air","",null,""));
        assert !pool.add(new KnifeCatalog.Entry("bad id","",null,""));
        assert !pool.add(new KnifeCatalog.Entry("test:knife","",0,"bad id"));
        assert !pool.add(new KnifeCatalog.Entry("test:knife","x".repeat(129),null,""));

        var profile=new CompoundTag();
        pool.select(profile,false,a.key());
        pool.select(profile,true,b.key());
        pool.select(profile,false,"missing");
        var saved=KnifeCatalog.load(pool.save(new CompoundTag()));
        assert !saved.isDirty() && saved.find(c.key()).equals(c);
        assert saved.find(profile.getString(KnifeCatalog.profileKey(false))).equals(a);
        assert saved.find(profile.getString(KnifeCatalog.profileKey(true))).equals(b);
        assert saved.remove(b.key()) && !saved.remove(b.key()) && saved.isDirty();
        assert saved.find(profile.getString(KnifeCatalog.profileKey(true)))==null;
        assert saved.find(profile.getString(KnifeCatalog.profileKey(false))).equals(a);
        saved.select(profile,false,"reset");
        assert !profile.contains(KnifeCatalog.profileKey(false));
        assert pool.entries().size()==3;
        for(int i=3;i<KnifeCatalog.MAX_KNIVES;i++)
            assert pool.add(new KnifeCatalog.Entry("pack:blade","",i,""));
        assert !pool.add(new KnifeCatalog.Entry("pack:extra","",null,""));
        System.out.println("Knife catalog and independent side selections passed");
    }
}
