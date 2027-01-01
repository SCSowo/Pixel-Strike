package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class LockerGameTest {
    private static final class Guest extends FakePlayer {
        Guest(ServerLevel w,UUID id) {
            super(w,new GameProfile(id,"Locker"));
            new ServerGamePacketListenerImpl(w.getServer(),new Connection(PacketFlow.SERVERBOUND),this);
            for(int slot=0;slot<36;slot++) getInventory().setItem(slot,new ItemStack(Items.STONE,64));
        }
        @Override public void teleportTo(ServerLevel w,double x,double y,double z,float yaw,float pitch) {
            setServerLevel(w);
            moveTo(x,y,z,yaw,pitch);
        }
    }

    @GameTest(template="rollback",timeoutTicks=40)
    public static void overflowAtHome(GameTestHelper h) {
        var home=h.getLevel();
        var instance=home.getServer().getLevel(Rooms.key(4));
        h.assertTrue(instance!=null,"missing match dimension");
        var p=new Guest(home,UUID.randomUUID());
        var pos=h.absolutePos(new BlockPos(2,2,2));
        p.moveTo(pos,0,0);
        var gem=new ItemStack(Items.DIAMOND,5);
        gem.getOrCreateTag().putUUID("lockerTest",p.getUUID());
        var star=new ItemStack(Items.NETHER_STAR);
        star.getOrCreateTag().putUUID("lockerTest",p.getUUID());
        var drops=new ArrayList<ItemEntity>();
        Consumer<EntityJoinLevelEvent> listener=event->{
            if(!(event.getEntity() instanceof ItemEntity e)) return;
            var tag=e.getItem().getTag();
            if(tag==null || !tag.hasUUID("lockerTest") || !p.getUUID().equals(tag.getUUID("lockerTest"))) return;
            drops.add(e);
            if(e.getItem().is(Items.NETHER_STAR)) event.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL,false,EntityJoinLevelEvent.class,listener);
        try(var binding=Rooms.bind(p)) {
            // Two of five diamonds fit. An occupied cursor must survive even for a creative host.
            p.getInventory().setItem(0,gem.copyWithCount(62));
            p.inventoryMenu.getSlot(1).set(gem.copy());
            p.containerMenu.setCarried(star.copy());
            Rooms.remember(p);
            RoundLoot.stash(p);
            p.setServerLevel(instance);
            p.getAbilities().instabuild=true;
            RoundLoot.unlock(p);
            RoundLoot.unlock(p);
            h.assertTrue(drops.isEmpty(),"locker dropped items inside match");
            h.assertTrue(ItemStack.matches(gem.copyWithCount(64),p.getInventory().getItem(0)),"partial merge");
            h.assertTrue(p.getInventory().countItem(Items.STONE)==35*64,"original slots");
            Rooms.recover(p);
            h.assertTrue(drops.size()==2 && drops.stream().allMatch(e->e.level()==home &&
                    e.blockPosition().equals(pos)),"overflow missing or dropped outside home");
            h.assertTrue(drops.stream().anyMatch(e->ItemStack.matches(e.getItem(),gem.copyWithCount(3))),"merged items duplicated or lost");
            // A mod denied the star entity. Retry from persisted player data with one free slot.
            var back=new Guest(home,p.getUUID());
            back.getPersistentData().put(Player.PERSISTED_NBT_TAG,p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).copy());
            back.getInventory().removeItemNoUpdate(7);
            Rooms.recover(back);
            RoundLoot.restore(back);
            RoundLoot.restore(back);
            h.assertTrue(ItemStack.matches(star,back.getInventory().getItem(7)) && drops.size()==2,"failed return was lost or repeated");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
            drops.forEach(ItemEntity::discard);
        }
        h.succeed();
    }
}
