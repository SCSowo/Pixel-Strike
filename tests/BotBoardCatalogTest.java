package io.github.scsowo.pixelstrike.demo;

import java.util.List;
import net.minecraft.nbt.CompoundTag;

import static io.github.scsowo.pixelstrike.demo.GunCatalog.Pool.*;

public final class BotBoardCatalogTest {
    private static GunCatalog reopen(GunCatalog catalog) {
        var saved=GunCatalog.load(catalog.save(new CompoundTag()));
        assert !saved.isDirty();
        return saved;
    }
    private static void toggle() {
        var data=new GunCatalog();
        assert data.botAll() && data.botAllowed(true,"ump45") && !data.botSelected(true,"ump45");
        data.botAll(false);
        assert data.isDirty() && !data.botAllowed(true,"ump45") && !data.botAllowed(false,"m1911");
        data.botSelect(CT_PRIMARY,"ump45",true);
        data.botSelect(T_PISTOL,"m1911",true);
        data.starter(CT_PISTOL,"m1911",true);
        data=reopen(data);
        assert !data.botAll() && !data.botAllowed(false,"m1911") && !data.botAllowed(true,"ump45");
        assert data.botAllowed(false,"ump45") && data.botAllowed(true,"m1911");
        int revision=data.botRevision();
        data.botSelect(T_PISTOL,"m1911",true);
        data.botSelect(T_PRIMARY,"ump45",false);
        assert !data.isDirty() && data.botRevision()==revision;
        data.botAll(true);
        assert data.botRevision()!=revision;
        data=reopen(data);
        assert data.botAll() && data.botAllowed(true,"ump45") && data.botAllowed(false,"m1911");
        data.botSelect(T_PISTOL,"m1911",false);
        data.botSelect(T_PRIMARY,"ump45",true);
        data.botAll(true);
        assert !data.isDirty() && data.botSelected(true,"m1911") && !data.botSelected(true,"ump45");
        data.botAll(false);
        assert data.botAllowed(true,"m1911") && data.botAllowed(false,"ump45");
        assert !data.botAllowed(true,"ump45") && !data.botAllowed(false,"m1911");
        data.botSelect(T_PISTOL,"m1911",false);
        data.botSelect(CT_PRIMARY,"ump45",false);
        data=reopen(data);
        data.migrateBotTeam(pool->{throw new AssertionError(pool);});
        assert !data.botAll() && !data.botAllowed(true,"m1911") && !data.botAllowed(false,"ump45");
        assert data.starters(CT_PISTOL).contains("m1911");
    }
    private static void catalogEdits() {
        var data=new GunCatalog();
        String key="addon:"+"a".repeat(GunCatalog.MAX_KEY-6);
        data.botAll(false);
        for(var pool:List.of(T_PRIMARY,CT_PRIMARY)) data.botSelect(pool,key,true);
        assert data.botSelected(true,key) && data.botSelected(false,key);
        data.botAll(true);
        assert data.put(new GunCatalog.Entry(key,"CT",1800,90));
        assert data.put(new GunCatalog.Entry("addon:new","",2400,90));
        assert data.botAllowed(true,"addon:new");
        data=reopen(data);
        data.botAll(false);
        data.botSelect(T_PRIMARY,key,true);
        assert !data.botSelected(true,key) && data.botSelected(false,key);
        assert !data.botAllowed(true,"addon:new");
        // Updated gun packs can reclassify a gun. Removing it must also clear its old bucket.
        data.botSelect(CT_PISTOL,key,false);
        assert !data.botSelected(false,key);
        data.botSelect(CT_PISTOL,key,true);
        data.botAll(true);
        assert data.remove(key,false);
        data=reopen(data);
        assert !data.botSelected(false,key);
    }
    private static void migration() {
        var old=new GunCatalog();
        old.select(T_PRIMARY,"ump45",true);
        old.select(T_PISTOL,"glock_17",true);
        old.automatic(T_PISTOL);
        var tag=old.save(new CompoundTag());
        tag.remove("botAll");
        var data=GunCatalog.load(tag);
        assert !data.botAll() && data.botSelected(true,"ump45") && data.botSelected(true,"glock_17");
        data=reopen(data);
        data.migrateBotTeam(pool->{
            assert pool==CT_PRIMARY || pool==CT_PISTOL;
            return List.of(pool==CT_PRIMARY?"aug":"m1911");
        });
        assert data.botAllowed(false,"aug") && data.botAllowed(false,"m1911") && !data.botAllowed(true,"aug");
        data=reopen(data);
        data.migrateBotTeam(pool->{throw new AssertionError(pool);});
        assert data.botSelected(false,"aug") && data.botSelected(false,"m1911");
        old.automatic(T_PRIMARY);
        tag=old.save(new CompoundTag());
        tag.remove("botAll");
        var paused=GunCatalog.load(tag);
        assert paused.botAll();
        paused.botAll(false);
        assert paused.botSelected(true,"ump45") && paused.botSelected(true,"glock_17");
        assert GunCatalog.load(new CompoundTag()).botAll();
    }
    public static void main(String[] args) {
        toggle();
        catalogEdits();
        migration();
    }
}
