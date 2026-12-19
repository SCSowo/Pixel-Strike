package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Include in isolated test jars only. Never run on a live server. */
@Mod.EventBusSubscriber(modid="pixelstrike")
public class TaczIntegration {
    private static java.lang.reflect.Field field(Class<?> owner,String key) throws Exception {
        var f=owner.getDeclaredField(key);
        f.setAccessible(true);
        return f;
    }
    @SubscribeEvent public static void started(ServerStartedEvent event) {
        try {
            var world=event.getServer().overworld();
            var p=FakePlayerFactory.getMinecraft(world);
            var inv=p.getInventory();
            for(int j=0;j<36;j++) inv.setItem(j,new ItemStack(net.minecraft.world.item.Items.STONE,j+1));
            inv.setItem(40,new ItemStack(net.minecraft.world.item.Items.DIAMOND));
            inv.selected=6;
            RoundLoot.stash(p);
            if(!inv.isEmpty()) throw new AssertionError("stash");
            RoundLoot.unlock(p);
            RoundLoot.unlock(p);
            for(int j=0;j<36;j++) if(inv.getItem(j).getCount()!=j+1) throw new AssertionError("locker "+j);
            if(inv.selected!=6 || !inv.getItem(40).is(net.minecraft.world.item.Items.DIAMOND)) throw new AssertionError("offhand");
            inv.clearContent();
            System.out.println("PIXELSTRIKE_LOCKER_PASS");
            Class.forName("com.tacz.guns.entity.shooter.LivingEntityAmmoCheck");
            var api=Class.forName("com.tacz.guns.api.TimelessAPI");
            var utils=Class.forName("com.tacz.guns.util.AttachmentDataUtils");
            Shop.beginHalf(world,Set.of(p.getUUID()));
            var products=Shop.class.getDeclaredField("products");
            products.setAccessible(true);
            var list=(List<?>)products.get(null);
            if(list.size()!=14) throw new AssertionError("product count "+list.size());
            Shop.prepare(p);
            var s=p.getInventory().getItem(1);
            var n=s.getOrCreateTag();
            if(!n.getString("GunId").equals("tacz:m1911") || n.getInt("DummyAmmo")!=24) throw new AssertionError(s+" "+n);
            var id=ResourceLocation.tryParse(n.getString("GunId"));
            var i=((Optional<?>)api.getMethod("getCommonGunIndex",ResourceLocation.class).invoke(null,id)).orElseThrow();
            var d=i.getClass().getMethod("getGunData").invoke(i);
            int cap=(int)utils.getMethod("getAmmoCountWithAttachment",ItemStack.class,d.getClass()).invoke(null,s,d);
            if(cap!=11) throw new AssertionError("capacity="+cap);
            n.putInt("DummyAmmo",21);
            MatchSupply.tick(s);
            if(n.getInt("DummyAmmo")!=12) throw new AssertionError("partial");
            Shop.prepare(p);
            if(n.getInt("DummyAmmo")!=24 || !p.getInventory().getItem(0).isEmpty() || !RoundLoot.blade(p.getInventory().getItem(2))) throw new AssertionError("refill");
            System.out.println("PIXELSTRIKE_GEAR_PASS");
            field(RoundDemo.class,"level").set(null,world);
            field(RoundDemo.class,"solo").set(null,true);
            ((Map)field(RoundDemo.class,"spawns").get(null)).put(p.getUUID(),null);
            ((RoundClock)field(RoundDemo.class,"clock").get(null)).phase=RoundClock.Phase.LIVE;
            var pos=new net.minecraft.core.BlockPos(0,100,0);
            var glass=net.minecraft.world.level.block.Blocks.BLUE_STAINED_GLASS.defaultBlockState();
            world.setBlockAndUpdate(pos,glass);
            var type=Class.forName("com.tacz.guns.entity.EntityKineticBullet");
            var shot=(net.minecraft.world.entity.projectile.Projectile)type.getConstructor(
                    net.minecraft.world.entity.EntityType.class,net.minecraft.world.level.Level.class)
                    .newInstance(net.minecraft.world.entity.EntityType.ARROW,world);
            shot.setOwner(p);
            var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                    net.minecraft.core.Direction.UP,pos,false);
            var eventType=Class.forName("com.tacz.guns.api.event.server.AmmoHitBlockEvent");
            var test=(net.minecraftforge.eventbus.api.Event)eventType.getConstructor(
                    net.minecraft.world.level.Level.class,net.minecraft.world.phys.BlockHitResult.class,
                    net.minecraft.world.level.block.state.BlockState.class,type).newInstance(world,hit,glass,shot);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(test);
            if(!world.getBlockState(pos).isAir() || BlockSnapshot.get(world,pos)!=glass) throw new AssertionError("glass snapshot");
            BlockSnapshot.restore(world);
            if(world.getBlockState(pos)!=glass) throw new AssertionError("glass not restored");
            System.out.println("PIXELSTRIKE_GLASS_PASS");
            var token=UUID.randomUUID();
            field(RoundLoot.class,"token").set(null,token);
            field(RoundLoot.class,"floorRound").set(null,UUID.randomUUID());
            field(RoundLoot.class,"world").set(null,world);
            var stack=new ItemStack(PixelStrikeItems.C4.get());
            stack.getOrCreateTag().putUUID("pixelstrike:round",token);
            p.getInventory().setItem(9,stack.copy());
            p.getInventory().setItem(10,new ItemStack(net.minecraft.world.item.Items.SHEARS));
            var primary=s.copy();
            primary.getOrCreateTag().putString("GunId","tacz:ak47");
            p.getInventory().setItem(11,primary);
            RoundLoot.arrange(p);
            if(p.getInventory().getItem(0)!=primary || !RoundLoot.current(p.getInventory().getItem(3))
                    || !p.getInventory().getItem(4).is(net.minecraft.world.item.Items.SHEARS))
                throw new AssertionError("fixed hotbar");
            p.getInventory().removeItemNoUpdate(3);
            System.out.println("PIXELSTRIKE_HOTBAR_PASS");
            var drop=new net.minecraft.world.entity.item.ItemEntity(world,0,100,0,stack);
            RoundLoot.toss(new net.minecraftforge.event.entity.item.ItemTossEvent(drop,p));
            var touch=new net.minecraftforge.event.entity.player.EntityItemPickupEvent(p,drop);
            RoundLoot.touch(touch);
            if(!touch.isCanceled()) throw new AssertionError("dropper auto pickup");
            var other=FakePlayerFactory.get(world,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"Other"));
            ((Map)field(RoundDemo.class,"spawns").get(null)).put(other.getUUID(),null);
            var ally=new net.minecraftforge.event.entity.player.EntityItemPickupEvent(other,drop);
            RoundLoot.touch(ally);
            if(ally.isCanceled()) throw new AssertionError("ally blocked");
            System.out.println("PIXELSTRIKE_TOSS_PASS");
            p.setPos(0,105,0);
            p.setXRot(0);
            p.setYRot(0);
            var incoming=s.copy();
            incoming.getOrCreateTag().putString("GunId","tacz:deagle");
            incoming.getOrCreateTag().putInt("DummyAmmo",7);
            var floor=new net.minecraft.world.entity.item.ItemEntity(world,0,p.getEyeY(),2,incoming);
            RoundLoot.toss(new net.minecraftforge.event.entity.item.ItemTossEvent(floor,p));
            if(!world.addFreshEntity(floor)) throw new AssertionError("spawn");
            var walk=new net.minecraftforge.event.entity.player.EntityItemPickupEvent(p,floor);
            RoundLoot.touch(walk);
            if(!walk.isCanceled()) throw new AssertionError("auto grabbed");
            for(int j=0;j<36;j++) if(j!=1) p.getInventory().setItem(j,new ItemStack(net.minecraft.world.item.Items.STONE));
            p.setYRot(180);
            RoundLoot.pickup(p,floor.getId());
            if(!floor.isAlive()) throw new AssertionError("behind");
            p.setYRot(0);
            RoundLoot.pickup(p,floor.getId());
            if(floor.isAlive() || !ItemStack.matches(incoming,p.getInventory().getItem(1))) throw new AssertionError("swap");
            var ids=RoundLoot.manualIds();
            if(ids.length!=1 || !ItemStack.matches(((net.minecraft.world.entity.item.ItemEntity)world.getEntity(ids[0])).getItem(),s))
                throw new AssertionError("replacement");
            RoundLoot.pickup(p,floor.getId());
            if(!ItemStack.matches(incoming,p.getInventory().getItem(1))) throw new AssertionError("stale packet");
            RoundLoot.pickup(other,ids[0]);
            other.setPos(0,105,0);
            other.setYRot(0);
            other.setXRot(0);
            RoundLoot.pickup(other,ids[0]);
            if(!ItemStack.matches(other.getInventory().getItem(1),s)) throw new AssertionError("empty slot");
            System.out.println("PIXELSTRIKE_SWAP_PASS");
            DamageReport.shot(shot,p,other,"tacz:ak47",true);
            var src=world.damageSources().thrown(shot,p);
            DamageReport.hit(other,src,15);
            DamageReport.hit(other,src,5);
            var line=DamageReport.rows(other.getUUID()).getCompound(0);
            if(line.getInt("hits")!=1 || line.getInt("heads")!=1 || line.getInt("hp")!=20) throw new AssertionError(line);
            System.out.println("PIXELSTRIKE_REPORT_PASS");
            var ctor=Class.forName(RoundDemo.class.getName()+"$Spawn").getDeclaredConstructors()[0];
            ctor.setAccessible(true);
            ((Map)field(RoundDemo.class,"spawns").get(null)).put(p.getUUID(),ctor.newInstance(p.position(),0f,0f));
            ((RoundClock)field(RoundDemo.class,"clock").get(null)).remaining=RoundClock.PLAY;
            var w=(Wallet)((Map)field(Shop.class,"accounts").get(null)).get(p.getUUID());
            Shop.request(p,false,2,"cz75");
            Shop.request(p,false,2,"cz75");
            if(w.cash!=300 || !"tacz:cz75".equals(inv.getItem(1).getOrCreateTag().getString("GunId"))) throw new AssertionError("purchase "+w.cash);
            System.out.println("PIXELSTRIKE_BUY_PASS");
            var mode=net.minecraft.world.level.GameType.SPECTATOR;
            var change=new net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangeGameModeEvent(
                    p,net.minecraft.world.level.GameType.SURVIVAL,mode);
            if(!net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(change)) throw new AssertionError("manual spectator allowed");
            RoundDemo.leave(p);
            change=new net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangeGameModeEvent(
                    p,net.minecraft.world.level.GameType.SURVIVAL,mode);
            if(net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(change)) throw new AssertionError("death watch blocked");
            RoundDemo.reset();
            if(RoundDemo.blockManualSpectator(p)) throw new AssertionError("spectator outside round");
            System.out.println("PIXELSTRIKE_WATCH_PASS");
            p.setPos(0,-60,0);
            for(int x=-12;x<=12;x++) for(int z=-5;z<=5;z++)
                world.setBlockAndUpdate(new net.minecraft.core.BlockPos(x,-61,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            RoundDemo.bot(0,true);
            if(RoundDemo.move(p,0) || RoundDemo.start(p)!=0) throw new AssertionError("occupied / empty CT");
            for(int j=5;j<10;j++) RoundDemo.bot(j,true);
            if(RoundDemo.assign(p,false)!=0 || RoundDemo.count(false)!=5) throw new AssertionError("full");
            RoundDemo.swap();
            if(RoundDemo.count(true)!=5 || RoundDemo.count(false)!=1) throw new AssertionError("swap");
            for(int j=1;j<5;j++) RoundDemo.bot(j,false);
            if(RoundDemo.start(p)!=1) throw new AssertionError("bot start");
            for(int j=0;j<110;j++) RoundDemo.tick();
            var bots=(Map<?,?>)field(Guards.class,"live").get(null);
            if(bots.size()!=2) throw new AssertionError("bot count");
            var iter=bots.values().iterator();
            var one=(net.minecraft.world.entity.LivingEntity)iter.next();
            var two=(net.minecraft.world.entity.LivingEntity)iter.next();
            one.tick();
            two.tick();
            var ai=(Guards.Guard)one;
            if(!RoundLoot.gun(ai.getMainHandItem())) throw new AssertionError("missing gun");
            Thread.sleep(1100);
            for(int attempt=0;attempt<30 && ai.shots==0;attempt++) {
                one.tick();
                ai.gun.fire(two,1);
                Thread.sleep(50);
            }
            if(ai.shots==0) throw new AssertionError("no TaCZ shots");
            System.out.println("PIXELSTRIKE_AI_GUN_PASS "+ai.getMainHandItem().getTag());
            var mag=ai.getMainHandItem().getOrCreateTag();
            if(mag.getInt("GunCurrentAmmoCount")>=11) throw new AssertionError("no ammo consumed");
            Shop.credit(ai.key,5000);
            var upgrade=Shop.equipBot(ai.key,ai.t);
            if(upgrade.primary().isEmpty() || !upgrade.kit()) throw new AssertionError("buy rifle and kit");
            System.out.println("PIXELSTRIKE_AI_UPGRADE_PASS");
            one.hurt(world.damageSources().mobAttack(two),100);
            RoundDemo.tick();
            if(!RoundDemo.status().startsWith("RESULT")) throw new AssertionError(RoundDemo.status());
            RoundDemo.stop();
            if(!bots.isEmpty() || !Guards.ids.isEmpty()) throw new AssertionError("cleanup");
            System.out.println("PIXELSTRIKE_ROOM_PASS");
        } catch(Throwable ex) { ex.printStackTrace(); }
    }
}
