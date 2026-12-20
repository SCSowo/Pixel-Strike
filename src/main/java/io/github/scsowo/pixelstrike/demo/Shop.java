package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraftforge.fml.ModList;
import java.util.*;

public final class Shop {
    private static final String MARK="pixelstrike:purchase";
    private static UUID half;
    private static final Map<UUID,KitRules.Armor> armor=new HashMap<>();
    static void restoreSupply(ItemStack s) { MatchSupply.restore(s,half); }
    private static final String RECEIPT="pixelstrike:receipt";
    static void nextRound() {accounts.values().forEach(w->w.purchases.clear());}
    static void used(ItemStack stack) {
        if(stack.hasTag() && stack.getTag().hasUUID(RECEIPT)) stack.getTag().remove(RECEIPT);
    }
    static void died(ServerPlayer p) {
        armor.remove(p.getUUID());
        var w=accounts.get(p.getUUID());
        if(w!=null) w.purchases.clear();
    }
    static void prepare(ServerPlayer p) {
        var inv=p.getInventory();
        boolean pistol=false;
        for(int i=0;i<inv.getContainerSize();i++) {
            var s=inv.getItem(i);
            used(s);
            MatchSupply.refill(s,half);
            if(RoundLoot.gun(s) && sidearm(s)) pistol=true;
        }
        if(!pistol && inv.getFreeSlot()>=0) {
            String key=RoundDemo.attacker(p)?"glock_17":"m1911";
            for(var product:products) if(product.key.equals(key)) {
                give(p,product,inv.getFreeSlot());
                break;
            }
        }
        if(inv.items.stream().noneMatch(RoundLoot::blade) && inv.getFreeSlot()>=0) {
            var knife=new ItemStack(Items.IRON_SWORD);
            knife.getOrCreateTag().putUUID(MARK,half);
            inv.setItem(inv.getFreeSlot(),knife);
        }
        RoundLoot.arrange(p);
        p.inventoryMenu.broadcastChanges();
    }
    private static void give(ServerPlayer p,Product product,int slot) {
        var item=product.item.copy();
        item.getOrCreateTag().putUUID(MARK,half);
        MatchSupply.refill(item,half);
        p.getInventory().setItem(slot,item);
    }
    private static boolean protection(Product product) {
        return product.key.equals("vest") || product.key.equals("full");
    }
    private static int price(ServerPlayer p,Product product) {
        if(!protection(product)) return product.price;
        return armor.computeIfAbsent(p.getUUID(),id->new KitRules.Armor()).price(product.key.equals("full"));
    }
    static float mitigate(ServerPlayer p,float amount,boolean head) {
        var a=armor.get(p.getUUID());
        return a==null ? amount : a.absorb(amount,head);
    }
    private static final Map<UUID,Wallet> accounts=new HashMap<>();
    private record Product(String group,String key,int price,String team,ItemStack item) {}
    private static final List<Product> products=new ArrayList<>();

    public static void registerPauseHook() {
        if (!ModList.get().isLoaded("tacz")) return;
        TaczRoundEvents.register();
        try {
            var fire=Class.forName("com.tacz.guns.api.event.common.GunFireEvent")
                    .asSubclass(net.minecraftforge.eventbus.api.Event.class);
            var shooter=fire.getMethod("getShooter");
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                    net.minecraftforge.eventbus.api.EventPriority.LOWEST,false,fire,event -> {
                try {
                    if(shooter.invoke(event) instanceof ServerPlayer p && RoundDemo.botPlay()
                            && RoundDemo.participant(p) && RoundDemo.inPlay(p)) {
                        used(p.getMainHandItem());
                        Guards.sound(p,RoundDemo.attacker(p),52);
                        BehaviorLog.event(p,"fire",BehaviorLog.item(p.getMainHandItem()));
                    }
                } catch(ReflectiveOperationException ex) { PixelStrike.LOGGER.warn("AI hearing failed",ex); }
            });
        } catch(ReflectiveOperationException | LinkageError ex) { PixelStrike.LOGGER.warn("No TaCZ hearing hook",ex); }
        try {
            var type=Class.forName("com.tacz.guns.api.event.common.GunFireEvent")
                    .asSubclass(net.minecraftforge.eventbus.api.Event.class);
            var shooter=type.getMethod("getShooter");
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                    net.minecraftforge.eventbus.api.EventPriority.HIGHEST,false,type,event -> {
                if (!RoundDemo.running() || !event.isCancelable()) return;
                try {
                    if (shooter.invoke(event) instanceof ServerPlayer p && RoundDemo.isolated(p))
                        event.setCanceled(true);
                } catch (ReflectiveOperationException ex) {
                    PixelStrike.LOGGER.warn("TaCZ pause hook failed",ex);
                }
            });
        } catch (ReflectiveOperationException | LinkageError ex) {
            PixelStrike.LOGGER.warn("TaCZ pause hook unavailable",ex);
        }
    }

    // Optional TaCZ integration. Resolve each entry once per half against the loaded pack.
    private static void add(String group,String key,int price,String team) {
        try {
            var id=ResourceLocation.fromNamespaceAndPath("tacz",key);
            var api=Class.forName("com.tacz.guns.api.TimelessAPI");
            var index=(Optional<?>)api.getMethod("getCommonGunIndex",ResourceLocation.class).invoke(null,id);
            if (index.isEmpty()) return;
            Object data=index.get().getClass().getMethod("getGunData").invoke(index.get());
            int count=(int)data.getClass().getMethod("getAmmoAmount").invoke(data);
            var modes=(List<?>)data.getClass().getMethod("getFireModeSet").invoke(data);
            var type=Class.forName("com.tacz.guns.api.item.builder.GunItemBuilder");
            var builder=type.getMethod("create").invoke(null);
            type.getMethod("setId",ResourceLocation.class).invoke(builder,id);
            type.getMethod("setAmmoCount",int.class).invoke(builder,count);
            if (!modes.isEmpty()) type.getMethod("setFireMode",Class.forName("com.tacz.guns.api.item.gun.FireMode"))
                    .invoke(builder,modes.get(0));
            var item=(ItemStack)type.getMethod("build").invoke(builder);
            if (item.isEmpty()) return;
            var gun=Class.forName("com.tacz.guns.api.item.IGun");
            gun.getMethod("setDummyAmmoAmount",ItemStack.class,int.class).invoke(item.getItem(),item,count*3);
            products.add(new Product(group,key,price,team,item));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            PixelStrike.LOGGER.warn("Skipping TaCZ shop entry {}",key,ex);
        }
    }
    static void beginHalf(ServerLevel level,Set<UUID> ids) {
        clear(level);
        half=UUID.randomUUID();
        for (var id:ids) accounts.put(id,new Wallet());
        if (ModList.get().isLoaded("tacz")) {
            add("pistols","glock_17",200,"T");
            add("pistols","m1911",200,"CT");
            add("pistols","cz75",500,"");
            add("pistols","deagle",700,"");
            add("smgs","ump45",1200,"");
            add("smgs","hk_mp5a5",1500,"");
            add("smgs","p90",2350,"");
            add("rifles","ak47",2700,"T");
            add("rifles","m4a1",2900,"CT");
            add("rifles","aug",3300,"CT");
            add("rifles","ai_awp",4750,"");
        }
        products.add(new Product("gear","vest",650,"",new ItemStack(Items.IRON_CHESTPLATE)));
        products.add(new Product("gear","full",1000,"",new ItemStack(Items.IRON_HELMET)));
        products.add(new Product("gear","kit",400,"CT",new ItemStack(Items.SHEARS)));
    }
    record BotLoadout(ItemStack primary,ItemStack pistol,boolean kit) {
        ItemStack weapon() {return primary.isEmpty()?pistol:primary;}
    }
    private static final Map<UUID,BotLoadout> bots=new HashMap<>();
    static int weaponValue(ItemStack gun) {
        if(!gun.hasTag() || !RoundLoot.gun(gun)) return 0;
        var tag=gun.getTag();
        if(tag.getInt("GunCurrentAmmoCount")<=0 && !tag.getBoolean("HasBulletInBarrel")
                && tag.getInt("DummyAmmo")<=0) return 0;
        for(var p:products) if(("tacz:"+p.key).equals(tag.getString("GunId"))) return p.price;
        return 1;
    }
    static ItemStack exchange(Guards.Guard bot,ItemStack next) {
        var old=bot.loadout;
        boolean pistol=sidearm(next);
        bot.loadout=pistol?new BotLoadout(old.primary,next,old.kit):new BotLoadout(next,old.pistol,old.kit);
        bots.put(bot.key,bot.loadout);
        return pistol?old.pistol:old.primary;
    }
    static void botDied(UUID id) {bots.remove(id);armor.remove(id);}
    static float mitigateBot(UUID id,float amount,boolean head) {
        var a=armor.get(id);
        return a==null?amount:a.absorb(amount,head);
    }
    private static ItemStack order(UUID id,boolean t,String key,boolean free) {
        var w=accounts.get(id);
        for(var p:products) if(p.key.equals(key) && (p.team.isEmpty() || p.team.equals(t?"T":"CT"))) {
            if(!free && w.cash<p.price) return ItemStack.EMPTY;
            var item=p.item.copy();
            item.getOrCreateTag().putUUID(MARK,half);
            if(!free) w.credit(-p.price);
            return item;
        }
        return ItemStack.EMPTY;
    }
    static BotLoadout equipBot(UUID id,boolean t) {
        var w=accounts.get(id);
        int start=w.cash;
        var old=bots.get(id);
        var a=armor.computeIfAbsent(id,k->new KitRules.Armor());
        var primary=old==null?ItemStack.EMPTY:old.primary;
        var pistol=old==null?order(id,t,t?"glock_17":"m1911",true):old.pistol;
        int role=Guards.number(id)%5;
        if(primary.isEmpty()) {
            String[] choices={role==0 && w.cash>=5750?"ai_awp":t?"ak47":role==3?"aug":"m4a1",
                    role==2?"p90":"hk_mp5a5","ump45"};
            for(String key:choices) {
                primary=order(id,t,key,false);
                if(!primary.isEmpty()) break;
            }
            if(primary.isEmpty() && role%2==0 && (old==null || w.cash>=700)) {
                var upgrade=order(id,t,role==2?"cz75":"deagle",false);
                if(!upgrade.isEmpty()) pistol=upgrade;
            }
        }
        for(boolean full:new boolean[]{true,false}) {
            int price=a.price(full);
            if(price>0 && w.cash>=price) {w.credit(-price); a.equip(full);break;}
        }
        boolean kit=!t && (old!=null && old.kit || !order(id,false,"kit",false).isEmpty());
        MatchSupply.refill(primary,half);
        MatchSupply.refill(pistol,half);
        var result=new BotLoadout(primary,pistol,kit);
        bots.put(id,result);
        PixelStrike.LOGGER.info("AI buy #{} team={} cash={} -> {} gun={} armor={} helmet={} kit={}",Guards.number(id),t?"T":"CT",start,w.cash,
                result.weapon().hasTag()?result.weapon().getTag().getString("GunId"):"none",a.points,a.helmet,kit);
        return result;
    }
    static void balance(UUID id,CompoundTag tag) {
        var w=accounts.get(id);
        if(w!=null) tag.putInt("cash",w.cash);
    }
    static int credit(UUID id,int amount) {
        var wallet=accounts.get(id);
        if(wallet==null) return 0;
        int before=wallet.cash;
        wallet.credit(amount);
        return wallet.cash-before;
    }
    static void finish(UUID id,boolean won,RoundClock.Outcome result,boolean t,boolean alive,int ctKills) {
        accounts.get(id).finish(won,result,t,alive,ctKills);
    }
    static boolean issued(ItemStack s) {
        return s.hasTag() && s.getTag().hasUUID(MARK);
    }
    private static int purchaseSlot(ServerPlayer p,Product product) {
        int same=matchingSlot(p,product.item);
        return same>=0 ? same : p.getInventory().getFreeSlot();
    }
    static boolean stale(ItemStack stack) {
        return stack.hasTag() && stack.getTag().hasUUID(MARK) && !stack.getTag().getUUID(MARK).equals(half);
    }
    static void clear(ServerLevel level) {
        half=null;
        RoundLoot.purgeShop();
        if (level!=null) for (var p:level.getServer().getPlayerList().getPlayers()) {
            RoundLoot.purge(p);
            if (accounts.containsKey(p.getUUID())) ArenaPackets.send(p,new ArenaPackets.Store(new CompoundTag()));
        }
        bots.clear();
        armor.clear();
        accounts.clear();
        products.clear();
        sidearms.clear();
    }
    private static boolean allowed(ServerPlayer p,Product product) {
        return RoundDemo.soloMode() || product.team.isEmpty() || product.team.equals(RoundDemo.team(p));
    }
    private static final Map<String,Boolean> sidearms=new HashMap<>();
    static boolean sidearm(ItemStack stack) {
        if(!stack.hasTag()) return false;
        return sidearms.computeIfAbsent(stack.getTag().getString("GunId"),key -> {
            try {
                var id=ResourceLocation.tryParse(key);
                if(id==null) return false;
                var api=Class.forName("com.tacz.guns.api.TimelessAPI");
                var index=(Optional<?>)api.getMethod("getCommonGunIndex",ResourceLocation.class).invoke(null,id);
                return index.isPresent() && "pistol".equals(index.get().getClass().getMethod("getType").invoke(index.get()));
            } catch (ReflectiveOperationException | LinkageError e) { return false; }
        });
    }
    static int matchingSlot(ServerPlayer p,ItemStack item) {
        if(!RoundLoot.gun(item)) return -1;
        boolean pistol=sidearm(item);
        var inv=p.getInventory();
        int first=-1;
        for(int i=0;i<inv.getContainerSize();i++) {
            var stack=inv.getItem(i);
            if(!RoundLoot.gun(stack) || sidearm(stack)!=pistol) continue;
            if(i==inv.selected) return i;
            if(first<0) first=i;
        }
        return first;
    }
    private static boolean owned(ServerPlayer p,Product product) {
        if (protection(product)) return price(p,product)==0;
        if (RoundLoot.gun(product.item)) {
            int i=matchingSlot(p,product.item);
            return i>=0 && p.getInventory().getItem(i).hasTag() && ("tacz:"+product.key).equals(p.getInventory().getItem(i).getTag().getString("GunId"));
        }
        for (int i=0;i<p.getInventory().getContainerSize();i++) {
            var s=p.getInventory().getItem(i);
            if (product.key.equals("kit") ? s.is(Items.SHEARS) :
                    s.is(product.item.getItem()) && s.hasTag() && ("tacz:"+product.key).equals(s.getTag().getString("GunId"))) return true;
        }
        return false;
    }
    public static void request(ServerPlayer p,boolean open,int index,String key) {
        var wallet=accounts.get(p.getUUID());
        if (wallet==null || !RoundDemo.participant(p)) return;
        if (!open && index>=0 && index<products.size() && RoundDemo.buyTime(p)>0) {
            var product=products.get(index);
            int slot=purchaseSlot(p,product);
            int cost=price(p,product);
            if ((slot>=0 || protection(product)) && product.key.equals(key) && allowed(p,product) && !owned(p,product)
                    && cost>0 && wallet.cash>=cost && p.containerMenu==p.inventoryMenu) {
                var a=armor.computeIfAbsent(p.getUUID(),id->new KitRules.Armor());
                int previous=a.points;
                boolean helmet=a.helmet;
                UUID receipt=null;
                if(protection(product)) a.equip(key.equals("full"));
                else {
                    var old=p.getInventory().getItem(slot);
                    if(!old.isEmpty() && !RoundLoot.displace(p,old)) { sync(p,false); return; }
                    give(p,product,slot);
                    receipt=UUID.randomUUID();
                    p.getInventory().getItem(slot).getOrCreateTag().putUUID(RECEIPT,receipt);
                }
                RoundLoot.arrange(p);
                BehaviorLog.event(p,"buy",product.key);
                wallet.purchased(key,cost,receipt,previous,helmet,a);
                p.inventoryMenu.broadcastChanges();
            }
        }
        sync(p,open);
    }
    private static int refundSlot(ServerPlayer p,Wallet.Receipt receipt) {
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++) {
            ItemStack s=inv.getItem(i);
            if(s.isEmpty() || !issued(s) || stale(s) || s.getCount()!=1) continue;
            var n=s.getTag();
            if(!n.hasUUID(RECEIPT) || !receipt.token().equals(n.getUUID(RECEIPT))) continue;
            if(receipt.key().equals("kit")) return s.is(Items.SHEARS) && !s.isDamaged()?i:-1;
            String gun=n.getString("GunId");
            if(!("tacz:"+receipt.key()).equals(gun) || !RoundLoot.gun(s)) return -1;
            var supply=KitRules.supply(gun);
            if(supply==null || n.getInt("GunCurrentAmmoCount")+(n.getBoolean("HasBulletInBarrel")?1:0)!=supply.size()
                    || n.getInt("DummyAmmo")!=supply.reserve()) return -1;
            return i;
        }
        return -1;
    }
    public static void refund(ServerPlayer p,int index,String key) {
        var w=accounts.get(p.getUUID());
        if(w==null || !RoundDemo.participant(p)) return;
        boolean all=index==-1 && key.equals("all");
        if(RoundDemo.buyTime(p)>0 && !p.isUsingItem() && p.containerMenu==p.inventoryMenu
                && p.inventoryMenu.getCarried().isEmpty() && (all || (index>=0 && index<products.size()
                && products.get(index).key.equals(key) && allowed(p,products.get(index))))) {
            var a=armor.get(p.getUUID());
            for(var receipt:List.copyOf(w.purchases)) {
                if(!all && !receipt.key().equals(key)) continue;
                int slot=receipt.equipment()?refundSlot(p,receipt):-1;
                if(receipt.equipment() && slot<0) continue;
                if(!w.refund(receipt,a)) continue;
                if(slot>=0) p.getInventory().setItem(slot,ItemStack.EMPTY);
                BehaviorLog.event(p,"refund",receipt.key());
                if(!all) break;
            }
            RoundLoot.arrange(p);
            p.inventoryMenu.broadcastChanges();
        }
        sync(p,false);
    }
    static void recordGear(ServerPlayer p,com.google.gson.JsonObject row) {
        var wallet=accounts.get(p.getUUID());
        var vest=armor.get(p.getUUID());
        if(wallet!=null) row.addProperty("cash",wallet.cash);
        row.addProperty("armor",vest==null?0:vest.points);
        row.addProperty("helmet",vest!=null && vest.helmet);
    }
    private static void countGear(CompoundTag counts,ItemStack stack) {
        if(stack.isEmpty()) return;
        String key=stack.is(Items.SHEARS)?"kit":stack.hasTag()?stack.getTag().getString("GunId"):"";
        if(key.startsWith("tacz:")) key=key.substring(5);
        if(!key.isEmpty()) counts.putInt(key,counts.getInt(key)+1);
    }
    private static CompoundTag teammateGear(ServerPlayer p) {
        var counts=new CompoundTag();
        for(var id:accounts.keySet()) {
            if(!RoundDemo.livingAlly(p,id)) continue;
            var loadout=bots.get(id);
            if(loadout!=null) {
                countGear(counts,loadout.weapon());
                if(!loadout.primary().isEmpty()) countGear(counts,loadout.pistol());
                if(loadout.kit) counts.putInt("kit",counts.getInt("kit")+1);
            } else {
                var mate=p.serverLevel().getServer().getPlayerList().getPlayer(id);
                if(mate==null || !mate.isAlive()) continue;
                for(var stack:mate.getInventory().items) countGear(counts,stack);
                countGear(counts,mate.getOffhandItem());
            }
            var a=armor.get(id);
            if(a!=null && a.points>0) {
                String key=a.helmet?"full":"vest";
                counts.putInt(key,counts.getInt(key)+1);
            }
        }
        return counts;
    }
    static void syncAll(ServerLevel level) {
        for (var p:level.players()) if (RoundDemo.participant(p)) sync(p,false);
    }
    private static void sync(ServerPlayer p,boolean open) {
        var tag=new CompoundTag();
        tag.putBoolean("paused",RoundDemo.paused());
        tag.putInt("cash",accounts.get(p.getUUID()).cash);
        RoundDemo.report(p,tag);
        tag.putInt("ticks",RoundDemo.buyTime(p));
        tag.putString("team",RoundDemo.team(p));
        var a=armor.computeIfAbsent(p.getUUID(),id->new KitRules.Armor());
        tag.putInt("armor",a.points);
        tag.putBoolean("helmet",a.helmet);
        if(tag.getInt("ticks")>0) {
            tag.put("teammates",teammateGear(p));
            var refunds=new CompoundTag();
            boolean checkedArmor=false;
            for(var receipt:accounts.get(p.getUUID()).purchases) {
                if(receipt.equipment()) {
                    if(refundSlot(p,receipt)<0) continue;
                } else {
                    if(checkedArmor) continue;
                    checkedArmor=true;
                    if(!receipt.intact(a)) continue;
                }
                refunds.putInt(receipt.key(),receipt.paid());
            }
            if(!refunds.isEmpty()) tag.put("refunds",refunds);
        }
        int blocked=0;
        var list=new ListTag();
        for (int i=0;i<products.size();i++) {
            var product=products.get(i);
            if (!allowed(p,product)) continue;
            if ((!protection(product) && purchaseSlot(p,product)<0) || owned(p,product)) blocked|=1<<i;
            if (protection(product)) tag.putInt(product.key,price(p,product));
            if (!open) continue;
            var n=new CompoundTag();
            n.putInt("index",i);
            n.putString("key",product.key);
            n.putString("group",product.group);
            n.putInt("price",product.price);
            n.put("stack",product.item.save(new CompoundTag()));
            list.add(n);
        }
        if (open) tag.put("items",list);
        tag.putInt("blocked",blocked);
        ArenaPackets.send(p,new ArenaPackets.Store(tag));
    }
}
