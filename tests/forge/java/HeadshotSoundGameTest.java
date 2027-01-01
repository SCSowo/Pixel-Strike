package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.*;
import net.minecraftforge.gametest.*;
import org.apache.commons.lang3.tuple.Pair;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class HeadshotSoundGameTest {
    private static final class Capture extends Connection {
        final List<CompoundTag> hits=new ArrayList<>();
        Capture() {super(PacketFlow.SERVERBOUND);}
        @Override public void send(Packet<?> packet) {
            if(packet instanceof ClientboundCustomPayloadPacket payload
                    && payload.getIdentifier().getNamespace().equals("pixelstrike")) {
                var buf=payload.getData();
                try {
                    if(buf.readVarInt()==9) {
                        var tag=buf.readNbt();
                        if("headshot".equals(tag.getString("overlay"))) hits.add(tag);
                    }
                } finally {buf.release();}
            }
        }
    }

    private static Field field(Class<?> type,String name) throws ReflectiveOperationException {
        var f=(type==Shop.class?Shop.State.class:RoundDemo.State.class).getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    static void postTaczHit(Entity bullet,LivingEntity shooter,LivingEntity victim,String gun,
                            boolean head,net.minecraft.world.damagesource.DamageSource src) {
        try {
            var id=ResourceLocation.tryParse(gun);
            var type=Class.forName("com.tacz.guns.api.event.common.EntityHurtByGunEvent$Pre");
            var event=(Event)type.getConstructor(Entity.class,Entity.class,LivingEntity.class,
                    ResourceLocation.class,ResourceLocation.class,float.class,Pair.class,boolean.class,
                    float.class,LogicalSide.class).newInstance(bullet,victim,shooter,id,id,6f,
                    Pair.of(src,src),head,2f,LogicalSide.SERVER);
            MinecraftForge.EVENT_BUS.post(event);
        } catch(ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }
    // Null means that this hit must not generate a sound.
    private static void shot(GameTestHelper h,FakePlayer shooter,Capture net,LivingEntity victim,
                             String gun,boolean head,Boolean helmet) {
        var bullet=new Snowball(h.getLevel(),shooter);
        var src=h.getLevel().damageSources().thrown(bullet,shooter);
        postTaczHit(bullet,shooter,victim,gun,head,src);
        MinecraftForge.EVENT_BUS.post(new LivingDamageEvent(victim,src,0));
        HeadshotSound.confirm(shooter,src,1);
        h.assertTrue(net.hits.isEmpty(),"early or unrelated feedback "+gun);
        // TaCZ can apply a normal and an armor-piercing damage component.
        MinecraftForge.EVENT_BUS.post(new LivingDamageEvent(victim,src,2));
        MinecraftForge.EVENT_BUS.post(new LivingDamageEvent(victim,src,4));
        h.assertTrue(net.hits.size()==(helmet==null?0:1),"feedback count "+gun+" "+net.hits);
        if(helmet!=null) {
            var tag=net.hits.remove(0);
            h.assertTrue(tag.getInt("bullet")==bullet.getId() && tag.getInt("target")==victim.getId()
                    && tag.getBoolean("helmet")==helmet,"wrong headshot "+tag);
        }
    }

    @GameTest(template="rollback",timeoutTicks=60)
    @SuppressWarnings("unchecked")
    public static void headshotFeedback(GameTestHelper h) throws ReflectiveOperationException {
        var level=h.getLevel();
        h.assertFalse(RoundDemo.running(),"requires an idle server");
        var p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"HitShooter"));
        var target=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"HitTarget"));
        var net=new Capture();
        new ServerGamePacketListenerImpl(level.getServer(),net,p);
        boolean installed=ModList.get().isLoaded("tacz");
        if(installed) {
            shot(h,p,net,target,"tacz:m4a1",false,null);
            shot(h,p,net,target,"tacz:m4a1",true,false);
            target.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));
            shot(h,p,net,target,"tacz:glock_17",true,true);
            shot(h,p,net,target,"other:unregistered",true,null);
            shot(h,p,net,target,CompetitiveGuns.M4A4,true,null);
            target.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
        }

        var clock=field(RoundDemo.class,"clock");
        var world=field(RoundDemo.class,"level");
        var savedClock=clock.get(RoundDemo.state());
        var savedLevel=world.get(RoundDemo.state());
        var spawns=(Map<UUID,SpawnPoints.Spawn>)field(RoundDemo.class,"spawns").get(RoundDemo.state());
        var armor=(Map<UUID,KitRules.Armor>)field(Shop.class,"armor").get(Shop.state());
        var bot=new Guards.Guard(Guards.TYPE.get(),level);
        bot.key=UUID.randomUUID();
        try {
            var live=new RoundClock();
            live.phase=RoundClock.Phase.LIVE;
            clock.set(RoundDemo.state(),live);
            world.set(RoundDemo.state(),level);
            spawns.put(p.getUUID(),new SpawnPoints.Spawn(p.position(),0,0));
            spawns.put(target.getUUID(),new SpawnPoints.Spawn(target.position(),0,0));
            // Match feedback can be exercised without any gun pack installed.
            var bullet=new Snowball(level,p);
            var src=level.damageSources().thrown(bullet,p);
            HeadshotSound.confirm(target,src,1);
            HeadshotSound.mark(bullet,p,target,"tacz:ak47");
            HeadshotSound.confirm(target,src,0);
            h.assertTrue(net.hits.isEmpty(),"unmarked or zero damage");
            HeadshotSound.confirm(target,src,1);
            h.assertTrue(net.hits.size()==1 && !net.hits.remove(0).getBoolean("helmet"),"unarmored hit");
            if(!installed) {h.succeed();return;}
            bot.t=!RoundDemo.attacker(p);
            var vest=new KitRules.Armor();
            armor.put(bot.key,vest);
            vest.equip(false);
            shot(h,p,net,bot,"tacz:m4a1",true,false);
            vest.equip(true);
            vest.points=1;
            shot(h,p,net,bot,"tacz:ak47",true,true);
            h.assertTrue(vest.points==0 && !vest.helmet,"last armor point not spent");
            shot(h,p,net,bot,"tacz:ak47",true,false);
        } finally {
            armor.remove(bot.key);
            spawns.remove(p.getUUID());
            spawns.remove(target.getUUID());
            clock.set(RoundDemo.state(),savedClock);
            world.set(RoundDemo.state(),savedLevel);
            DamageReport.clear();
        }
        h.succeed();
    }
}
