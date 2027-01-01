package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.GunCatalog.Pool;
import io.github.scsowo.pixelstrike.demo.UtilityItem.Kind;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraftforge.fml.ModList;
import java.util.*;

public final class Shop {
    private static final String MARK="pixelstrike:purchase";
    static final class State {
        UUID half;
        final Map<UUID,KitRules.Armor> armor=new HashMap<>();
        final Map<UUID,Wallet> accounts=new HashMap<>();
        final List<Product> products=new ArrayList<>();
        GunCatalog catalogData;
        int productRevision;
        final Map<String,Product> presets=new HashMap<>();
        final Map<UUID,BotLoadout> bots=new HashMap<>();
        final Map<UUID,Set<String>> equipped=new HashMap<>();
        final Map<String,Boolean> sidearms=new HashMap<>();
        final Map<net.minecraft.server.network.ServerGamePacketListenerImpl,HudSnapshot> lastSent=new java.util.WeakHashMap<>();
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    static void restoreSupply(ItemStack s) { MatchSupply.restore(s,state().half); }
    private static final String RECEIPT="pixelstrike:receipt";
    static KitRules.Armor armor(UUID id) {return state().armor.get(id);}
    static void nextRound() {
        KnifeCombat.clear();
        state().accounts.values().forEach(w->w.purchases.clear());
    }
    static void used(ItemStack stack) {
        if(stack.hasTag() && stack.getTag().hasUUID(RECEIPT)) stack.getTag().remove(RECEIPT);
    }
    static void died(ServerPlayer p) {
        state().armor.remove(p.getUUID());
        var w=state().accounts.get(p.getUUID());
        if(w!=null) {
            w.purchases.clear();
            w.lostWeapons=true;
        }
    }
    // Capture personal slots before the C4 pickup can rearrange the hotbar.
    static void storeRetiredRifles(ServerPlayer p) {
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++) {
            var stack=inv.getItem(i);
            if(CompetitiveGuns.retired(stack)) RoundLoot.storeRifle(p,i);
        }
    }

    static void prepare(ServerPlayer p) {
        var inv=p.getInventory();
        var wallet=state().accounts.get(p.getUUID());
        // Other mods can restore inventory after LivingDropsEvent. Never clear a survivor's gun.
        if(wallet!=null && wallet.lostWeapons) {
            for(int i=0;i<inv.getContainerSize();i++) {
                var stack=inv.getItem(i);
                if(issued(stack) && RoundLoot.gun(stack)) inv.removeItemNoUpdate(i);
            }
            var carried=p.containerMenu.getCarried();
            if(issued(carried) && RoundLoot.gun(carried)) p.containerMenu.setCarried(ItemStack.EMPTY);
            wallet.lostWeapons=false;
        }
        boolean primary=false,pistol=false,issuedKnife=false;
        for(int i=0;i<inv.getContainerSize();i++) {
            var s=inv.getItem(i);
            if(CompetitiveGuns.retired(s)) continue;
            used(s);
            MatchSupply.refill(s,state().half);
            if(RoundLoot.gun(s)) {if(sidearm(s)) pistol=true; else primary=true;}
            if(issued(s) && RoundLoot.matchKnife(s)) issuedKnife=true;
        }
        for(boolean secondary:new boolean[]{true,false}) {
            if((secondary?pistol:primary) || inv.getFreeSlot()<0) continue;
            var pool=Pool.of(RoundDemo.attacker(p),secondary);
            var product=startingGun(p,pool);
            if(product!=null) give(p,product,inv.getFreeSlot());
        }
        if(!issuedKnife && inv.getFreeSlot()>=0) {
            var knife=KnifeLoadout.selected(p);
            if(knife.isEmpty() && inv.items.stream().noneMatch(RoundLoot::blade))
                knife=RoundLoot.startingKnife();
            if(!knife.isEmpty()) {
                knife.getOrCreateTag().putUUID(MARK,state().half);
                inv.setItem(inv.getFreeSlot(),knife);
            }
        }
        RoundLoot.arrange(p);
        p.inventoryMenu.broadcastChanges();
    }
    /** Keep auto-discovered weapons out of the defusal shop and saved catalog. */
    static final class FfaPool {
        private final List<String> keys=new ArrayList<>();
        private Product current;
        private Product queued;
        private int next;
        FfaPool() {
            Set<String> ids=new LinkedHashSet<>();
            for(var p:state().products) if(GROUPS.contains(p.group)) ids.add(p.key);
            if(ModList.get().isLoaded("tacz")) try {
                var api=Class.forName("com.tacz.guns.api.TimelessAPI");
                for(Object entry:(Iterable<?>)api.getMethod("getAllCommonGunIndex").invoke(null)) {
                    if(!(entry instanceof Map.Entry<?,?> e) || !(e.getKey() instanceof ResourceLocation id)) continue;
                    String key=id.getNamespace().equals("tacz")?id.getPath():id.toString();
                    if(GunCatalog.validKey(key) && !state().catalogData.removed(key)) ids.add(key);
                }
            } catch(ReflectiveOperationException | RuntimeException | LinkageError e) {
                PixelStrike.LOGGER.warn("FFA using catalog weapons only",e);
            }
            ids.removeIf(CompetitiveGuns::isBuiltInRifle);
            keys.addAll(ids);
            Collections.shuffle(keys);
            rotate();
        }
        void rotate() {
            current=queued==null?draw():queued;
            queued=draw();
        }
        private Product draw() {
            while(!keys.isEmpty()) {
                if(next>=keys.size()) next=0;
                var key=keys.get(next);
                // Defusal overrides (including the attachment build) belong to that mode only.
                var product=state().presets.get(key);
                if(product==null) product=resolve(null,key,1,"");
                if(product!=null && !product.item.isEmpty() && MatchSupply.supply(product.item.getTag())!=null) {
                    next++;
                    return product;
                }
                keys.remove(next);
            }
            return null;
        }
        ItemStack upcoming() {return queued==null || queued.key.equals(current.key)?ItemStack.EMPTY:queued.item;}
        ItemStack weapon() {return current==null?knife():issue(current);}
        ItemStack knife() {
            var item=RoundLoot.startingKnife();
            item.getOrCreateTag().putUUID(MARK,state().half);
            return item;
        }
        boolean armed() {return current!=null;}
    }

    private static ItemStack issue(Product product) {return issue(product.item);}
    private static ItemStack issue(ItemStack template) {
        var item=template.copy();
        item.getOrCreateTag().putUUID(MARK,state().half);
        MatchSupply.refill(item,state().half);
        return item;
    }
    static ItemStack issueFfa(ItemStack template) {
        if(state().half==null || !RoundLoot.gun(template) || !template.hasTag()
                || MatchSupply.supply(template.getTag())==null) return ItemStack.EMPTY;
        return issue(template);
    }
    private static void give(ServerPlayer p,Product product,int slot) {
        p.getInventory().setItem(slot,issue(product));
    }
    private static boolean protection(Product product) {
        return product.key.equals("vest") || product.key.equals("full");
    }
    private static int price(ServerPlayer p,Product product) {
        if(!protection(product)) return product.price;
        return state().armor.computeIfAbsent(p.getUUID(),id->new KitRules.Armor()).price(product.key.equals("full"));
    }
    static float mitigate(ServerPlayer p,float amount,boolean head) {
        var a=state().armor.get(p.getUUID());
        return a==null ? amount : a.absorb(amount,head);
    }
    private record Product(String group,String key,int price,String team,ItemStack item) {}

    // Only send the catalog model. A player's inventory stack may contain private or mutable data.
    static void putIcon(CompoundTag tag,String prefix,String weapon,CompoundTag knife) {
        if(weapon.isEmpty()) return;
        if(weapon.equals("knife") && knife!=null) {
            tag.put(prefix+"icon",knife);
            return;
        }
        for(var product:state().products) {
            var stack=product.item;
            if(stack.hasTag() && weapon.equals(stack.getTag().getString("GunId"))) {
                tag.put(prefix+"icon",stack.save(new CompoundTag()));
                return;
            }
        }
    }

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
                    if(shooter.invoke(event) instanceof ServerPlayer p) try(var binding=Rooms.bind(p)) {
                        if(RoundDemo.botPlay() && RoundDemo.participant(p) && RoundDemo.inPlay(p)) {
                            FfaMatch.fire(p);
                            used(p.getMainHandItem());
                            Guards.sound(p,RoundDemo.attacker(p),CompetitiveGuns.hearing(p.getMainHandItem()));
                            BehaviorLog.event(p,"fire",BehaviorLog.item(p.getMainHandItem()));
                        }
                    }
                } catch(ReflectiveOperationException ex) { PixelStrike.LOGGER.warn("AI hearing failed",ex); }
            });
        } catch(ReflectiveOperationException | LinkageError ex) { PixelStrike.LOGGER.warn("No TaCZ hearing hook",ex); }
        for(String name:List.of("GunFireEvent","GunShootEvent","GunMeleeEvent")) {
            try {
                var type=Class.forName("com.tacz.guns.api.event.common."+name)
                        .asSubclass(net.minecraftforge.eventbus.api.Event.class);
                var shooter=type.getMethod("getShooter");
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                        net.minecraftforge.eventbus.api.EventPriority.HIGHEST,false,type,event -> {
                    if(!event.isCancelable()) return;
                    try {
                        if(shooter.invoke(event) instanceof net.minecraft.world.entity.LivingEntity actor
                                && !actor.level().isClientSide) try(var binding=Rooms.bind(actor)) {
                            if(ObjectiveAction.busy(actor)
                                || actor instanceof ServerPlayer p && (RoundDemo.isolated(p)
                                || RoundDemo.participant(p) && CompetitiveGuns.retired(p.getMainHandItem()))) event.setCanceled(true);
                        }
                    } catch(ReflectiveOperationException ex) {
                        PixelStrike.LOGGER.warn("TaCZ action hook failed",ex);
                    }
                });
            } catch(ReflectiveOperationException | LinkageError ex) {
                PixelStrike.LOGGER.warn("TaCZ action hook unavailable: {}",name,ex);
            }
        }
    }

    private static Product findGun(String key) {
        for(var v:state().products) if(v.key.equals(key) && GROUPS.contains(v.group)) return v;
        return null;
    }

    private static void add(String group,String key,int price,String team) {
        if(findGun(key)!=null) return;
        var product=resolve(group,key,price,team);
        if(product!=null) state().products.add(product);
    }

    static Optional<?> gunIndex(ResourceLocation id) throws ReflectiveOperationException {
        if(id==null) return Optional.empty();
        var api=Class.forName("com.tacz.guns.api.TimelessAPI");
        return (Optional<?>)api.getMethod("getCommonGunIndex",ResourceLocation.class).invoke(null,id);
    }

    /** Unconfigured template for FFA, including guns outside the defusal catalog. */
    static ItemStack cleanGun(ServerLevel level,String id) {
        if(id==null || !ModList.get().isLoaded("tacz")) return ItemStack.EMPTY;
        String key=id.startsWith("tacz:")?id.substring(5):id;
        if(!GunCatalog.validKey(key) || !id.equals(gunId(key)) || GunCatalog.get(level).removed(key))
            return ItemStack.EMPTY;
        var product=resolve(null,key,1,"");
        return product==null?ItemStack.EMPTY:product.item;
    }

    // Resolve the model from the installed pack. Never copy a player's stack into the catalog.
    private static Product resolve(String group,String key,int price,String team) {
        if(CompetitiveGuns.isBuiltInRifle(key) || !key.equals(CompetitiveGuns.migrate(key))) return null;
        try {
            var id=ResourceLocation.tryParse(gunId(key));
            var index=gunIndex(id);
            if(index.isEmpty()) return null;
            if(group==null) group=GunCatalog.group((String)index.get().getClass().getMethod("getType").invoke(index.get()));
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
            if (item.isEmpty() || count<1 || count>500 || !RoundLoot.gun(item)
                    || sidearm(item)!=group.equals("pistols") || !item.hasTag()
                    || !id.toString().equals(item.getTag().getString("GunId"))) return null;
            if(KitRules.supply(id.toString())==null) item.getOrCreateTag().putInt(MatchSupply.MAGAZINE,count);
            var gun=Class.forName("com.tacz.guns.api.item.IGun");
            gun.getMethod("setDummyAmmoAmount",ItemStack.class,int.class).invoke(item.getItem(),item,
                    MatchSupply.supply(item.getTag()).reserve());
            return new Product(group,key,price,team,item);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            PixelStrike.LOGGER.warn("Skipping TaCZ shop entry {}",key,ex);
            return null;
        }
    }

    // Start from a fresh template even on re-registration, so removing a part really removes it.
    private static Product fitted(Product base,CompoundTag build) {
        if(build.isEmpty()) return base;
        var item=base.item.copy();
        if(!GunBuild.apply(item,build)) return null;
        int capacity=GunBuild.capacity(item);
        if(capacity<1 || capacity>500) return null;
        item.getOrCreateTag().putInt(MatchSupply.MAGAZINE,capacity);
        item.getOrCreateTag().putInt("GunCurrentAmmoCount",capacity);
        return new Product(base.group,base.key,base.price,base.team,item);
    }

    private record HeldGun(Product product,CompoundTag build) {}
    private static HeldGun heldGun(ServerPlayer p) {
        var held=p.getMainHandItem();
        if(!RoundLoot.gun(held) || !held.hasTag() || !ModList.get().isLoaded("tacz")) return null;
        String id=held.getTag().getString("GunId");
        String key=id.startsWith("tacz:")?id.substring(5):id;
        if(!GunCatalog.validKey(key) || !id.equals(gunId(key))) return null;
        var catalog=state().catalogData;
        var existing=catalog.entry(key);
        var base=state().presets.get(key);
        if(base==null && (existing!=null || catalog.entries().size()<GunCatalog.MAX_GUNS))
            base=resolve(null,key,1000,"");
        if(base==null || !held.is(base.item.getItem())) return null;
        var build=GunBuild.capture(held);
        if(build==null) return null;
        var preview=fitted(base,build);
        if(preview==null) return null;
        return new HeldGun(existing==null?preview:priced(existing,preview),build);
    }

    private static Product priced(GunCatalog.Entry e,Product base) {
        var item=base.item.copy();
        item.getOrCreateTag().putInt(MatchSupply.CONFIGURED_RESERVE,e.reserve());
        item.getOrCreateTag().putInt("DummyAmmo",e.reserve());
        return new Product(base.group,e.key(),e.price(),e.team(),item);
    }
    private static void apply(GunCatalog.Entry e,Product base) {
        var v=priced(e,base);
        int index=state().products.indexOf(findGun(e.key()));
        if(index>=0) state().products.set(index,v);
        else state().products.add(v);
    }

    private static void ensureCatalog(ServerLevel level) {
        var roomState=state();
        if(roomState.products.isEmpty() || roomState.catalogData!=GunCatalog.get(level)
                || roomState.productRevision!=roomState.catalogData.productRevision()) catalog(level);
    }
    public static int gunCount(ServerLevel level) {
        ensureCatalog(level);
        return (int)state().products.stream().filter(v->GROUPS.contains(v.group)).count();
    }
    static boolean catalogGun(ServerLevel level,String id) {
        ensureCatalog(level);
        return findGun(id.startsWith("tacz:")?id.substring(5):id)!=null;
    }
    static void beginHalf(ServerLevel level,Set<UUID> ids) {
        beginHalf(level,ids,false);
    }
    static void beginHalf(ServerLevel level,Set<UUID> ids,boolean overtime) {
        clear(level);
        state().half=UUID.randomUUID();
        for (var id:ids) state().accounts.put(id,new Wallet(overtime));
        catalog(level);
    }
    private static void catalog(ServerLevel level) {
        var roomState=state();
        roomState.products.clear();
        roomState.sidearms.clear();
        roomState.presets.clear();
        roomState.catalogData=GunCatalog.get(level);
        roomState.productRevision=roomState.catalogData.productRevision();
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
            add("pistols","p320",350,"");
            add("pistols","m9a4",400,"");
            add("pistols","hk_mk23",550,"");
            add("pistols","b93r",600,"");
            add("smgs","uzi",1050,"");
            add("smgs","vector45",1750,"");
            add("smgs","m870",1100,"");
            add("smgs","m1014",1900,"");
            add("smgs","m249",3600,"");
            add("rifles","scar_l",2300,"");
            add("rifles","m700",1700,"");
            add("rifles","g36k",2600,"");
            add("rifles","hk416d",3100,"CT");
            add("rifles","fn_fal",2950,"T");
            add("rifles","scar_h",3400,"");
            add("rifles","qbz_191",2800,"");
            var files=level.getServer().getResourceManager().listResources("pixelstrike/guns",id->id.getPath().endsWith(".json"));
            for(var path:new TreeSet<>(files.keySet())) {
                try(var reader=files.get(path).openAsReader()) {
                    var json=com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                    String key=json.get("id").getAsString(),group=json.get("group").getAsString();
                    String team=json.has("team")?json.get("team").getAsString():"";
                    int price=json.get("price").getAsInt();
                    if(key.startsWith("tacz:")) key=key.substring(5);
                    if(GunCatalog.validKey(key) && price>0 && price<=GunCatalog.MAX_PRICE && Set.of("","CT","T").contains(team)
                            && GROUPS.contains(group) && roomState.products.size()<GunCatalog.MAX_GUNS)
                        add(group,key,price,team);
                } catch(Exception ex) {PixelStrike.LOGGER.warn("Invalid weapon entry {}",path,ex);}
            }
            // Keep the original team, price and category for re-adding a removed preset.
            for(var v:roomState.products) roomState.presets.put(v.key,v);
            roomState.products.removeIf(v->roomState.catalogData.removed(v.key));
            for(var e:roomState.catalogData.entries()) {
                var base=findGun(e.key());
                if(base==null) base=resolve(null,e.key(),e.price(),e.team());
                if(base==null) continue;
                var gun=fitted(base,e.build());
                // Keep the saved parts for a later pack reload. Never distribute a partial build.
                if(gun==null) PixelStrike.LOGGER.warn("Unavailable attachments for {}, using the stock model",e.key());
                apply(e,gun==null?base:gun);
            }
            if(!roomState.products.isEmpty()) roomState.catalogData.migrateBotTeam(pool->roomState.products.stream()
                    .filter(v->pool.accepts(v.team,v.group)).map(Product::key).toList());
        }
        roomState.products.add(new Product("gear","vest",650,"",new ItemStack(Items.IRON_CHESTPLATE)));
        roomState.products.add(new Product("gear","full",1000,"",new ItemStack(Items.IRON_HELMET)));
        roomState.products.add(new Product("gear","kit",BotMarket.KIT_PRICE,"CT",new ItemStack(Items.SHEARS)));
        for(var kind:UtilityItem.Kind.values())
            roomState.products.add(new Product("gear",kind.key,kind.price,"",kind.stack()));
    }
    record BotLoadout(ItemStack primary,ItemStack pistol,boolean kit,EnumSet<Kind> utilities) {
        ItemStack weapon() {return primary.isEmpty()?pistol:primary;}
    }
    static int weaponValue(ItemStack gun) {
        if(!gun.hasTag() || !RoundLoot.gun(gun)) return 0;
        var tag=gun.getTag();
        if(tag.getInt("GunCurrentAmmoCount")<=0 && !tag.getBoolean("HasBulletInBarrel")
                && tag.getInt("DummyAmmo")<=0) return 0;
        for(var p:state().products) if(gunId(p.key).equals(tag.getString("GunId"))) return p.price;
        return 1;
    }
    static ItemStack exchange(Guards.Guard bot,ItemStack next) {
        var old=bot.loadout;
        boolean pistol=sidearm(next);
        bot.loadout=pistol?new BotLoadout(old.primary,next,old.kit,old.utilities):
                new BotLoadout(next,old.pistol,old.kit,old.utilities);
        state().bots.put(bot.key,bot.loadout);
        return pistol?old.pistol:old.primary;
    }
    static void botDied(UUID id) {state().bots.remove(id);state().armor.remove(id);}
    static float mitigateBot(UUID id,float amount,boolean head) {
        var a=state().armor.get(id);
        return a==null?amount:a.absorb(amount,head);
    }
    private static ItemStack order(Wallet w,boolean t,String key,boolean free) {
        for(var p:state().products) if(p.key.equals(key) && (p.team.isEmpty() || p.team.equals(t?"T":"CT"))) {
            if(!free && w.cash<p.price) return ItemStack.EMPTY;
            var item=p.item.copy();
            item.getOrCreateTag().putUUID(MARK,state().half);
            if(!free) w.credit(-p.price);
            return item;
        }
        return ItemStack.EMPTY;
    }
    private static String gunKey(ItemStack stack) {
        if(!stack.hasTag()) return "";
        String id=stack.getTag().getString("GunId");
        return id.startsWith("tacz:")?id.substring(5):id;
    }
    static boolean botMayPickUp(boolean t,ItemStack stack) {
        if(CompetitiveGuns.retired(stack)) return false;
        var pool=Pool.of(t,sidearm(stack));
        var gun=findGun(gunKey(stack));
        return gun!=null && pool.accepts(gun.team,gun.group) && state().catalogData.botAllowed(t,gun.key);
    }
    private static List<BotMarket.Gun> offers(boolean t,boolean pistol,ItemStack current) {
        var pool=Pool.of(t,pistol);
        var catalog=state().catalogData;
        String held=gunKey(current);
        if(!current.isEmpty()) {
            if(!pistol) return List.of();
            // Keep a purchased sidearm. In manual mode the free pistol may also be a chosen gun.
            boolean keep=catalog.botAll() ? !held.equals(t?"glock_17":"m1911") : catalog.botSelected(t,held);
            if(keep) return List.of();
        }
        return state().products.stream().filter(g->pool.accepts(g.team,g.group) && !g.key.equals(held)
                && catalog.botAllowed(t,g.key))
                .map(g->new BotMarket.Gun(g.key,g.price,g.group.equals("rifles"))).toList();
    }

    static BotMarket.Stock stock(ServerLevel level,Map<UUID,Boolean> teams,UUID self,boolean t) {
        int kits=0,smoke=0,flash=0,rifles=0,snipers=0;
        for(var entry:teams.entrySet()) {
            var id=entry.getKey();
            if(id.equals(self) || entry.getValue()!=t) continue;
            var saved=state().bots.get(id);
            if(saved!=null) {
                if(saved.kit) kits++;
                if(saved.utilities.contains(Kind.SMOKE)) smoke++;
                if(saved.utilities.contains(Kind.FLASH)) flash++;
                if(!saved.primary.isEmpty()) rifles++;
                if(gunKey(saved.primary).contains("awp")) snipers++;
            } else if(level!=null && level.getPlayerByUUID(id) instanceof ServerPlayer mate) {
                for(var s:mate.getInventory().items) {
                    if(s.is(Items.SHEARS)) kits++;
                    if(s.getItem() instanceof UtilityItem u) {
                        if(u.kind==Kind.SMOKE) smoke++;
                        if(u.kind==Kind.FLASH) flash++;
                    }
                    if(RoundLoot.gun(s) && !sidearm(s)) {
                        rifles++;
                        if(gunKey(s).contains("awp")) snipers++;
                    }
                }
            }
        }
        return new BotMarket.Stock(kits,smoke,flash,rifles,snipers);
    }
    // After initial equipment is issued. Only bots pay, one order per donor and no refund receipt.
    static void shareWeapons(List<Guards.Guard> side,BotTactics.Buy plan) {
        var roomState=state();
        if(side.isEmpty() || (plan!=BotTactics.Buy.FULL && plan!=BotTactics.Buy.FORCE)) return;
        boolean t=side.get(0).t;
        var pool=Pool.of(t,false);
        var need=new ArrayList<net.minecraft.world.entity.LivingEntity>();
        for(var p:((ServerLevel)side.get(0).level()).players()) {
            if(!RoundDemo.participant(p) || RoundDemo.attacker(p)!=t || !p.isAlive()
                    || p.getInventory().getFreeSlot()<0 || !roomState.accounts.containsKey(p.getUUID())) continue;
            if(p.getInventory().items.stream().noneMatch(s->RoundLoot.gun(s) && !sidearm(s))) need.add(p);
        }
        for(var mate:side) if(mate.loadout.primary().isEmpty()) need.add(mate);
        need.sort(Comparator.comparingInt(e->roomState.accounts.get(e.getUUID()).cash));
        for(var donor:side) {
            if(need.isEmpty() || donor.loadout.primary().isEmpty()) continue;
            var payer=roomState.accounts.get(donor.key);
            int budget=BotCommand.giftBudget(payer.cash,roomState.accounts.get(need.get(0).getUUID()).cash,plan);
            if(budget<=0) continue;
            var choice=roomState.products.stream().filter(v->pool.accepts(v.team,v.group) && v.price>0 && v.price<=budget
                    && roomState.catalogData.botAllowed(t,v.key)).max(Comparator.comparingInt(Product::price));
            if(choice.isEmpty()) continue;
            var receiver=need.remove(0);
            var gun=order(payer,t,choice.get().key,false);
            if(gun.isEmpty()) continue;
            MatchSupply.refill(gun,roomState.half);
            if(receiver instanceof Guards.Guard mate) {
                exchange(mate,gun);
                mate.gun.equip(gun);
            } else if(receiver instanceof ServerPlayer p) {
                p.getInventory().setItem(p.getInventory().getFreeSlot(),gun);
                RoundLoot.arrange(p);
                p.inventoryMenu.broadcastChanges();
            }
        }
    }
    static BotLoadout equipBot(UUID id,boolean t) {
        return equipBot(id,t,BotTactics.Buy.FULL);
    }

    static BotTactics.Buy teamBuy(Map<UUID,Boolean> teams,boolean t,boolean pistol,boolean decisive) {
        int count=0,ready=0,total=0;
        for(var entry:teams.entrySet()) {
            if(entry.getValue()!=t) continue;
            var wallet=state().accounts.get(entry.getKey());
            if(wallet==null) continue;
            var saved=state().bots.get(entry.getKey());
            if(wallet.cash>=(t?3900:4400) || saved!=null && weaponValue(saved.primary())>=2000) ready++;
            total+=wallet.cash;
            count++;
        }
        return BotTactics.buy(count,ready,total/Math.max(1,count),pistol,decisive);
    }

    static BotLoadout equipBot(UUID id,boolean t,BotTactics.Buy plan) {
        var roomState=state();
        var account=roomState.accounts.get(id);
        int start=account.cash;
        // All purchases, including manual pools, share a spending ceiling.
        var w=new Wallet();
        int budget=BotTactics.budget(plan,start,account.lossLevel(),t);
        w.cash=budget;
        var old=roomState.bots.get(id);
        var a=roomState.armor.computeIfAbsent(id,k->new KitRules.Armor());
        var primary=old==null?ItemStack.EMPTY:old.primary;
        var pistol=old==null?order(w,t,t?"glock_17":"m1911",true):old.pistol;
        boolean kit=!t && old!=null && old.kit;
        var utilities=old==null?EnumSet.noneOf(Kind.class):old.utilities.clone();
        var buyer=new BotMarket.Buyer(t,Guards.role(id),plan,Guards.style(),budget,!primary.isEmpty(),kit,
                a,utilities,RoundDemo.stock(id,t));
        var choice=BotMarket.choose(buyer,offers(t,false,primary),offers(t,true,pistol),
                java.util.concurrent.ThreadLocalRandom.current());
        if(!choice.primary().isEmpty()) primary=order(w,t,choice.primary(),false);
        if(!choice.pistol().isEmpty()) {
            var backup=order(w,t,choice.pistol(),false);
            if(!backup.isEmpty()) pistol=backup;
        }
        if(choice.armor()>0) {
            boolean full=choice.armor()==2;
            w.credit(-a.price(full));
            a.equip(full);
        }
        if(choice.kit()) kit=!order(w,false,"kit",false).isEmpty();
        BotUtility.buy(w,utilities,choice.utilities());
        MatchSupply.refill(primary,roomState.half);
        MatchSupply.refill(pistol,roomState.half);
        var result=new BotLoadout(primary,pistol,kit,utilities);
        account.credit(w.cash-budget);
        roomState.bots.put(id,result);
        PixelStrike.LOGGER.info("AI buy #{} team={} cash={} -> {} gun={} armor={} helmet={} kit={} utilities={} plan={} budget={}",Guards.number(id),t?"T":"CT",start,account.cash,
                result.weapon().hasTag()?result.weapon().getTag().getString("GunId"):"none",a.points,a.helmet,kit,utilities,plan,budget);
        return result;
    }
    // Filter at the source. Death cameras retain their owner's team, even in spectator mode.
    static CompoundTag boardCash(Map<UUID,Boolean> teams,UUID viewer,boolean audience) {
        return boardCash(state().accounts,teams,viewer,audience);
    }
    static CompoundTag boardCash(Map<UUID,Wallet> wallets,Map<UUID,Boolean> teams,UUID viewer,boolean audience) {
        var balances=new CompoundTag();
        var side=teams.get(viewer);
        for(var entry:wallets.entrySet()) {
            var id=entry.getKey();
            if(id.equals(viewer) || (side==null?audience:side.equals(teams.get(id))))
                balances.putInt(id.toString(),entry.getValue().cash);
        }
        return balances;
    }

    // Teammates advance together, including players who saved on a timeout.
    static void lossLevels(CompoundTag tag,Map<UUID,Boolean> teams) {
        for(var side:teams.entrySet()) {
            String key=side.getValue()?"tLoss":"ctLoss";
            if(tag.contains(key)) continue;
            var wallet=state().accounts.get(side.getKey());
            if(wallet!=null) tag.putInt(key,wallet.lossLevel());
        }
    }

    static void balance(UUID id,CompoundTag tag) {
        var w=state().accounts.get(id);
        if(w!=null) tag.putInt("cash",w.cash);
        var vest=state().armor.get(id);
        if(vest!=null) {
            tag.putInt("armor",vest.points);
            tag.putBoolean("helmet",vest.helmet);
        }
    }
    static int credit(UUID id,int amount) {
        var wallet=state().accounts.get(id);
        if(wallet==null) return 0;
        int before=wallet.cash;
        wallet.credit(amount);
        return wallet.cash-before;
    }
    static void finish(UUID id,boolean won,RoundClock.Outcome result,boolean t,boolean alive,int ctKills) {
        state().accounts.get(id).finish(won,result,t,alive,ctKills);
    }
    static boolean issued(ItemStack s) {
        return s.hasTag() && s.getTag().hasUUID(MARK);
    }
    private static int purchaseSlot(ServerPlayer p,Product product) {
        int same=matchingSlot(p,product.item);
        return same>=0 ? same : p.getInventory().getFreeSlot();
    }
    static boolean stale(ItemStack stack) {
        return stack.hasTag() && stack.getTag().hasUUID(MARK) && !stack.getTag().getUUID(MARK).equals(state().half);
    }
    static void clear(ServerLevel level) {
        var roomState=state();
        roomState.lastSent.clear();
        roomState.half=null;
        RoundLoot.purgeShop();
        if (level!=null) for (var p:level.players()) if(roomState.accounts.containsKey(p.getUUID())) {
            RoundLoot.purge(p);
            if (roomState.accounts.containsKey(p.getUUID())) ArenaPackets.send(p,new ArenaPackets.Store(new CompoundTag()));
        }
        roomState.equipped.clear();
        roomState.bots.clear();
        KnifeCombat.clear();
        roomState.armor.clear();
        roomState.accounts.clear();
        roomState.catalogData=null;
        roomState.presets.clear();
        roomState.products.clear();
        roomState.sidearms.clear();
    }
    private static final List<String> GROUPS=List.of("pistols","smgs","rifles");
    static String gunId(String key) {return key.contains(":")?key:"tacz:"+key;}
    static int killReward(String weapon) {
        return state().catalogData==null?Wallet.reward(weapon):state().catalogData.reward(weapon);
    }
    private static List<String> lineup(ServerPlayer p,String team,String group) {
        var keys=new LinkedHashSet<String>();
        var saved=MatchArchive.profile(p).getList("pixelstrike:"+team+"_"+group,Tag.TAG_STRING);
        var valid=state().products.stream().filter(v->v.group.equals(group) && (v.team.isEmpty() || v.team.equals(team)))
                .map(Product::key).toList();
        for(var entry:saved) {
            String key=CompetitiveGuns.migrate(entry.getAsString());
            if(valid.contains(key)) keys.add(key);
        }
        // Newly registered guns belong in the reserve pool until explicitly equipped.
        for(var key:valid) if(state().presets.containsKey(key)) keys.add(key);
        return new ArrayList<>(keys.stream().limit(5).toList());
    }
    private static CompoundTag details(Product v) {
        var entry=new CompoundTag();
        entry.putString("key",v.key);
        entry.putString("group",v.group);
        entry.putString("team",v.team);
        entry.putInt("price",v.price);
        entry.putInt("reward",killReward(gunId(v.key)));
        entry.putInt("reserve",MatchSupply.supply(v.item.getTag()).reserve());
        entry.put("stack",v.item.save(new CompoundTag()));
        return entry;
    }

    private static Product startingGun(ServerPlayer p,Pool pool) {
        var allowed=state().catalogData.starters(pool);
        String selected=CompetitiveGuns.migrate(MatchArchive.profile(p).getString("pixelstrike:start_"+pool.name()));
        Product first=null;
        for(var v:state().products) if(pool.accepts(v.team,v.group) && allowed.contains(v.key)) {
            if(v.key.equals(selected)) return v;
            if(first==null) first=v;
        }
        if(first!=null || !pool.pistol) return first;
        var fallback=findGun(pool.team.equals("T")?"glock_17":"m1911");
        return fallback!=null && pool.accepts(fallback.team,fallback.group)?fallback:null;
    }

    public static void starter(ServerPlayer p,String action,int code,String key) {
        var roomState=state();
        boolean admin=!action.equals("starter");
        if((admin && !p.hasPermissions(2)) || p.isRemoved() || RoundDemo.running() || code<0 || code>=4) return;
        ensureCatalog(p.serverLevel());
        var pool=Pool.values()[code];
        var allowed=roomState.catalogData.starters(pool);
        String pref="pixelstrike:start_"+pool.name();
        if(action.equals("startReset")) roomState.catalogData.resetStarter(pool);
        else if(action.equals("startManual")) roomState.catalogData.mode(pool,true,false);
        else if(!key.isEmpty()) {
            var gun=findGun(key);
            if(gun==null || !pool.accepts(gun.team,gun.group)) return;
            if(admin) {
                roomState.catalogData.mode(pool,true,false);
                roomState.catalogData.starter(pool,key,action.equals("startAllow"));
            }
            else if(allowed.contains(key)) MatchArchive.profile(p).putString(pref,key);
        }
        var selected=startingGun(p,pool);
        var tag=new CompoundTag();
        tag.putString("msg","loadout");
        tag.putString("group",admin?"startPool":"starter");
        tag.putInt("code",code);
        tag.putString("focus",key);
        tag.putBoolean("auto",roomState.catalogData.starters(pool).isEmpty());
        tag.putBoolean("manual",admin && !roomState.catalogData.choices(pool,true).isEmpty());
        tag.putBoolean("knifeTab",true);
        var items=new ListTag();
        for(var v:roomState.products) if(pool.accepts(v.team,v.group)) {
            boolean enabled=(admin?roomState.catalogData.choices(pool,true):allowed).contains(v.key);
            if(!admin && !enabled && v!=selected) continue;
            var entry=details(v);
            entry.putBoolean("allowed",admin?enabled:v==selected);
            items.add(entry);
        }
        tag.put("items",items);
        ArenaPackets.send(p,new ArenaPackets.Menu(tag));
    }

    private static boolean botSelected(Product gun,boolean t,GunCatalog catalog) {
        return (gun.team.isEmpty() || gun.team.equals(t?"T":"CT")) && catalog.botSelected(t,gun.key);
    }

    public static void botSummary(ServerLevel level,CompoundTag tag) {
        ensureCatalog(level);
        var roomState=state();
        var catalog=roomState.catalogData;
        int ct=0,t=0;
        for(var gun:roomState.products) if(GROUPS.contains(gun.group)) {
            if(botSelected(gun,false,catalog)) ct++;
            if(botSelected(gun,true,catalog)) t++;
        }
        tag.putBoolean("botBoard",true);
        tag.putBoolean("botAll",catalog.botAll());
        tag.putInt("botRevision",catalog.botRevision());
        tag.putInt("botCT",ct);
        tag.putInt("botT",t);
    }

    public static void botBoard(ServerPlayer p,String action,int slot,String key) {
        if(!p.hasPermissions(2) || p.isRemoved() || RoundDemo.running() || slot<0 || slot>1) return;
        ensureCatalog(p.serverLevel());
        var roomState=state();
        var catalog=roomState.catalogData;
        switch(action) {
            case "botBoard" -> {if(slot!=0 || !key.isEmpty()) return;}
            case "botAll" -> {
                if(!key.isEmpty()) return;
                catalog.botAll(slot==1);
            }
            case "botAdd","botDrop" -> {
                var gun=findGun(key);
                if(gun==null) return;
                var pool=Pool.of(slot==0,gun.group.equals("pistols"));
                if(!pool.accepts(gun.team,gun.group)) return;
                catalog.botSelect(pool,key,action.equals("botAdd"));
            }
            default -> {return;}
        }
        var tag=new CompoundTag();
        tag.putString("msg","loadout");
        tag.putString("group","botBoard");
        tag.putBoolean("all",catalog.botAll());
        tag.putInt("botRevision",catalog.botRevision());
        var items=new ListTag();
        for(var gun:roomState.products) if(GROUPS.contains(gun.group)) {
            var entry=details(gun);
            entry.putBoolean("ctSelected",botSelected(gun,false,catalog));
            entry.putBoolean("tSelected",botSelected(gun,true,catalog));
            items.add(entry);
        }
        tag.put("items",items);
        ArenaPackets.send(p,new ArenaPackets.Menu(tag));
    }

    // Older clients can still inspect the per-category rows, but their automatic/manual actions
    // have no team-wide equivalent and must not overwrite the shared board.
    public static void botPool(ServerPlayer p,String action,int code,String key) {
        var roomState=state();
        if(!p.hasPermissions(2) || p.isRemoved() || RoundDemo.running() || code<0 || code>=Pool.values().length) return;
        ensureCatalog(p.serverLevel());
        var pool=Pool.values()[code];
        var tag=new CompoundTag();
        tag.putString("msg","loadout");
        tag.putString("group","botPool");
        tag.putInt("code",code);
        tag.putString("focus",key);
        tag.putBoolean("auto",roomState.catalogData.botAll());
        var items=new ListTag();
        for(var v:roomState.products) if(pool.accepts(v.team,v.group)) {
            var entry=details(v);
            boolean selected=roomState.catalogData.botSelected(pool.team.equals("T"),v.key);
            if(selected) tag.putBoolean("manual",true);
            entry.putBoolean("allowed",selected);
            items.add(entry);
        }
        tag.put("items",items);
        ArenaPackets.send(p,new ArenaPackets.Menu(tag));
    }

    public static void loadout(ServerPlayer p,int code,String key) {
        if(RoundDemo.running() || code<0 || code>=60) return;
        ensureCatalog(p.serverLevel());
        if(!key.isEmpty()) equipSlot(p,code,key);
        showLoadout(p,code,"");
    }

    private static void equipSlot(ServerPlayer p,int code,String key) {
        String team=code>=30?"CT":"T",group=GROUPS.get(code%30/10);
        int slot=code%10;
        var active=lineup(p,team,group);
        if(slot<5 && slot<=active.size() && !active.contains(key) && state().products.stream().anyMatch(v->v.key.equals(key)
                && group.equals(v.group) && (v.team.isEmpty() || team.equals(v.team)))) {
            if(slot==active.size()) active.add(key);
            else active.set(slot,key);
            var list=new ListTag();
            active.forEach(k->list.add(StringTag.valueOf(k)));
            MatchArchive.profile(p).put("pixelstrike:"+team+"_"+group,list);
        }
    }

    /** The personal inventory needs both teams together. Send each clean product stack once. */
    public static void roomStock(ServerPlayer p,String action,int code,String key) {
        var roomState=state();
        if(p.isRemoved() || RoundDemo.running()) return;
        ensureCatalog(p.serverLevel());
        switch(action) {
            case "roomStock" -> { }
            case "roomSet" -> {
                if(code<0 || code>=60 || code%10>=5 || key.isEmpty()) return;
                equipSlot(p,code,key);
            }
            case "roomStart" -> {
                if(code<0 || code>=Pool.values().length) return;
                var pool=Pool.values()[code];
                var gun=findGun(key);
                if(gun!=null && pool.accepts(gun.team,gun.group) && roomState.catalogData.starters(pool).contains(key))
                    MatchArchive.profile(p).putString("pixelstrike:start_"+pool.name(),key);
            }
            case "roomKnife" -> {
                if(code!=0 && code!=1) return;
                KnifeLoadout.equip(p,code,key);
            }
            default -> {return;}
        }
        var tag=new CompoundTag();
        tag.putString("msg","loadout");
        tag.putString("group","roomStock");
        var items=new ListTag();
        var guns=new LinkedHashMap<String,CompoundTag>();
        for(var v:roomState.products) if(GROUPS.contains(v.group)) guns.put(v.key,details(v));
        for(String team:List.of("T","CT")) {
            for(String group:GROUPS) {
                var equipped=lineup(p,team,group);
                for(int i=0;i<equipped.size();i++) guns.get(equipped.get(i)).putByte(team,(byte)(i+1));
            }
            for(boolean pistol:new boolean[]{true,false}) {
                var pool=Pool.of(team.equals("T"),pistol);
                var selected=startingGun(p,pool);
                var choices=roomState.catalogData.starters(pool);
                for(var v:roomState.products) if(pool.accepts(v.team,v.group) && (v==selected || choices.contains(v.key)))
                    guns.get(v.key).putByte("start"+team,(byte)(v==selected?2:1));
            }
        }
        items.addAll(guns.values());
        tag.put("items",items);
        KnifeLoadout.stock(p,tag);
        MusicKit.selected(p).write(tag);
        ArenaPackets.send(p,new ArenaPackets.Menu(tag));
    }

    private static void editorData(ServerPlayer p,CompoundTag tag) {
        tag.putBoolean("editGuns",true);
        var held=heldGun(p);
        if(held!=null) {
            var candidate=details(held.product);
            candidate.putBoolean("new",findGun(held.product.key)==null);
            tag.put("heldGun",candidate);
        }
    }

    /** Server-wide registrations only. This view never reads or writes a player's lineup. */
    public static void gunAdmin(ServerPlayer p,String focus) {
        if(!p.hasPermissions(2) || RoundDemo.running() || p.isRemoved()) return;
        ensureCatalog(p.serverLevel());
        var tag=new CompoundTag();
        tag.putString("msg","loadout");
        tag.putString("group","gunAdmin");
        tag.putInt("code",ArenaPackets.GUN_ADMIN_CODE);
        tag.putString("focus",focus);
        editorData(p,tag);
        var items=new ListTag();
        for(var v:state().products) if(GROUPS.contains(v.group)) {
            var entry=details(v);
            entry.putBoolean("canRemove",true);
            items.add(entry);
        }
        tag.put("items",items);
        ArenaPackets.send(p,new ArenaPackets.Menu(tag));
    }

    private static void showLoadout(ServerPlayer p,int code,String focus) {
        String team=code>=30?"CT":"T",group=GROUPS.get(code%30/10);
        var active=lineup(p,team,group);
        var tag=new CompoundTag();
        tag.putString("msg","loadout");
        tag.putBoolean("knifeTab",true);
        tag.putInt("code",code);
        tag.putString("group",group);
        tag.putString("focus",focus);
        if(p.hasPermissions(2)) editorData(p,tag);
        var items=new ListTag();
        for(var v:state().products) if(group.equals(v.group) && (v.team.isEmpty() || team.equals(v.team))) {
            var entry=details(v);
            if(tag.getBoolean("editGuns")) entry.putBoolean("canRemove",true);
            entry.putInt("slot",active.indexOf(v.key));
            items.add(entry);
        }
        tag.put("items",items);
        ArenaPackets.send(p,new ArenaPackets.Menu(tag));
    }

    private static boolean onGunPage(Product gun,int code) {
        if(code==ArenaPackets.GUN_ADMIN_CODE) return true;
        String team=code>=30?"CT":"T",group=GROUPS.get(code%30/10);
        return group.equals(gun.group) && (gun.team.isEmpty() || team.equals(gun.team));
    }

    public static void removeGun(ServerPlayer p,int code,String key) {
        var roomState=state();
        if(!p.hasPermissions(2) || RoundDemo.running() || p.isRemoved()
                || code<0 || code>ArenaPackets.GUN_ADMIN_CODE || code%10>=5 || !GunCatalog.validKey(key)) return;
        ensureCatalog(p.serverLevel());
        var gun=findGun(key);
        if(gun!=null && onGunPage(gun,code) && roomState.catalogData.remove(key,true)) {
            roomState.products.remove(gun);
            roomState.equipped.clear();
            roomState.productRevision=roomState.catalogData.productRevision();
        }
        if(code==ArenaPackets.GUN_ADMIN_CODE) gunAdmin(p,"");
        else showLoadout(p,code,"");
    }

    // Adding always resolves the current main hand again. Editing can only target an existing entry.
    private static Product configure(ServerPlayer p,boolean adding,String expected,String team,int price,int reserve,Integer reward) {
        var roomState=state();
        if(!p.hasPermissions(2) || RoundDemo.running() || p.isRemoved()) return null;
        ensureCatalog(p.serverLevel());
        var held=adding?heldGun(p):null;
        if(adding && held==null) return null;
        var gun=adding?held.product:findGun(expected);
        if(gun==null || expected!=null && !gun.key.equals(expected)) return null;
        var prior=roomState.catalogData.entry(gun.key);
        var build=adding?held.build:prior==null?new CompoundTag():prior.build();
        var entry=new GunCatalog.Entry(gun.key,team,price,reserve,reward==null?killReward(gunId(gun.key)):reward,build);
        boolean restoring=roomState.catalogData.removed(gun.key);
        if(restoring && build.isEmpty() && roomState.presets.containsKey(gun.key) && gun.team.equals(team) && gun.price==price
                && MatchSupply.supply(gun.item.getTag()).reserve()==reserve && entry.reward()==killReward(gunId(gun.key))) {
            roomState.catalogData.restorePreset(gun.key);
        } else if(!roomState.catalogData.put(entry)) return null;
        // Rebuild to put a restored template back at its original position in the lineup.
        if(restoring) catalog(p.serverLevel());
        else {
            apply(entry,gun);
            roomState.productRevision=roomState.catalogData.productRevision();
        }
        return gun;
    }

    public static void editGun(ServerPlayer p,ArenaPackets.GunEdit edit) {
        if(!p.hasPermissions(2) || RoundDemo.running() || p.isRemoved()
                || edit.code()<0 || edit.code()>ArenaPackets.GUN_ADMIN_CODE) return;
        var gun=configure(p,edit.adding(),edit.key(),edit.team(),edit.price(),edit.reserve(),edit.reward());
        if(edit.code()==ArenaPackets.GUN_ADMIN_CODE) {
            gunAdmin(p,gun==null?"":gun.key);
            return;
        }
        if(gun==null) {
            showLoadout(p,edit.code(),"");
            return;
        }
        boolean ct=edit.team().equals("CT") || edit.team().isEmpty() && edit.code()>=30;
        showLoadout(p,(ct?30:0)+GROUPS.indexOf(gun.group)*10,gun.key);
    }

    public static int addHeld(ServerPlayer p,String team,int price,int reserve) {
        return addHeld(p,team,price,reserve,null);
    }
    public static int addHeld(ServerPlayer p,String team,int price,int reserve,Integer reward) {
        var gun=configure(p,true,null,team,price,reserve,reward);
        if(gun==null) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                    RoundDemo.running()?"pixelstrike.menu.live":"pixelstrike.guns.hold"));
            return 0;
        }
        var side=team.isEmpty()?net.minecraft.network.chat.Component.translatable("pixelstrike.guns.both")
                :net.minecraft.network.chat.Component.literal(team);
        p.sendSystemMessage(gun.item.getHoverName().copy().append("  ").append(side).append("  $"+price+"  ")
                .append(net.minecraft.network.chat.Component.translatable("pixelstrike.guns.reserve")).append(" "+reserve+"  ")
                .append(net.minecraft.network.chat.Component.translatable("pixelstrike.guns.reward")).append(" $"+killReward(gunId(gun.key))));
        return 1;
    }
    private static boolean allowed(ServerPlayer p,Product product) {
        if(product.group.equals("gear")) return RoundDemo.soloMode() || product.team.isEmpty() || product.team.equals(RoundDemo.team(p));
        return state().equipped.computeIfAbsent(p.getUUID(),id->{
            var selected=new HashSet<String>();
            String team=RoundDemo.soloMode()?"T":RoundDemo.team(p);
            for(String group:GROUPS) selected.addAll(lineup(p,team,group));
            return selected;
        }).contains(product.key);
    }
    static boolean sidearm(ItemStack stack) {
        if(!stack.hasTag()) return false;
        return state().sidearms.computeIfAbsent(stack.getTag().getString("GunId"),key -> {
            try {
                var id=ResourceLocation.tryParse(key);
                var index=gunIndex(id);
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
            return i>=0 && p.getInventory().getItem(i).hasTag() && gunId(product.key).equals(p.getInventory().getItem(i).getTag().getString("GunId"));
        }
        for (int i=0;i<p.getInventory().getContainerSize();i++) {
            var s=p.getInventory().getItem(i);
            if(product.item.getItem() instanceof UtilityItem && s.is(product.item.getItem())) return true;
            if (product.key.equals("kit") ? s.is(Items.SHEARS) :
                    s.is(product.item.getItem()) && s.hasTag() && gunId(product.key).equals(s.getTag().getString("GunId"))) return true;
        }
        return false;
    }
    public static void request(ServerPlayer p,boolean open,boolean drop,int index,String key) {
        var roomState=state();
        var wallet=roomState.accounts.get(p.getUUID());
        if (wallet==null || !RoundDemo.participant(p)) return;
        if (!open && !ObjectiveAction.busy(p) && index>=0 && index<roomState.products.size() && RoundDemo.buyTime(p)>0) {
            var product=roomState.products.get(index);
            int cost=price(p,product);
            if (!product.key.equals(key) || !allowed(p,product) || cost<=0 || wallet.cash<cost
                    || p.containerMenu!=p.inventoryMenu) { sync(p,false); return; }
            if(drop) {
                if(RoundLoot.gun(product.item) && RoundLoot.displace(p,issue(product))) {
                    wallet.credit(-cost);
                    BehaviorLog.event(p,"buy",product.key);
                    BehaviorLog.event(p,"drop",product.key);
                }
                sync(p,false);
                return;
            }
            int slot=purchaseSlot(p,product);
            if ((slot>=0 || protection(product)) && !owned(p,product)) {
                var a=roomState.armor.computeIfAbsent(p.getUUID(),id->new KitRules.Armor());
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
            if(s.getItem() instanceof UtilityItem utility) return utility.kind.key.equals(receipt.key())?i:-1;
            String gun=n.getString("GunId");
            if(!gunId(receipt.key()).equals(gun) || !RoundLoot.gun(s)) return -1;
            var supply=MatchSupply.supply(n);
            if(supply==null || n.getInt("GunCurrentAmmoCount")+(n.getBoolean("HasBulletInBarrel")?1:0)!=supply.size()
                    || n.getInt("DummyAmmo")!=supply.reserve()) return -1;
            return i;
        }
        return -1;
    }
    public static void refund(ServerPlayer p,int index,String key) {
        var roomState=state();
        var w=roomState.accounts.get(p.getUUID());
        if(w==null || !RoundDemo.participant(p)) return;
        boolean all=index==-1 && key.equals("all");
        if(RoundDemo.buyTime(p)>0 && !ObjectiveAction.busy(p) && !p.isUsingItem() && p.containerMenu==p.inventoryMenu
                && p.inventoryMenu.getCarried().isEmpty() && (all || (index>=0 && index<roomState.products.size()
                && roomState.products.get(index).key.equals(key) && allowed(p,roomState.products.get(index))))) {
            var a=roomState.armor.get(p.getUUID());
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
        var wallet=state().accounts.get(p.getUUID());
        var vest=state().armor.get(p.getUUID());
        if(wallet!=null) row.addProperty("cash",wallet.cash);
        row.addProperty("armor",vest==null?0:vest.points);
        row.addProperty("helmet",vest!=null && vest.helmet);
    }
    private static void countGear(CompoundTag counts,ItemStack stack) {
        if(stack.isEmpty()) return;
        String key=stack.getItem() instanceof UtilityItem utility ? utility.kind.key :
                stack.is(Items.SHEARS)?"kit":stack.hasTag()?stack.getTag().getString("GunId"):"";
        if(key.startsWith("tacz:")) key=key.substring(5);
        if(!key.isEmpty()) counts.putInt(key,counts.getInt(key)+1);
    }
    private static CompoundTag teammateGear(ServerPlayer p) {
        var counts=new CompoundTag();
        for(var id:state().accounts.keySet()) {
            if(!RoundDemo.livingAlly(p,id)) continue;
            var loadout=state().bots.get(id);
            if(loadout!=null) {
                countGear(counts,loadout.weapon());
                if(!loadout.primary().isEmpty()) countGear(counts,loadout.pistol());
                if(loadout.kit) counts.putInt("kit",counts.getInt("kit")+1);
                for(var kind:loadout.utilities) counts.putInt(kind.key,counts.getInt(kind.key)+1);
            } else {
                var mate=p.serverLevel().getServer().getPlayerList().getPlayer(id);
                if(mate==null || !mate.isAlive()) continue;
                for(var stack:mate.getInventory().items) countGear(counts,stack);
                countGear(counts,mate.getOffhandItem());
            }
            var a=state().armor.get(id);
            if(a!=null && a.points>0) {
                String key=a.helmet?"full":"vest";
                counts.putInt(key,counts.getInt(key)+1);
            }
        }
        return counts;
    }
    // Key by connection, not UUID: reconnects must receive a fresh HUD snapshot.
    static void forget(ServerPlayer p) {state().lastSent.remove(p.connection);}
    static void syncAll(ServerLevel level) {
        for (var p:level.players()) if (RoundDemo.participant(p)) sync(p,false);
    }
    private static void sync(ServerPlayer p,boolean open) {
        var roomState=state();
        var tag=new CompoundTag();
        tag.putBoolean("paused",RoundDemo.paused());
        tag.putBoolean("canThrow",RoundDemo.botPlay() && RoundDemo.inPlay(p));
        tag.putInt("cash",roomState.accounts.get(p.getUUID()).cash);
        tag.put("board",RoundDemo.boardInfo(p));
        RoundDemo.report(p,tag);
        var access=RoundDemo.shopAccess(p);
        tag.putInt("ticks",access.ticks());
        if(access.ticks()>0) tag.putInt("buyTotal",Wallet.BUY_TICKS);
        tag.putBoolean("inBuyZone",access.inZone());
        // Check the server position on every open, even if the client's last snapshot is stale.
        open=open && access.inZone();
        tag.putString("team",RoundDemo.team(p));
        var a=roomState.armor.computeIfAbsent(p.getUUID(),id->new KitRules.Armor());
        tag.putInt("armor",a.points);
        tag.putBoolean("helmet",a.helmet);
        if(tag.getInt("ticks")>0) {
            tag.put("teammates",teammateGear(p));
            var refunds=new CompoundTag();
            boolean checkedArmor=false;
            for(var receipt:roomState.accounts.get(p.getUUID()).purchases) {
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
        if(!open && tag.getInt("ticks")==0) {
            sendState(p,tag,false);
            return;
        }
        var unavailable=new CompoundTag();
        int blocked=0;
        var list=new ListTag();
        for (int i=0;i<roomState.products.size();i++) {
            var product=roomState.products.get(i);
            if (!allowed(p,product)) continue;
            if ((!protection(product) && purchaseSlot(p,product)<0) || owned(p,product)) { unavailable.putBoolean(product.key,true); if(i<32) blocked|=1<<i; }
            if (protection(product)) tag.putInt(product.key,price(p,product));
            if (!open) continue;
            var n=new CompoundTag();
            n.putInt("index",i);
            n.putString("key",product.key);
            n.putString("group",product.group);
            n.putBoolean("gun",RoundLoot.gun(product.item));
            n.putInt("price",product.price);
            n.put("stack",product.item.save(new CompoundTag()));
            list.add(n);
        }
        if (open) tag.put("items",list);
        tag.putInt("blocked",blocked);
        tag.put("unavailable",unavailable);
        sendState(p,tag,open);
    }

    private static void sendState(ServerPlayer p,CompoundTag tag,boolean open) {
        if(open) forget(p);
        else if(!state().lastSent.computeIfAbsent(p.connection,k->new HudSnapshot()).due(
                tag,tag.getCompound("board"),p.level().getGameTime(),ArenaPackets.compact(p),false)) return;
        ArenaPackets.send(p,new ArenaPackets.Store(tag));
    }
}
