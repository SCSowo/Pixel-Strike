package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;
import static io.github.scsowo.pixelstrike.demo.GunCatalog.Pool.*;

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
        var migrated=new GunCatalog.Entry("pixelstrike:m4a1_s","",1,9999);
        assert restored.entries().containsAll(java.util.List.of(ct,t,migrated));
        var updated=new GunCatalog.Entry("ak12","",3400,45);
        assert restored.put(updated) && restored.entries().size()==3;
        assert !restored.entries().contains(ct) && restored.entries().contains(updated);
        assert catalog.entries().contains(ct);
        for(String kind:new String[]{"smg","shotgun","mg"}) assert GunCatalog.group(kind).equals("smgs");
        for(String kind:new String[]{"sniper","rifle","dmr"}) assert GunCatalog.group(kind).equals("rifles");
        assert GunCatalog.group("pistol").equals("pistols");
        rewardsAndBotPools();

        var n=new CompoundTag();
        n.putString("GunId","tacz:m4a1");
        assert MatchSupply.supply(n).reserve()==120;
        n.putInt(MatchSupply.CONFIGURED_RESERVE,95);
        var ammo=MatchSupply.supply(n);
        assert ammo.size()==30 && ammo.reserve()==95;
        assert ammo.remaining(95,94)==94 && ammo.remaining(65,52)==52;
        assert ammo.remaining(35,5)==5 && ammo.remaining(5,4)==4;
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

    private static void rewardsAndBotPools() {
        var data=new GunCatalog();
        assert !data.put(new GunCatalog.Entry("ump45","",1200,90,-1));
        assert !data.put(new GunCatalog.Entry("ump45","",1200,90,16001));
        assert data.put(new GunCatalog.Entry("ump45","",1200,90,0));
        assert data.put(new GunCatalog.Entry("addon:ump45","CT",2400,90,16000));
        assert T_PRIMARY.accepts("T","smgs") && !T_PRIMARY.accepts("CT","smgs");
        assert CT_PRIMARY.accepts("","rifles") && !CT_PRIMARY.accepts("","gear");
        assert CT_PISTOL.accepts("CT","pistols") && !T_PISTOL.accepts("","rifles");
        data.select(T_PRIMARY,"ump45",true);
        data.select(T_PRIMARY,"ak47",true);
        data.select(T_PRIMARY,"he_grenade",true);
        data.select(CT_PRIMARY,"ump45",true);
        data.select(CT_PRIMARY,CompetitiveGuns.M4A4,true);
        data.select(CT_PISTOL,"cz75",true);
        data.starter(T_PISTOL,"glock_17",true);
        data.starter(CT_PRIMARY,"addon:ump45",true);
        data.starter(CT_PRIMARY,"m4a1",true);
        data.starter(CT_PRIMARY,CompetitiveGuns.M4A4,true);
        data.starter(T_PISTOL,"m1911",true);
        data.starter(T_PISTOL,"m1911",false);
        var tag=data.save(new CompoundTag());
        var loaded=GunCatalog.load(tag);
        assert !loaded.isDirty();
        assert loaded.starters(T_PISTOL).equals(java.util.Set.of("glock_17"));
        assert loaded.starters(CT_PRIMARY).equals(java.util.Set.of("addon:ump45","pixelstrike:m4a1_s","pixelstrike:m4a4"));
        assert loaded.starters(CT_PISTOL).isEmpty();
        assert loaded.reward("tacz:ump45")==0 && loaded.reward("addon:ump45")==16000;
        assert loaded.reward("other:ump45")==300 && loaded.reward("tacz:ai_awp")==100;
        assert loaded.reward("knife")==1500 && loaded.reward("he_grenade")==300;
        assert loaded.pool(T_PRIMARY).equals(java.util.Set.of("pixelstrike:ak47","ump45"));
        assert loaded.pool(CT_PRIMARY).equals(java.util.Set.of("ump45","pixelstrike:m4a4"));
        assert loaded.pool(T_PISTOL).isEmpty() && loaded.pool(CT_PISTOL).contains("cz75");
        loaded.select(T_PRIMARY,"ump45",true);
        assert !loaded.isDirty();
        assert loaded.put(new GunCatalog.Entry("ump45","CT",1000,90,75));
        assert loaded.pool(T_PRIMARY).equals(java.util.Set.of("pixelstrike:ak47"));
        assert loaded.pool(CT_PRIMARY).contains("ump45");
        loaded.automatic(CT_PRIMARY);
        var paused=GunCatalog.load(loaded.save(new CompoundTag()));
        assert paused.pool(CT_PRIMARY).isEmpty();
        assert paused.choices(CT_PRIMARY,false).contains("ump45");
        paused.mode(CT_PRIMARY,false,false);
        assert paused.pool(CT_PRIMARY).equals(java.util.Set.of("ump45","pixelstrike:m4a4"));
        paused.resetStarter(T_PISTOL);
        paused=GunCatalog.load(paused.save(new CompoundTag()));
        assert paused.starters(T_PISTOL).isEmpty();
        paused.mode(T_PISTOL,true,false);
        assert paused.starters(T_PISTOL).equals(loaded.starters(T_PISTOL));
        assert !paused.starters(T_PISTOL).isEmpty();
        assert loaded.pool(CT_PRIMARY).isEmpty() && loaded.pool(CT_PISTOL).contains("cz75");
        loaded.select(T_PRIMARY,"pixelstrike:ak47",false);
        assert loaded.pool(T_PRIMARY).isEmpty();
        loaded.resetStarter(CT_PRIMARY);
        assert loaded.starters(CT_PRIMARY).isEmpty() && loaded.starters(T_PISTOL).size()==1;
        tag.remove("starters");
        tag.remove("botPools");
        tag.getList("guns",net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0).remove("reward");
        var legacy=GunCatalog.load(tag);
        assert legacy.reward("tacz:ump45")==600 && legacy.pool(T_PRIMARY).isEmpty();
    }
}
