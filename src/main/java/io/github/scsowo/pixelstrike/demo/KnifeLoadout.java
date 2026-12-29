package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class KnifeLoadout {
    private KnifeLoadout() {}

    static KnifeCatalog.Entry design(ItemStack stack) {
        if(!RoundLoot.knifeCandidate(stack)) return null;
        var n=stack.getTag();
        String id=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String name=stack.hasCustomHoverName()?stack.getHoverName().getString():"";
        Integer model=n!=null && n.contains("CustomModelData",Tag.TAG_INT)?n.getInt("CustomModelData"):null;
        String gun=n!=null && RoundLoot.matchKnife(stack)?n.getString("GunId"):"";
        // LR Tactical shares one item across weapons and resolves skins independently.
        boolean lr=KnifeCatalog.LR_MELEE.equals(id) && n!=null;
        var entry=new KnifeCatalog.Entry(id,name,model,gun,
                lr?n.getString("MeleeWeaponId"):"",lr?n.getString("DisplayId"):"");
        return entry.valid()?entry:null;
    }

    // Resolve against the currently installed packs. Never issue a raw copy of an OP's stack.
    static ItemStack make(KnifeCatalog.Entry entry) {
        if(entry==null || !entry.valid()) return ItemStack.EMPTY;
        var item=BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(entry.item()));
        if(item.isEmpty()) return ItemStack.EMPTY;
        var stack=new ItemStack(item.get());
        if(!entry.gun().isEmpty()) {
            stack.getOrCreateTag().putString("GunId",entry.gun());
            stack.getOrCreateTag().putBoolean("pixelstrike:knife",true);
        }
        if(!RoundLoot.knifeCandidate(stack)) return ItemStack.EMPTY;
        if(!entry.melee().isEmpty()) stack.getOrCreateTag().putString("MeleeWeaponId",entry.melee());
        if(!entry.display().isEmpty()) stack.getOrCreateTag().putString("DisplayId",entry.display());
        if(entry.model()!=null) stack.getOrCreateTag().putInt("CustomModelData",entry.model());
        if(!entry.name().isEmpty()) stack.setHoverName(Component.literal(entry.name()));
        stack.getOrCreateTag().putBoolean("pixelstrike:knife",true);
        return stack;
    }

    static boolean issued(ItemStack stack) {
        return Shop.issued(stack) && stack.getTag().getBoolean("pixelstrike:knife");
    }

    static CompoundTag icon(ItemStack stack) {
        if(!issued(stack)) return null;
        var clean=make(design(stack));
        return clean.isEmpty()?null:clean.save(new CompoundTag());
    }

    static ItemStack selected(ServerPlayer p) {
        String key=MatchArchive.profile(p).getString(KnifeCatalog.profileKey(!RoundDemo.attacker(p)));
        return key.isEmpty()?ItemStack.EMPTY:make(KnifeCatalog.get(p.serverLevel()).find(key));
    }

    private static CompoundTag card(String key,ItemStack stack) {
        var n=new CompoundTag();
        n.putString("key",key);
        n.putInt("slot",-1);
        n.put("stack",stack.save(new CompoundTag()));
        return n;
    }

    static boolean equip(ServerPlayer p,int side,String key) {
        var catalog=KnifeCatalog.get(p.serverLevel());
        if(!key.equals("reset") && make(catalog.find(key)).isEmpty()) return false;
        catalog.select(MatchArchive.profile(p),side==1,key);
        return true;
    }

    static void stock(ServerPlayer p,CompoundTag tag) {
        var choices=new ListTag();
        choices.add(card("reset",RoundLoot.startingKnife()));
        for(var entry:KnifeCatalog.get(p.serverLevel()).entries()) {
            var stack=make(entry);
            if(!stack.isEmpty()) choices.add(card(entry.key(),stack));
        }
        tag.put("knives",choices);
        for(boolean ct:new boolean[]{false,true})
            tag.putString(ct?"knifeCT":"knifeT",MatchArchive.profile(p).getString(KnifeCatalog.profileKey(ct)));
    }

    public static void request(ServerPlayer p,String action,int side,String key) {
        if(p.isRemoved() || RoundDemo.running() || (side!=0 && side!=1)) return;
        boolean admin=p.hasPermissions(2);
        var catalog=KnifeCatalog.get(p.serverLevel());
        var profile=MatchArchive.profile(p);
        var hand=admin && !Shop.issued(p.getMainHandItem())?design(p.getMainHandItem()):null;
        var standard=RoundLoot.startingKnife();
        boolean canAdd=hand!=null && !hand.equals(design(standard)) && catalog.find(hand.key())==null
                && catalog.entries().size()<KnifeCatalog.MAX_KNIVES;
        String focus="";
        switch(action) {
            case "knives" -> {
                if(!key.isEmpty() && equip(p,side,key)) focus=key;
            }
            case "knifeAdd" -> {
                if(!admin) return;
                if(canAdd && hand.key().equals(key)) {
                    catalog.add(hand);
                    focus=key;
                }
            }
            case "knifeRemove" -> {
                if(!admin) return;
                catalog.remove(key);
            }
            default -> { return; }
        }

        var n=new CompoundTag();
        n.putString("msg","loadout");
        n.putInt("code",side*30);
        n.putString("group","knives");
        n.putBoolean("knifeTab",true);
        var items=new ListTag();
        var selected=card("reset",standard);
        items.add(selected);
        String saved=profile.getString(KnifeCatalog.profileKey(side==1));
        for(var entry:catalog.entries()) {
            var stack=make(entry);
            if(stack.isEmpty()) continue;
            var row=card(entry.key(),stack);
            items.add(row);
            if(entry.key().equals(saved)) selected=row;
        }
        n.put("items",items);
        n.putString("chosen",selected.getString("key"));
        n.putString("focus",focus.isEmpty()?n.getString("chosen"):focus);
        if(admin) {
            n.putBoolean("editKnives",true);
            if(hand!=null) {
                n.put("heldKnife",card(hand.key(),make(hand)));
                n.putBoolean("canAdd",canAdd && catalog.find(hand.key())==null);
            }
        }
        ArenaPackets.send(p,new ArenaPackets.Menu(n));
    }
}
