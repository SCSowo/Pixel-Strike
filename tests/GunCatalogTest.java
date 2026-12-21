package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;

public class GunCatalogTest {
    public static void main(String[] args) {
        var catalog=new GunCatalog();
        var ct=new GunCatalog.Entry("ak12","CT",2750,95);
        var t=new GunCatalog.Entry("modpack:rifles/deluxe_carbine_black","T",16000,0);
        var both=new GunCatalog.Entry("m4a1","",1,9999);
        assert catalog.put(ct) && catalog.put(t) && catalog.put(both);
        assert catalog.isDirty();
        for(String s:new String[]{"","tacz:ak12","BAD","bad id",":test","foo:","vest","all","kit","he_grenade","x".repeat(129)})
            assert !catalog.put(new GunCatalog.Entry(s,"",500,20)):s;
        assert !catalog.put(new GunCatalog.Entry("ak12","B",2500,90));
        assert !catalog.put(new GunCatalog.Entry("ak12","",0,80));
        assert !catalog.put(new GunCatalog.Entry("ak12","",16001,80));
        assert !catalog.put(new GunCatalog.Entry("ak12","T",2500,-1));
        assert !catalog.put(new GunCatalog.Entry("ak12","T",2500,10000));
        var tag=catalog.save(new CompoundTag());
        var restored=GunCatalog.load(tag);
        assert !restored.isDirty() && restored.entries().size()==3;
        assert restored.entries().containsAll(java.util.List.of(ct,t,both));
        var updated=new GunCatalog.Entry("ak12","",3400,45);
        assert restored.put(updated) && restored.entries().size()==3;
        assert !restored.entries().contains(ct) && restored.entries().contains(updated);
        assert catalog.entries().contains(ct);
        for(String kind:new String[]{"smg","shotgun","mg"}) assert GunCatalog.group(kind).equals("smgs");
        for(String kind:new String[]{"sniper","rifle","dmr"}) assert GunCatalog.group(kind).equals("rifles");
        assert GunCatalog.group("pistol").equals("pistols");

        var n=new CompoundTag();
        n.putString("GunId","tacz:m4a1");
        assert MatchSupply.supply(n).reserve()==120;
        n.putInt(MatchSupply.CONFIGURED_RESERVE,95);
        var ammo=MatchSupply.supply(n);
        assert ammo.size()==30 && ammo.reserve()==95;
        assert ammo.remaining(95,94)==65 && ammo.remaining(65,52)==35;
        assert ammo.remaining(35,5)==5 && ammo.remaining(5,4)==0;
        n.putString("GunId","pack:extra");
        assert MatchSupply.supply(n)==null;
        n.putInt("pixelstrike:mag",25);
        assert MatchSupply.supply(n).size()==25 && MatchSupply.supply(n).reserve()==95;
        n.putInt(MatchSupply.CONFIGURED_RESERVE,0);
        assert MatchSupply.supply(n).reserve()==0;
        n.remove(MatchSupply.CONFIGURED_RESERVE);
        assert MatchSupply.supply(n).reserve()==75;
        for(int size:new int[]{1,5,20,25,30,75}) {
            var load=new KitRules.Supply(size,95);
            for(boolean openBolt:new boolean[]{false,true,false}) {
                MatchSupply.fill(n,load,openBolt);
                int mag=n.getInt("GunCurrentAmmoCount");
                boolean chamber=n.getBoolean("HasBulletInBarrel");
                assert chamber!=openBolt;
                assert mag+(!openBolt && chamber?1:0)==size;
                assert n.getInt("DummyAmmo")==95 && n.getInt("MaxDummyAmmo")==95;
            }
        }
        System.out.println("Gun catalog and reserve tests passed");
    }
}
