package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import io.github.scsowo.pixelstrike.network.ObjectivePackets;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public class ObjectiveHandsGameTest {
    @GameTest(template="rollback",timeoutTicks=60)
    public static void actionLocks(GameTestHelper h) {
        var level=h.getLevel();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"TestHands"));
        var conn=new ServerGamePacketListenerImpl(level.getServer(),new Connection(PacketFlow.SERVERBOUND),player);
        var bot=Guards.TYPE.get().create(level);
        var pos=h.absolutePos(new BlockPos(3,3,3));
        player.moveTo(pos.getX(),pos.getY(),pos.getZ(),0,0);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PixelStrikeItems.C4.get()));
        player.startUsingItem(InteractionHand.MAIN_HAND);
        var change=new ServerboundSetCarriedItemPacket(1);
        conn.handleSetCarriedItem(change);
        conn.handlePlayerAction(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,pos,Direction.UP));
        h.assertTrue(player.getInventory().selected==0 && player.getMainHandItem().is(PixelStrikeItems.C4.get()),"switch while planting");
        h.assertTrue(ObjectiveAction.current(player).duration()==64,"plant clock");
        h.assertTrue(MinecraftForge.EVENT_BUS.post(new AttackEntityEvent(player,bot)),"plant melee");
        conn.handlePlayerAction(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM,pos,Direction.UP));
        conn.handleSetCarriedItem(change);
        h.assertTrue(!ObjectiveAction.busy(player) && player.getInventory().selected==1,"plant release");
        try {
            DemoC4.plant(player,player.getEyePosition().add(0,.25,0),40);
            for(boolean kit:new boolean[]{false,true}) {
                int time=kit?100:200;
                player.setItemInHand(InteractionHand.OFF_HAND,kit?new ItemStack(Items.SHEARS):ItemStack.EMPTY);
                Defuse.input(player,new ObjectivePackets.Input(Defuse.generation(),ObjectivePackets.PRESS));
                h.assertTrue(ObjectiveAction.busy(player) && ObjectiveAction.current(player).duration()==time,"defuse clock");
                conn.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(2));
                conn.handlePlayerAction(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,pos,Direction.UP));
                h.assertTrue(player.getMainHandItem().isEmpty() && player.getOffhandItem().is(Items.SHEARS)==kit,"defuse hand swap");
                h.assertTrue(player.getInventory().selected==1 && MinecraftForge.EVENT_BUS.post(new AttackEntityEvent(player,bot)),"defuse lock");
                Defuse.input(player,new ObjectivePackets.Input(Defuse.generation(),ObjectivePackets.RELEASE));
                conn.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(2));
                h.assertTrue(!ObjectiveAction.busy(player) && player.getInventory().selected==2,"defuse release");
                conn.handleSetCarriedItem(change);
                bot.loadout=new Shop.BotLoadout(ItemStack.EMPTY,ItemStack.EMPTY,kit,EnumSet.noneOf(UtilityItem.Kind.class));
                bot.progress=5;
                h.assertTrue(ObjectiveAction.current(bot).duration()==time,"bot kit");
                bot.progress=0;
                h.assertTrue(!ObjectiveAction.busy(bot),"bot release");
            }
        } finally {
            DemoC4.cancel();
            ObjectiveAction.clear();
        }
        h.succeed();
    }
}
