package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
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
        assert restored.entries().containsAll(java.util.List.of(ct,t,both));
        var updated=new GunCatalog.Entry("ak12","",3400,45);
        assert restored.put(updated) && restored.entries().size()==3;
        assert !restored.entries().contains(ct) && restored.entries().contains(updated);
        assert catalog.entries().contains(ct);
        for(String kind:new String[]{"smg","shotgun","mg"}) assert GunCatalog.group(kind).equals("smgs");
        for(String kind:new String[]{"sniper","rifle","dmr"}) assert GunCatalog.group(kind).equals("rifles");
        assert GunCatalog.group("pistol").equals("pistols");
        archivedRifles();
        fittedRifles();
        rewardsAndBotPools();
        removeFromPools("ump45",true);
        removeFromPools("addon:ump45",false);
        removalAtCapacity();
        removeLastStarter();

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

    private static void fittedRifles() {
        var catalog=new GunCatalog();
        var build=new CompoundTag();
        build.putString("GunId","tacz:m4a1");
        var mag=new CompoundTag();
        mag.putString("AttachmentId","tacz:extended_mag_1");
        build.put("EXTENDED_MAG",mag);
        var entry=new GunCatalog.Entry("m4a1","CT",2900,90,300,build);
        assert catalog.put(entry);
        mag.remove("AttachmentId");
        entry.build().remove("EXTENDED_MAG");
        var saved=catalog.save(new CompoundTag());
        var loaded=GunCatalog.load(saved);
        saved.getList("guns",Tag.TAG_COMPOUND).getCompound(0).getCompound("build").remove("EXTENDED_MAG");
        assert loaded.entry("m4a1").equals(entry);
        assert entry.build().getCompound("EXTENDED_MAG").getString("AttachmentId").equals("tacz:extended_mag_1");
        int revision=loaded.botRevision();
        assert loaded.put(new GunCatalog.Entry("m4a1","CT",2900,90,300));
        assert loaded.botRevision()!=revision && loaded.entry("m4a1").build().isEmpty();
        var bare=loaded.save(new CompoundTag());
        assert !bare.getList("guns",Tag.TAG_COMPOUND).getCompound(0).contains("build");
        assert GunCatalog.load(bare).entry("m4a1").build().isEmpty();

        var ammo=new CompoundTag();
        ammo.putString("GunId","tacz:m4a1");
        ammo.putInt(MatchSupply.MAGAZINE,40);
        assert MatchSupply.supply(ammo).equals(new KitRules.Supply(40,120));
        ammo.putInt(MatchSupply.CONFIGURED_RESERVE,77);
        assert MatchSupply.supply(ammo).equals(new KitRules.Supply(40,77));
        ammo.putInt(MatchSupply.MAGAZINE,501);
        assert MatchSupply.supply(ammo)==null;
    }

    private static void archivedRifles() {
        // This suite runs with the packaged resources. Only archive tests see the old rifle data.
        assert GunCatalogTest.class.getResource(CompetitiveGuns.ROOT+"/gunpack.meta.json")==null;
        for(String id:new String[]{CompetitiveGuns.AK,CompetitiveGuns.M4,CompetitiveGuns.M4A4}) {
            assert CompetitiveGuns.isBuiltInRifle(id) && CompetitiveGuns.get(id)==null : id;
            assert KitRules.supply(id)==null : id;
            var legacy=new CompoundTag();
            legacy.putString("GunId",id);
            legacy.putInt("pixelstrike:mag",30);
            legacy.putInt(MatchSupply.CONFIGURED_RESERVE,90);
            assert MatchSupply.supply(legacy)==null : id;
        }
        for(String id:new String[]{"tacz:ak47","tacz:m4a1","addon:m4a4","pixelstrike:ak47_gold","pixelstrike:m4a1"})
            assert !CompetitiveGuns.isBuiltInRifle(id) : id;
        assert KitRules.supply("tacz:ak47").equals(new KitRules.Supply(30,90));
        assert KitRules.supply("tacz:m4a1").equals(new KitRules.Supply(30,120));

        // Old PS overrides and removals must never be transferred to a stock gun with a similar ID.
        var data=new GunCatalog();
        var original=new GunCatalog.Entry("ak47","T",2800,90,350);
        var custom=new GunCatalog.Entry(CompetitiveGuns.AK,"T",2500,60,175);
        assert data.put(original) && data.put(custom);
        data.select(T_PRIMARY,CompetitiveGuns.AK,true);
        data.starter(CT_PRIMARY,CompetitiveGuns.M4,true);
        assert data.remove(CompetitiveGuns.M4A4,true);
        var tag=data.save(new CompoundTag());
        tag.getList("guns",Tag.TAG_COMPOUND).getCompound(0).putString("key","tacz:ak47");
        tag.getCompound("botPools").getList(T_PRIMARY.name(),Tag.TAG_STRING).add(StringTag.valueOf("tacz:ak47"));
        tag.getCompound("starters").getList(CT_PRIMARY.name(),Tag.TAG_STRING).add(StringTag.valueOf("tacz:m4a1"));
        var saved=GunCatalog.load(GunCatalog.load(tag).save(new CompoundTag()));
        assert saved.entries().size()==2 && saved.entries().containsAll(java.util.List.of(original,custom));
        assert saved.pool(T_PRIMARY).equals(java.util.Set.of("ak47",CompetitiveGuns.AK));
        assert saved.starters(CT_PRIMARY).equals(java.util.Set.of("m4a1",CompetitiveGuns.M4));
        assert saved.removed(CompetitiveGuns.M4A4) && !saved.removed("m4a4");
        assert saved.reward("tacz:ak47")==350;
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
        assert loaded.starters(CT_PRIMARY).equals(java.util.Set.of("addon:ump45","m4a1",CompetitiveGuns.M4A4));
        assert loaded.starters(CT_PISTOL).isEmpty();
        assert loaded.reward("tacz:ump45")==0 && loaded.reward("addon:ump45")==16000;
        assert loaded.reward("other:ump45")==300 && loaded.reward("tacz:ai_awp")==100;
        assert loaded.reward("knife")==1500 && loaded.reward("he_grenade")==300;
        assert loaded.pool(T_PRIMARY).equals(java.util.Set.of("ak47","ump45"));
        assert loaded.pool(CT_PRIMARY).equals(java.util.Set.of("ump45","pixelstrike:m4a4"));
        assert loaded.pool(T_PISTOL).isEmpty() && loaded.pool(CT_PISTOL).contains("cz75");
        loaded.select(T_PRIMARY,"ump45",true);
        assert !loaded.isDirty();
        assert loaded.put(new GunCatalog.Entry("ump45","CT",1000,90,75));
        assert loaded.pool(T_PRIMARY).equals(java.util.Set.of("ak47"));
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
        loaded.select(T_PRIMARY,"ak47",false);
        assert loaded.pool(T_PRIMARY).isEmpty();
        loaded.resetStarter(CT_PRIMARY);
        assert loaded.starters(CT_PRIMARY).isEmpty() && loaded.starters(T_PISTOL).size()==1;
        tag.remove("starters");
        tag.remove("botPools");
        tag.remove("removedGuns");
        tag.getList("guns",net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0).remove("reward");
        var legacy=GunCatalog.load(tag);
        assert !legacy.removed("ump45") && legacy.reward("tacz:ump45")==600 && legacy.pool(T_PRIMARY).isEmpty();
    }

    private static void removeFromPools(String key,boolean preset) {
        var data=new GunCatalog();
        var gun=new GunCatalog.Entry(key,"",1200,90,75);
        var other=new GunCatalog.Entry(preset?"addon:ump45":"ump45","",1350,60,450);
        assert data.put(gun) && data.put(other);
        for(var pool:java.util.List.of(T_PRIMARY,CT_PRIMARY)) for(var entry:data.entries()) {
            data.select(pool,entry.key(),true);
            data.starter(pool,entry.key(),true);
        }
        data.automatic(CT_PRIMARY);
        data.resetStarter(CT_PRIMARY);
        data.setDirty(false);
        assert data.remove(key,preset) && data.isDirty();
        assert data.removed(key)==preset && !data.entries().contains(gun);
        assert data.reward(Shop.gunId(key))==Wallet.reward(Shop.gunId(key));
        var remaining=java.util.Set.of(other.key());
        assert data.pool(T_PRIMARY).equals(remaining) && data.starters(T_PRIMARY).equals(remaining);
        var saved=GunCatalog.load(data.save(new CompoundTag()));
        assert !saved.remove(key,preset) && !saved.isDirty();
        assert saved.removed(key)==preset && !saved.removed(other.key());
        assert saved.entries().size()==1 && saved.entries().contains(other);
        assert saved.pool(CT_PRIMARY).isEmpty() && saved.starters(CT_PRIMARY).isEmpty();
        assert saved.choices(CT_PRIMARY,false).equals(remaining) && saved.choices(CT_PRIMARY,true).equals(remaining);
        assert saved.put(gun) && !saved.removed(key);
        var restored=GunCatalog.load(saved.save(new CompoundTag()));
        assert restored.entries().contains(gun) && !restored.removed(key);
        assert restored.pool(T_PRIMARY).equals(remaining) && restored.starters(T_PRIMARY).equals(remaining);
    }

    private static void removalAtCapacity() {
        var data=new GunCatalog();
        assert !data.remove("kit",true) && !data.remove("addon:missing",false) && !data.isDirty();
        for(int i=0;i<GunCatalog.MAX_GUNS;i++)
            assert data.put(new GunCatalog.Entry("addon:gun"+i,"",500,20));
        String key=CompetitiveGuns.M4A4;
        assert data.remove(key,true);
        var tag=data.save(new CompoundTag());
        assert tag.getList("removedGuns",net.minecraft.nbt.Tag.TAG_STRING).getString(0).equals(key);
        var saved=GunCatalog.load(tag);
        var gun=new GunCatalog.Entry(key,"CT",2900,120);
        assert !saved.put(gun) && saved.removed(key) && !saved.isDirty();
        assert saved.restorePreset(key) && !saved.removed(key) && saved.isDirty();
        assert !saved.restorePreset(key) && saved.entries().size()==GunCatalog.MAX_GUNS;
        assert saved.remove(key,true);
        assert saved.remove("addon:gun0",false) && !saved.removed("addon:gun0");
        assert !saved.put(new GunCatalog.Entry(key,"CT",0,120)) && saved.removed(key);
        assert saved.put(gun) && !saved.removed(key) && saved.entries().size()==GunCatalog.MAX_GUNS;
    }

    private static void removeLastStarter() {
        var data=new GunCatalog();
        String key="glock_17";
        data.select(T_PISTOL,key,true);
        data.starter(T_PISTOL,key,true);
        data.automatic(T_PISTOL);
        data.resetStarter(T_PISTOL);
        assert data.remove(key,true);
        data.select(T_PISTOL,key,true);
        data.starter(T_PISTOL,key,true);
        assert data.choices(T_PISTOL,false).isEmpty() && data.choices(T_PISTOL,true).isEmpty();
        data.select(T_PISTOL,"deagle",true);
        data.starter(T_PISTOL,"deagle",true);
        assert data.pool(T_PISTOL).contains("deagle") && data.starters(T_PISTOL).contains("deagle");
        assert data.restorePreset(key);
        var saved=GunCatalog.load(data.save(new CompoundTag()));
        assert !saved.removed(key) && saved.entries().isEmpty();
    }
}
