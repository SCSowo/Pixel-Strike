package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;

/** Room-local, private choices. No client-supplied stack or damage value is accepted. */
final class FfaLoadouts {
    record Kit(ItemStack template,FfaCalibration.Modes modes) {
        FfaCalibration stats() {return modes.selected();}
        String gun() {return template.getTag().getString("GunId");}
        ItemStack issue() {return Shop.issueFfa(template);}
    }
    private record Preview(String token,Kit kit) {}
    private final Map<UUID,Preview> previews=new HashMap<>();
    private final Map<UUID,Kit> selected=new HashMap<>();

    boolean equipped(UUID id) {return selected.containsKey(id);}
    void remove(UUID id) {previews.remove(id);selected.remove(id);}
    void clear() {previews.clear();selected.clear();}
    void retain(Set<UUID> seated) {
        previews.keySet().retainAll(seated);
        selected.keySet().retainAll(seated);
    }
    static Kit analyze(ServerLevel world,ItemStack held) {
        if(!RoundLoot.gun(held) || !held.hasTag() || MatchSupply.tracked(held)) return null;
        var clean=Shop.cleanGun(world,held.getTag().getString("GunId"));
        if(clean.isEmpty() || !held.is(clean.getItem())) return null;
        var build=GunBuild.capture(held);
        if(!GunBuild.apply(clean,build)) return null;
        // Shop templates start in the pack's first mode. Carry over only a selector
        // that TaCZ can resolve against this gun's allowed modes below.
        if(held.getTag().contains(FfaCalibration.FIRE_MODE)) {
            String mode=held.getTag().getString(FfaCalibration.FIRE_MODE);
            if(mode.isEmpty() || mode.length()>32) return null;
            clean.getTag().putString(FfaCalibration.FIRE_MODE,mode.toUpperCase(Locale.ROOT));
        }
        int size=GunBuild.capacity(clean);
        if(size<1) return null;
        clean.getOrCreateTag().putInt(MatchSupply.MAGAZINE,size);
        var modes=FfaCalibration.modes(clean);
        return modes.selected()==null?null:new Kit(clean,modes);
    }
    Map<UUID,Kit> snapshot(ServerLevel world,Set<UUID> roster) {
        var kits=new HashMap<UUID,Kit>();
        previews.clear();
        for(UUID id:roster) {
            Kit kit=selected.get(id);
            if(kit==null) continue;
            // An admin can remove a gun or reload its pack after the preview.
            var updated=analyze(world,kit.template);
            if(same(kit,updated)) kits.put(id,updated);
            else {
                selected.remove(id);
                var player=world.getServer().getPlayerList().getPlayer(id);
                if(player!=null) player.sendSystemMessage(net.minecraft.network.chat.Component.translatableWithFallback(
                        "pixelstrike.ffa.outdated","配装已失效，本局使用轮换武器"));
            }
        }
        return Map.copyOf(kits);
    }
    private static boolean same(Kit a,Kit b) {
        return a!=null && b!=null && ItemStack.isSameItemSameTags(a.template,b.template)
                && a.stats().sameProfile(b.stats());
    }
    CompoundTag request(ServerPlayer p,String action,String token) {
        UUID id=p.getUUID();
        var n=new CompoundTag();
        n.putString("token",token);
        var old=previews.get(id);
        if(!action.equals("preview") && (old==null || !token.equals(old.token))) return null;
        var held=p.getMainHandItem();
        var kit=analyze(p.serverLevel(),held);
        switch(action) {
            case "preview" -> {}
            case "equip" -> {
                if(same(old.kit,kit)) selected.put(id,kit);
                else n.putBoolean("changed",true);
            }
            case "clear" -> selected.remove(id);
            default -> {return null;}
        }
        previews.put(id,new Preview(token,kit));
        var current=selected.get(id);
        boolean equipped=same(current,kit);
        if(current!=null) {
            n.put("selected",current.template.save(new CompoundTag()));
            if(!equipped) {
                var stats=new CompoundTag();
                writeStats(stats,current);
                n.put("selectedStats",stats);
            }
        }
        n.putBoolean("equipped",equipped);
        if(kit==null) n.putBoolean("noGun",!RoundLoot.gun(held));
        else {
            n.put("gun",kit.template.save(new CompoundTag()));
            writeStats(n,kit);
        }
        return n;
    }
    private static void writeStats(CompoundTag n,Kit kit) {
        var stats=kit.stats();
        n.putInt("capacity",kit.template.getTag().getInt(MatchSupply.MAGAZINE));
        n.putInt("rpm",stats.rpm());
        n.putInt("pellets",stats.pellets());
        for(int d:new int[]{10,25,45}) {
            n.putFloat("raw"+d,stats.raw(d));
            n.putFloat("rawHead"+d,stats.rawHead(d));
            n.putFloat("body"+d,stats.body(d));
            n.putFloat("head"+d,stats.head(d));
        }
    }
}
