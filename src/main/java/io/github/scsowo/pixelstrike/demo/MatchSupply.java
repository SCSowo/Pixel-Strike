package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;

public final class MatchSupply {
    private static final String SESSION="pixelstrike:supply", SAVED="pixelstrike:original_ammo",
            LAST="pixelstrike:reserve",COUNT="GunCurrentAmmoCount",POOL="DummyAmmo",
            LIMIT="MaxDummyAmmo",EXTRA="HasBulletInBarrel";
    private static final String[] FIELDS={COUNT,POOL,LIMIT,EXTRA};
    static final String CONFIGURED_RESERVE="pixelstrike:reserve_limit", MAGAZINE="pixelstrike:mag";

    public static boolean tracked(ItemStack s) {
        return s.hasTag() && s.getTag().hasUUID(SESSION);
    }
    static KitRules.Supply supply(CompoundTag n) {
        String id=n.getString("GunId");
        if(CompetitiveGuns.isBuiltInRifle(id)) return null;
        var base=KitRules.supply(id);
        // The server stamps the resolved capacity on fitted templates. Keep the gun's
        // default reserve separate from the magazine, including for stock TaCZ IDs.
        int size=base!=null && !n.contains(MAGAZINE,net.minecraft.nbt.Tag.TAG_INT)?base.size():n.getInt(MAGAZINE);
        if(size<1 || size>500) return null;
        if(n.contains(CONFIGURED_RESERVE,net.minecraft.nbt.Tag.TAG_INT)) {
            int reserve=n.getInt(CONFIGURED_RESERVE);
            if(reserve>=0 && reserve<=GunCatalog.MAX_RESERVE) return new KitRules.Supply(size,reserve);
        }
        if(base==null) return new KitRules.Supply(size,size*3);
        return size==base.size()?base:new KitRules.Supply(size,base.reserve());
    }
    public static int capacity(ItemStack s) {
        if(!tracked(s)) return 0;
        var n=s.getTag();
        var info=supply(n);
        return info==null ? 0 : info.size()-(n.getBoolean(EXTRA)?1:0);
    }
    static void restore(ItemStack s,UUID half) {
        if(!tracked(s)) return;
        var n=s.getTag();
        if(n.getUUID(SESSION).equals(half)) return;
        var saved=n.getCompound(SAVED);
        for(String key:FIELDS) {
            if(saved.contains(key)) n.put(key,saved.get(key).copy());
            else n.remove(key);
        }
        n.remove(SAVED); n.remove(SESSION); n.remove(LAST);
    }
    static void refill(ItemStack s,UUID half) {
        if(!s.hasTag()) return;
        restore(s,half);
        var n=s.getTag();
        var info=supply(n);
        if(info==null || !RoundLoot.gun(s)) return;
        if(!tracked(s)) {
            var saved=new CompoundTag();
            for(String key:FIELDS) if(n.contains(key)) saved.put(key,n.get(key).copy());
            n.put(SAVED,saved);
            n.putUUID(SESSION,half);
        }
        fill(n,info,openBolt(n.getString("GunId")));
    }
    // TaCZ ignores the chamber for OPEN_BOLT in both its HUD and its firing logic.
    // Inspect the installed pack only on refill, never in the tick or render path.
    private static boolean openBolt(String id) {
        try {
            var index=Shop.gunIndex(ResourceLocation.tryParse(id)).orElse(null);
            if(index==null) return false;
            var data=index.getClass().getMethod("getGunData").invoke(index);
            var bolt=data.getClass().getMethod("getBolt").invoke(data);
            return bolt instanceof Enum<?> type && type.name().equals("OPEN_BOLT");
        } catch(ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }
    static void fill(CompoundTag n,KitRules.Supply info,boolean openBolt) {
        n.putBoolean(EXTRA,!openBolt);
        n.putInt(COUNT,openBolt?info.size():info.size()-1);
        n.putInt(POOL,info.reserve());
        n.putInt(LIMIT,info.reserve());
        n.putInt(LAST,info.reserve());
    }
    // Deathmatch keeps magazines and reload timing intact, but nobody runs out of reserve.
    static void deathmatch(ItemStack stack) {
        tick(stack);
        if(!tracked(stack)) return;
        var tag=stack.getTag();
        int reserve=tag.getInt(LIMIT);
        if(tag.getInt(POOL)<reserve) {
            tag.putInt(POOL,reserve);
            tag.putInt(LAST,reserve);
        }
    }

    // TaCZ debits the rounds actually transferred, including a partial reload.
    // Reject reserve increases until the next explicit round refill.
    static void tick(ItemStack s) {
        if(!tracked(s)) return;
        var n=s.getTag();
        var info=supply(n);
        if(info==null) return;
        int before=n.getInt(LAST),after=n.getInt(POOL);
        if(after!=before) {
            int left=info.remaining(before,after);
            n.putInt(LAST,left);
            n.putInt(POOL,left);
        }
        if(n.getInt(COUNT)>capacity(s)) n.putInt(COUNT,capacity(s));
    }
}
