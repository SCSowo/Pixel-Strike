package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID)
public final class RoundLoot {
    private static final TagKey<Item> GUN=tag("guns"), UTILITY=tag("utilities");
    private static final TagKey<Item> KNIVES=tag("knives"), STARTING_KNIVES=tag("starting_knives");

    // TaCZ gun packs share an item ID. Opt in individual stacks, never the entire gun registry entry.
    private static boolean knifeStack(ItemStack s) {
        return s.hasTag() && s.getTag().getBoolean("pixelstrike:knife");
    }
    public static boolean gun(ItemStack stack) { return stack.is(GUN) && !knifeStack(stack); }
    static boolean matchKnife(ItemStack s) {
        return knifeStack(s) || (!s.is(GUN) && (s.is(Items.IRON_SWORD) || s.is(KNIVES) || s.is(STARTING_KNIVES)));
    }
    static boolean blade(ItemStack s) { return matchKnife(s) || s.getItem() instanceof SwordItem; }

    static boolean knifeCandidate(ItemStack s) {
        return !s.isEmpty() && !s.is(PixelStrikeItems.C4.get()) && !s.is(Items.SHEARS)
                && !s.is(UTILITY) && !(s.getItem() instanceof UtilityItem) && !gun(s);
    }

    static ItemStack startingKnife() {
        for(var holder:net.minecraft.core.registries.BuiltInRegistries.ITEM.getTagOrEmpty(STARTING_KNIVES)) {
            var item=holder.value().getDefaultInstance();
            if(!item.isEmpty() && matchKnife(item)) return item.copyWithCount(1);
        }
        return new ItemStack(Items.IRON_SWORD);
    }

    public static boolean resultEquipment(ItemStack stack) {
        return gun(stack) || stack.is(UTILITY) || stack.is(Items.SHEARS);
    }

    // Zero-based slots shared with the spectator view of a bot's loadout.
    static final int PRIMARY_SLOT=0, PISTOL_SLOT=1, KNIFE_SLOT=2, OBJECTIVE_SLOT=3, FIRST_UTILITY=4, FREE_SLOT=8;

    private static int category(ItemStack s,boolean kitSlot) {
        if(s.isEmpty()) return -1;
        if(current(s)) return OBJECTIVE_SLOT;
        if(s.is(Items.SHEARS)) return kitSlot?OBJECTIVE_SLOT:FIRST_UTILITY;
        if(gun(s)) return Shop.sidearm(s)?PISTOL_SLOT:PRIMARY_SLOT;
        if(blade(s)) return KNIFE_SLOT;
        return s.is(UTILITY) ? FIRST_UTILITY : -1;
    }
    // Move whole stacks only. Never discard personal items to make room.
    static void arrange(ServerPlayer p) {
        var inv=p.getInventory();
        var items=inv.items;
        // Solo practice can have both objectives. The bomb takes priority until planted.
        boolean kitSlot=!RoundDemo.attacker(p) || RoundDemo.soloMode() && !carries(p);
        if(category(inv.offhand.get(0),kitSlot)==OBJECTIVE_SLOT && category(items.get(OBJECTIVE_SLOT),kitSlot)!=OBJECTIVE_SLOT) {
            inv.offhand.set(0,items.set(OBJECTIVE_SLOT,inv.offhand.get(0)));
            inv.setChanged();
        }
        // An equipped match knife takes slot 3 even when a personal sword is already there.
        for(int i=0;i<items.size();i++) {
            var stack=items.get(i);
            if(Shop.issued(stack) && matchKnife(stack)) {
                if(i!=KNIFE_SLOT) {
                    Collections.swap(items,KNIFE_SLOT,i);
                    inv.setChanged();
                }
                break;
            }
        }
        for(int dst=0;dst<FREE_SLOT;dst++) {
            int wanted=Math.min(dst,FIRST_UTILITY);
            if(category(items.get(dst),kitSlot)==wanted) continue;
            int src=-1,empty=-1;
            for(int i=0;i<items.size();i++) {
                if(i>=FREE_SLOT && items.get(i).isEmpty()) empty=i;
                int kind=category(items.get(i),kitSlot);
                if(i==dst || (i<dst && kind==Math.min(i,FIRST_UTILITY))) continue;
                if(kind==wanted) { src=i; break; }
            }
            if(src<0 && !items.get(dst).isEmpty()) src=empty;
            if(src>=0) {
                Collections.swap(items,dst,src);
                inv.setChanged();
            }
        }
    }

    private static TagKey<Item> tag(String key) {
        return TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID,key));
    }
    private static final String TOKEN="pixelstrike:round", RETURN="pixelstrike:return", MANUAL="pixelstrike:manual";
    private record Death(Map<Integer,ItemStack> slots,DropRules.Selection choice) {}
    static final class State {
        final Map<UUID,Death> deaths=new HashMap<>();
        final Map<ItemEntity,Vec3> moving=new HashMap<>();
        UUID floorRound,token,initialHolder;
        ItemEntity picking;
        ServerLevel world;
        long giveNoticeAt;
        ItemStack pending=ItemStack.EMPTY;
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    private static final String DROPPER="pixelstrike:dropper";
    private static final String FLOOR="pixelstrike:floor_round";

    public static boolean temporary(ItemStack s) {
        return s.is(PixelStrikeItems.C4.get()) && s.hasTag() && s.getTag().hasUUID(TOKEN);
    }
    public static boolean current(ItemStack s) {
        return state().token!=null && temporary(s) && state().token.equals(s.getTag().getUUID(TOKEN));
    }
    private static int slot(ServerPlayer p) {
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++) if(current(inv.getItem(i))) return i;
        return -1;
    }
    public static boolean carries(ServerPlayer p) { return slot(p)>=0; }

    static ItemEntity onFloor() {
        for(var e:state().moving.keySet()) if(e.isAlive() && current(e.getItem())) return e;
        return null;
    }
    static ItemEntity upgrade(Guards.Guard bot) {
        ItemEntity best=null;
        double score=0;
        for(var e:state().moving.keySet()) {
            double value=bot.upgradeScore(e);
            if(value>score && bot.hasLineOfSight(e)) {best=e;score=value;}
        }
        return best;
    }
    static void dropGun(net.minecraft.world.entity.LivingEntity bot,ItemStack gun) {
        var roomState=state();
        if(roomState.world==null || gun.isEmpty() || !gun(gun)) return;
        var item=new ItemEntity(roomState.world,bot.getX(),bot.getY()+.6,bot.getZ(),gun.copy());
        item.getPersistentData().putUUID(FLOOR,roomState.floorRound);
        item.getPersistentData().putBoolean(MANUAL,true);
        item.setNeverPickUp();
        roomState.world.addFreshEntity(item);
    }
    static void dropBot(net.minecraft.world.entity.LivingEntity g,ItemStack pack) {
        var item=new ItemEntity(state().world,g.getX(),g.getY()+.4,g.getZ(),pack);
        item.setNoPickUpDelay();
        item.setInvulnerable(true);
        item.setUnlimitedLifetime();
        item.getPersistentData().putUUID(FLOOR,state().floorRound);
        item.getPersistentData().putLong("pixelstrike:safe",g.blockPosition().asLong());
        if(state().world.addFreshEntity(item)) dropped(g.getName().getString());
    }
    static void issuePending(ServerPlayer p) {
        var roomState=state();
        if(!RoundDemo.attacker(p) || !current(roomState.pending)) return;
        var stack=roomState.pending;
        roomState.pending=ItemStack.EMPTY;
        if(p.getInventory().add(stack)) {
            roomState.initialHolder=p.getUUID();
            arrange(p);
        }
        else spawn(p,stack);
    }

    static void start(ServerLevel level) {
        var roomState=state();
        consume();
        clearFloor();
        roomState.floorRound=UUID.randomUUID();
        roomState.world=level;
        if(RoundDemo.ffa()) return;
        roomState.giveNoticeAt=roomState.world.getGameTime()+RoundClock.PREP+26;
        var attackers=new ArrayList<>(roomState.world.players().stream().filter(RoundDemo::attacker).toList());

        roomState.token=UUID.randomUUID();
        var stack=new ItemStack(PixelStrikeItems.C4.get());
        stack.getOrCreateTag().putUUID(TOKEN,roomState.token);
        if(attackers.isEmpty()) { if(!Guards.issue(stack)) roomState.pending=stack; return; }
        Collections.shuffle(attackers);
        for (var p:attackers) {
            if(p.getInventory().getFreeSlot()<0) continue;
            if (p.getInventory().add(stack)) {
                roomState.initialHolder=p.getUUID();
                arrange(p);
                return;
            }
        }
        spawn(attackers.get(0),stack);
    }

    public static void purge(ServerPlayer p) {
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++) {
            var s=inv.getItem(i);
            Shop.restoreSupply(s);
            if (Shop.stale(s) || temporary(s) && !current(s)) inv.removeItemNoUpdate(i);
        }
        var cursor=p.containerMenu.getCarried();
        Shop.restoreSupply(cursor);
        if (Shop.stale(cursor) || temporary(cursor) && !current(cursor)) p.containerMenu.setCarried(ItemStack.EMPTY);
    }
    static void consume() {
        var roomState=state();
        roomState.pending=ItemStack.EMPTY;
        roomState.initialHolder=null;
        roomState.token=null;
        if(roomState.world!=null) for(var p:roomState.world.players()) purge(p);
        for(var item:roomState.moving.keySet()) if(temporary(item.getItem())) item.discard();
    }
    static void purgeShop() {
        for (var e:state().moving.keySet()) if (Shop.stale(e.getItem())) e.discard();
    }
    private static void clearFloor() {
        state().floorRound=null;
        for (var item:state().moving.keySet()) if (item.isAlive()) item.discard();
        state().moving.clear();
    }
    static void clear() {
        consume();
        clearFloor();
        state().deaths.clear();
        state().world=null;
    }

    private static Component ui(String key,Object... args) {
        return Component.translatable("pixelstrike.ui."+key,args);
    }
    private static void notifyBomb(ServerPlayer p,Component title,boolean holder) {
        Component detail=holder ? Component.translatable("pixelstrike.hint.drop",Component.keybind("key.drop"))
                : Component.empty();
        new io.github.scsowo.pixelstrike.network.ObjectivePackets.Notice(title,detail,holder ? 44 : 34,
                io.github.scsowo.pixelstrike.network.ObjectivePackets.Kind.OBJECTIVE,
                io.github.scsowo.pixelstrike.network.ObjectivePackets.Team.T,null).send(p);
    }
    private static void dropped(String name) {
        for (var teammate:state().world.players()) if (RoundDemo.attacker(teammate))
            notifyBomb(teammate,ui("drop",name),false);
    }

    private static void launch(ServerPlayer p,ItemEntity e) {
        e.getPersistentData().putUUID(FLOOR,state().floorRound);
        boolean bomb=current(e.getItem());
        if(bomb) {
            e.setNoPickUpDelay();
            e.setInvulnerable(true);
            e.setUnlimitedLifetime();
            e.getPersistentData().putLong("pixelstrike:safe",p.blockPosition().asLong());
            dropped(p.getGameProfile().getName());
        } else {
            e.getPersistentData().putBoolean(MANUAL,true);
            e.setNeverPickUp();
        }
        Vec3 motion=p.getDeltaMovement().scale(0.55).add(p.getLookAngle().multiply(.17,0,.17))
                .add((p.getRandom().nextDouble()-.5)*.22,.19,(p.getRandom().nextDouble()-.5)*.22);
        e.setDeltaMovement(motion);
        e.hasImpulse=true;
        state().moving.put(e,motion);
    }

    static boolean displace(ServerPlayer p,ItemStack old) {
        var e=new ItemEntity(state().world,p.getX(),p.getY()+.75,p.getZ(),old.copy());
        launch(p,e);
        if(state().world.addFreshEntity(e)) return true;
        state().moving.remove(e);
        return false;
    }
    private static void spawn(ServerPlayer p,ItemStack s) {
        var e=new ItemEntity(state().world,p.getX(),p.getY()+.75,p.getZ(),s);
        launch(p,e);
        if(!state().world.addFreshEntity(e)) {
            state().moving.remove(e);
            if (!p.getInventory().add(s)) store(p,-1,s);
        }
    }

    public static void disconnect(ServerPlayer p) {
        if(state().world==null) return;
        if(current(p.containerMenu.getCarried())) {
            var held=p.containerMenu.getCarried();
            p.containerMenu.setCarried(ItemStack.EMPTY);
            spawn(p,held);
        }
        int i=slot(p);
        if(i<0) return;
        var s=p.getInventory().removeItemNoUpdate(i);
        if(p.serverLevel()==state().world) spawn(p,s);
        else {
            var ally=state().world.players().stream().filter(a->a!=p && RoundDemo.attacker(a) && RoundDemo.inPlay(a)).findFirst();
            if(ally.isPresent()) spawn(ally.get(),s);
        }
    }

    // Before vanilla empties the inventory, remember which slots were selected. No items move here.
    public static void snapshot(ServerPlayer p) {
        if (state().world!=p.serverLevel() || !RoundDemo.inPlay(p)) return;
        var inv=p.getInventory();
        var guns=new ArrayList<Integer>();
        var tools=new ArrayList<Integer>();
        var slots=new LinkedHashMap<Integer,ItemStack>();
        for(int i=0;i<inv.getContainerSize();i++) {
            var s=inv.getItem(i);
            if(s.isEmpty()) continue;
            slots.put(i,s.copy());
            if(gun(s)) { if(Shop.sidearm(s)) guns.add(i); else guns.add(0,i); }
            else if(s.is(UTILITY)) tools.add(i);
        }
        state().deaths.put(p.getUUID(),new Death(slots,DropRules.select(guns,tools,inv.selected,40,p.getRandom()::nextInt)));
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void loot(LivingDropsEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(!(event.getEntity() instanceof ServerPlayer p)) return;
            var death=state().deaths.remove(p.getUUID());
            if(death==null || state().world!=p.serverLevel()) return;
            var drops=event.getDrops();
            var approved=new ArrayList<ItemEntity>();
            for(var entry:death.slots.entrySet()) {
                int i=entry.getKey();
                var stack=entry.getValue();
                boolean bomb=current(stack);
                int count=bomb || stack.is(Items.SHEARS) || i==death.choice.gun() || i==death.choice.utility() ? 1 : 0;
                var kept=p.getInventory().getItem(i);
                if (ItemStack.matches(kept,stack)) {
                    if(count==0 && Shop.issued(stack)) p.getInventory().removeItemNoUpdate(i);
                    if(count>0) {
                        var item=p.getInventory().removeItem(i,1);
                        approved.add(new ItemEntity(state().world,p.getX(),p.getY()+.75,p.getZ(),item));
                    }
                    continue;
                }
                var it=drops.iterator();
                while(it.hasNext()) {
                    var entity=it.next();
                    if(!ItemStack.matches(entity.getItem(),stack)) continue;
                    it.remove();
                    var actual=entity.getItem();
                    if(count>0) approved.add(new ItemEntity(state().world,p.getX(),p.getY()+.75,p.getZ(),actual.split(1)));
                    if(!actual.isEmpty() && !Shop.issued(actual)) store(p,i,actual);
                    break;
                }
            }
            for (var e:approved) {
                launch(p,e);
                drops.add(e);
            }
        }
    }

    // Preserve the original slot and NBT, including rifles stored by older versions.
    private static final String RIFLES="pixelstrike:stored_rifles";
    static void storeRifle(ServerPlayer p,int slot) {
        store(p,slot,p.getInventory().getItem(slot),RIFLES);
        p.getInventory().setItem(slot,ItemStack.EMPTY);
    }

    private static void store(ServerPlayer p,int slot,ItemStack stack) {
        store(p,slot,stack,RETURN);
    }
    private static void store(ServerPlayer p,int slot,ItemStack stack,String key) {
        var data=p.getPersistentData();
        var persist=data.getCompound(Player.PERSISTED_NBT_TAG);
        var items=persist.getList(key,Tag.TAG_COMPOUND);
        var tag=stack.save(new CompoundTag());
        tag.putInt("slot",slot);
        items.add(tag);
        persist.put(key,items);
        data.put(Player.PERSISTED_NBT_TAG,persist);
    }
    private static final String LOCKER="pixelstrike:locker";
    private static final String OVERFLOW="pixelstrike:locker_overflow";

    static void stash(ServerPlayer p) {
        var root=p.getPersistentData();
        var data=root.getCompound(Player.PERSISTED_NBT_TAG);
        if(data.contains(LOCKER)) return;
        p.stopUsingItem();
        var inv=p.getInventory();
        var locker=new CompoundTag();
        p.getFoodData().addAdditionalSaveData(locker);
        locker.putInt("selected",inv.selected);
        locker.put("inventory",inv.save(new ListTag()));
        locker.put("cursor",p.containerMenu.getCarried().save(new CompoundTag()));
        data.put(LOCKER,locker);
        root.put(Player.PERSISTED_NBT_TAG,data);
        p.containerMenu.setCarried(ItemStack.EMPTY);
        inv.clearContent();
        p.closeContainer();
        // Closing the crafting grid can return ingredients to the cleared inventory.
        locker.put("extra",inv.save(new ListTag()));
        inv.clearContent();
        p.inventoryMenu.broadcastChanges();
    }

    static void unlock(ServerPlayer p) {
        if(!p.isAlive()) return;
        var data=p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if(data.contains(RIFLES)) {
            returnStored(p,data,RIFLES);
            p.inventoryMenu.broadcastChanges();
        }
        if(!data.contains(LOCKER)) {
            returnOverflow(p);
            return;
        }
        var locker=data.getCompound(LOCKER);
        var inv=p.getInventory();
        p.stopUsingItem();
        purge(p);
        var extra=new ArrayList<ItemStack>();
        // Closing a menu with a full inventory may drop its cursor or crafting grid in the instance.
        extra.add(p.containerMenu.getCarried());
        p.containerMenu.setCarried(ItemStack.EMPTY);
        for(int i=0;i<inv.getContainerSize();i++) if(!inv.getItem(i).isEmpty()) extra.add(inv.removeItemNoUpdate(i));
        p.closeContainer();
        purge(p);
        for(int i=0;i<inv.getContainerSize();i++) if(!inv.getItem(i).isEmpty()) extra.add(inv.getItem(i));
        for(var n:locker.getList("extra",Tag.TAG_COMPOUND)) extra.add(ItemStack.of((CompoundTag)n));
        extra.add(ItemStack.of(locker.getCompound("cursor")));
        inv.load(locker.getList("inventory",Tag.TAG_COMPOUND));
        inv.selected=locker.getInt("selected");
        if(locker.contains("foodLevel")) p.getFoodData().readAdditionalSaveData(locker);
        data.remove(LOCKER);
        for(var s:extra) giveOrDefer(p,s);
        returnOverflow(p);
        p.inventoryMenu.broadcastChanges();
    }

    // Inventory.add silently consumes the remainder for creative players. Offer only what fits.
    private static void insert(ServerPlayer p,ItemStack stack) {
        var inv=p.getInventory();
        while(!stack.isEmpty()) {
            int slot=inv.getSlotWithRemainingSpace(stack);
            if(slot<0) slot=inv.getFreeSlot();
            if(slot<0) return;
            int room=Math.min(stack.getMaxStackSize(),inv.getMaxStackSize())-inv.getItem(slot).getCount();
            if(room<=0) return;
            inv.add(slot,stack.split(room));
        }
    }

    private static void giveOrDefer(ServerPlayer p,ItemStack stack) {
        insert(p,stack);
        if(!stack.isEmpty()) store(p,-1,stack,OVERFLOW);
    }

    // Rooms.finished discards all remaining item entities in the instance. Deliver the excess
    // after the return teleport, or on a later login if the teleport or item spawn failed.
    static void returnOverflow(ServerPlayer p) {
        var level=p.serverLevel();
        if(!p.isAlive() || Rooms.instance(level)) return;
        var data=p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if(data.contains(LOCKER) || !data.contains(OVERFLOW)) return;
        var pending=data.getList(OVERFLOW,Tag.TAG_COMPOUND);
        data.remove(OVERFLOW);
        for(var n:pending) {
            var stack=ItemStack.of((CompoundTag)n);
            insert(p,stack);
            if(stack.isEmpty()) continue;
            var drop=new ItemEntity(level,p.getX(),p.getY()+.25,p.getZ(),stack.copy(),0,0,0);
            drop.setTarget(p.getUUID());
            drop.setNoPickUpDelay();
            if(!level.addFreshEntity(drop)) store(p,-1,stack,OVERFLOW);
        }
        p.inventoryMenu.broadcastChanges();
    }

    private static void returnStored(ServerPlayer p,CompoundTag data,String key) {
        var list=data.getList(key,Tag.TAG_COMPOUND);
        data.remove(key);
        for(int i=0;i<list.size();i++) {
            var tag=list.getCompound(i);
            int index=tag.getInt("slot");
            var s=ItemStack.of(tag);
            if(s.isEmpty()) continue;
            if(index>=0 && index<p.getInventory().getContainerSize() && p.getInventory().getItem(index).isEmpty())
                p.getInventory().setItem(index,s);
            else if(temporary(s) || Shop.issued(s)) {
                if(!p.getInventory().add(s)) p.drop(s,false);
            } else giveOrDefer(p,s);
        }
    }

    public static void restore(ServerPlayer p) {
        if(!p.isAlive()) return;
        returnStored(p,p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG),RETURN);
        purge(p);
        if(!RoundDemo.participant(p)) unlock(p);
        else if(RoundDemo.eliminated(p)) {
            var inv=p.getInventory();
            for(int i=0;i<inv.getContainerSize();i++)
                if(Shop.issued(inv.getItem(i))) inv.removeItemNoUpdate(i);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void toss(ItemTossEvent event) {
        try(var roomBinding=Rooms.bind(event.getPlayer())) {
            if(!(event.getPlayer() instanceof ServerPlayer p) || state().world!=p.serverLevel() ||
                    !RoundDemo.participant(p)) return;
            var item=event.getEntity();
            if ((RoundDemo.ffa() || RoundDemo.paused()) && p.getInventory().getFreeSlot()>=0) {
                p.getInventory().setItem(p.getInventory().getFreeSlot(),item.getItem());
                event.setCanceled(true);
                return;
            }
            if(temporary(item.getItem()) && !current(item.getItem())) return;
            MatchSupply.tick(item.getItem());
            if (current(item.getItem())) item.getPersistentData().putUUID(DROPPER,p.getUUID());
            BehaviorLog.event(p,"drop",BehaviorLog.item(item.getItem()));
            launch(p,item);
        }
    }

    private static boolean blockedKit(ServerPlayer p,ItemStack stack) {
        if(!stack.is(Items.SHEARS) || !RoundDemo.participant(p)) return false;
        if(!RoundDemo.soloMode() && RoundDemo.attacker(p)) return true;
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++) if(inv.getItem(i).is(Items.SHEARS)) return true;
        return false;
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void touch(EntityItemPickupEvent e) {
        try(var roomBinding=Rooms.bind(e.getEntity())) {
            if(!(e.getEntity() instanceof ServerPlayer p)) return;
            ItemEntity item=e.getItem();
            if(blockedKit(p,item.getItem()) || RoundDemo.participant(p) && CompetitiveGuns.retired(item.getItem())) {
                e.setCanceled(true);
                return;
            }
            if(RoundDemo.participant(p) && !item.getPersistentData().hasUUID(FLOOR) && !current(item.getItem())) {
                e.setCanceled(true); return;
            }
            if (Shop.stale(item.getItem()) || RoundDemo.paused() && RoundDemo.participant(p)) { e.setCanceled(true); return; }
            if(temporary(item.getItem())) {
                var data=item.getPersistentData();
                if(state().picking!=item && data.hasUUID(DROPPER) && data.getUUID(DROPPER).equals(p.getUUID())) {
                    e.setCanceled(true);
                    return;
                }
                if(!current(item.getItem()) || !DropRules.autoPickup(RoundDemo.inPlay(p) && !RoundDemo.resultPhase() && p.isAlive()
                        && !p.isSpectator() && p.getInventory().getFreeSlot()>=0,RoundDemo.attacker(p),
                        carries(p),DemoC4.isActive())) e.setCanceled(true);
            } else if(item.getPersistentData().getBoolean(MANUAL) && state().picking!=item) e.setCanceled(true);
        }
    }
    @SubscribeEvent
    public static void picked(PlayerEvent.ItemPickupEvent e) {
        try(var roomBinding=Rooms.bind(e.getEntity())) {
            if(e.getEntity() instanceof ServerPlayer p && !e.getStack().isEmpty()) BehaviorLog.event(p,"pickup",BehaviorLog.item(e.getStack()));
            if(e.getEntity() instanceof ServerPlayer p && RoundDemo.participant(p)) arrange(p);
            if(e.getEntity() instanceof ServerPlayer p && current(e.getStack()))
                recovered(p,p.getGameProfile().getName());
        }
    }

    static void recovered(ServerPlayer holder,String name) {
        for(var teammate:state().world.players()) if(RoundDemo.attacker(teammate))
            notifyBomb(teammate,teammate==holder?ui("got"):ui("pickup_team",name),teammate==holder);
    }

    public static void pickup(ServerPlayer p,int id) {
        var roomState=state();
        if(roomState.world!=p.serverLevel() || p.isUsingItem() || p.containerMenu!=p.inventoryMenu ||
                !(roomState.world.getEntity(id) instanceof ItemEntity item) || !item.isAlive()
                || !roomState.moving.containsKey(item)) return;
        boolean bomb=current(item.getItem());
        if(bomb) {
            if(!RoundDemo.attacker(p) || DemoC4.isActive() || carries(p)) return;
        } else if(!item.getPersistentData().getBoolean(MANUAL)) return;
        if (!RoundDemo.canTakeLoot(p,resultEquipment(item.getItem())) || Shop.stale(item.getItem())
                || blockedKit(p,item.getItem()) || CompetitiveGuns.retired(item.getItem())) return;
        Vec3 eye=p.getEyePosition();
        var box=item.getBoundingBox().inflate(.24);
        var hit=box.clip(eye,eye.add(p.getLookAngle().scale(3.5)));
        if(hit.isEmpty() || roomState.world.clip(new ClipContext(eye,hit.get(),ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,p)).getType()!=HitResult.Type.MISS) return;
        if(gun(item.getItem())) {
            swapGun(p,item);
            return;
        }
        if(p.getInventory().getFreeSlot()<0 && p.getInventory().getSlotWithRemainingSpace(item.getItem())<0) return;
        roomState.picking=item;
        try {
            item.setNoPickUpDelay();
            item.playerTouch(p);
        } finally {
            roomState.picking=null;
            if(!bomb && item.isAlive()) item.setNeverPickUp();
        }
    }

    private static void swapGun(ServerPlayer p,ItemEntity target) {
        var roomState=state();
        var incoming=target.getItem();
        if(incoming.getCount()!=1) return;
        var inv=p.getInventory();
        int slot=Shop.matchingSlot(p,incoming);
        if(slot<0) slot=inv.getFreeSlot();
        if(slot<0) return;
        var old=inv.getItem(slot);
        if(!old.isEmpty()) {
            // Spawn a fresh entity so another player's stale pickup packet cannot swap back.
            var replacement=new ItemEntity(roomState.world,target.getX(),target.getY(),target.getZ(),old.copy());
            launch(p,replacement);
            if(!roomState.world.addFreshEntity(replacement)) {
                roomState.moving.remove(replacement);
                return;
            }
        }
        BehaviorLog.event(p,"pickup",BehaviorLog.item(incoming));
        inv.setItem(slot,incoming.copy());
        roomState.moving.remove(target);
        p.take(target,1);
        target.discard();
        inv.setChanged();
        arrange(p);
        p.inventoryMenu.broadcastChanges();
    }

    // A chunk may unload between the toss and the end of the match.
    @SubscribeEvent
    public static void rejoin(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(event.getLevel().isClientSide() || !(event.getEntity() instanceof ItemEntity item)) return;
            Shop.used(item.getItem());
            var data=item.getPersistentData();
            if (data.hasUUID(FLOOR) && !data.getUUID(FLOOR).equals(state().floorRound)) {
                event.setCanceled(true);
                return;
            }
            if(Shop.stale(item.getItem()) || temporary(item.getItem()) && !current(item.getItem())) { event.setCanceled(true); return; }
            if(item.getPersistentData().getBoolean(MANUAL) || current(item.getItem())) {
                if(event.getLevel()==state().world) state().moving.put(item,item.getDeltaMovement());
                else {
                    item.getPersistentData().remove(MANUAL);
                    item.setNoPickUpDelay();
                }
            }
        }
    }

    public static boolean physical(ItemStack stack) {
        return resultEquipment(stack) || temporary(stack);
    }

    // Only tracked match equipment responds. Block cover stops the impulse.
    public static void impulse(ServerLevel level,Vec3 origin,double radius,double strength) {
        if(state().world!=level || !(radius>0 && strength>0) || RoundDemo.paused()) return;
        for(var item:state().moving.keySet()) {
            if(!item.isAlive() || !physical(item.getItem())) continue;
            var to=item.position().add(0,.12,0);
            var delta=to.subtract(origin);
            double distance=delta.length();
            if(distance>=radius || level.clip(new ClipContext(origin,to,ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,item)).getType()!=HitResult.Type.MISS) continue;
            double force=Math.min(1.25,strength*(1-distance/radius));
            var push=new Vec3(delta.x,0,delta.z).normalize().scale(force).add(0,.32*force,0);
            item.setDeltaMovement(item.getDeltaMovement().add(push));
            item.hasImpulse=true;
            item.hurtMarked=true;
        }
    }

    public static int[] manualIds() {
        return state().moving.keySet().stream().filter(e -> e.isAlive() && !temporary(e.getItem()))
                .mapToInt(ItemEntity::getId).toArray();
    }
    public static void tick() {
        var roomState=state();
        roomState.deaths.clear();
        if(RoundDemo.paused()) { roomState.giveNoticeAt++; return; }
        if(roomState.initialHolder!=null && roomState.world!=null && roomState.world.getGameTime()%10==0) {
            var p=roomState.world.getServer().getPlayerList().getPlayer(roomState.initialHolder);
            // A fast win can precede this delayed spawn hint. Keep the MVP card visible.
            if(RoundDemo.resultPhase() || p==null || !carries(p)) roomState.initialHolder=null;
            else if(RoundDemo.inPlay(p) && roomState.world.getGameTime()>=roomState.giveNoticeAt) {
                notifyBomb(p,ui("have"),true);
                roomState.initialHolder=null;
            }
        }
        var iter=roomState.moving.entrySet().iterator();
        while(iter.hasNext()) {
            var entry=iter.next();
            var e=entry.getKey();
            if(!e.isAlive()) { iter.remove(); continue; }
            var data=e.getPersistentData();
            if(current(e.getItem())) {
                var pos=e.blockPosition();
                if(data.contains("pixelstrike:safe") && (!RoundDemo.arenaGlass(roomState.world,pos) || pos.getY()<=roomState.world.getMinBuildHeight())) {
                    var safe=net.minecraft.core.BlockPos.of(data.getLong("pixelstrike:safe"));
                    e.teleportTo(safe.getX()+.5,safe.getY()+.1,safe.getZ()+.5);
                    e.setDeltaMovement(Vec3.ZERO);
                    e.hasImpulse=true;
                } else if(e.onGround() && roomState.world.getBlockState(pos.below()).isSolid())
                    data.putLong("pixelstrike:safe",pos.asLong());
            }
            if(data.hasUUID(DROPPER)) {
                var owner=roomState.world.getServer().getPlayerList().getPlayer(data.getUUID(DROPPER));
                if(owner==null || owner.serverLevel()!=roomState.world || !owner.isAlive()
                        || (e.tickCount>=10 && !owner.getBoundingBox().inflate(1.1,2,1.1).intersects(e.getBoundingBox())))
                    data.remove(DROPPER);
            }
            Vec3 before=entry.getValue(),v=e.getDeltaMovement();
            if (e.horizontalCollision) {
                v=new Vec3(Math.abs(v.x)<.002 ? -before.x*.32 : v.x,v.y,
                        Math.abs(v.z)<.002 ? -before.z*.32 : v.z);
                e.setDeltaMovement(v);
                e.hasImpulse=true;
            }
            double bounce=DropRules.bounce(before.y);
            if(e.onGround() && bounce>0) {
                v=new Vec3(v.x*.76,bounce,v.z*.76);
                e.setDeltaMovement(v);
                e.hasImpulse=true;
            }
            entry.setValue(v);
        }
    }
}
