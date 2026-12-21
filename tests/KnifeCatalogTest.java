package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;

public class KnifeCatalogTest {
    public static void main(String[] args) {
        var pool=new KnifeCatalog();
        var a=new KnifeCatalog.Entry("minecraft:stick","月影",17,"");
        var b=new KnifeCatalog.Entry("minecraft:stick","月影",18,"");
        var c=new KnifeCatalog.Entry("tacz:modern_kinetic_gun","",null,"pack:knife");
        assert pool.add(a) && pool.add(b) && pool.add(c);
        assert !pool.add(a) && pool.entries().size()==3 && pool.isDirty();
        assert a.key().length()==32 && !a.key().equals(b.key());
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
