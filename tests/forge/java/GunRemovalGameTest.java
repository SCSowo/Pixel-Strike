package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import java.util.UUID;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class GunRemovalGameTest {
    private static final String KEY=CompetitiveGuns.M4;

    private static final class Capture extends Connection {
        CompoundTag menu=new CompoundTag();
        Capture() {super(PacketFlow.SERVERBOUND);}
        @Override public void send(Packet<?> packet) {
            if(packet instanceof ClientboundCustomPayloadPacket payload
                    && payload.getIdentifier().getNamespace().equals("pixelstrike")) {
                var buf=payload.getData();
                try {
                    if(buf.readVarInt()==8) menu=buf.readNbt();
                } finally {buf.release();}
            }
        }
        CompoundTag rifle() {
            for(var row:menu.getList("items",Tag.TAG_COMPOUND))
                if(KEY.equals(((CompoundTag)row).getString("key"))) return (CompoundTag)row;
            return new CompoundTag();
        }
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void removeAndRestorePreset(GameTestHelper h) throws ReflectiveOperationException {
        if(!net.minecraftforge.fml.ModList.get().isLoaded("tacz")) {h.succeed();return;}
        var level=h.getLevel();
        var catalog=GunCatalog.get(level);
        h.assertTrue(!RoundDemo.running() && !catalog.removed(KEY) &&
                catalog.entries().stream().noneMatch(e->KEY.equals(e.key())),"requires unmodified M4A1-S");
        for(var pool:GunCatalog.Pool.values()) for(boolean start:new boolean[]{false,true})
            h.assertTrue(!catalog.choices(pool,start).contains(KEY),"requires unassigned M4A1-S");
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"GunEditor")) {
            boolean op;
            @Override public boolean hasPermissions(int level) {return op && level<=2;}
        };
        var capture=new Capture();
        new ServerGamePacketListenerImpl(level.getServer(),capture,player);
        var handle=ArenaPackets.class.getDeclaredMethod("handle",ServerPlayer.class,ArenaPackets.Request.class);
        handle.setAccessible(true);
        var remove=new ArenaPackets.Request("gunRemove",50,KEY);
        try {
            Shop.loadout(player,50,"");
            h.assertTrue(!capture.rifle().getBoolean("canRemove"),"player allowed to remove");
            handle.invoke(null,player,remove);
            player.op=true;
            for(int wrong:new int[]{-1,20,40,55,60}) Shop.removeGun(player,wrong,KEY);
            Shop.loadout(player,50,"");
            var before=capture.rifle();
            h.assertTrue(before.getBoolean("canRemove") && before.getInt("slot")>=0,"missing admin action");
            var original=ItemStack.of(before.getCompound("stack"));
            player.getInventory().setItem(0,original.copy());
            int count=Shop.gunCount(level);
            handle.invoke(null,player,remove);
            h.assertTrue(capture.rifle().isEmpty() && catalog.removed(KEY) && Shop.gunCount(level)==count-1,"remove");
            var held=capture.menu.getCompound("heldGun");
            h.assertTrue(held.getBoolean("new") && !held.getBoolean("canRemove")
                    && held.getInt("price")==before.getInt("price") && held.getString("team").equals("CT"),"restore defaults");
            Shop.clear(level);
            h.assertTrue(Shop.gunCount(level)==count-1,"preset returned on rebuild");
            Shop.editGun(player,new ArenaPackets.GunEdit(50,true,KEY,"CT",held.getInt("price"),
                    held.getInt("reserve"),held.getInt("reward")));
            h.assertTrue(capture.rifle().equals(before) && Shop.gunCount(level)==count,"original slot and settings");
            h.assertTrue(ItemStack.matches(original,player.getMainHandItem()),"main hand changed");
            handle.invoke(null,player,remove);
            h.assertTrue(catalog.removed(KEY),"restored preset treated as custom gun");
        } finally {
            catalog.restorePreset(KEY);
            Shop.clear(level);
        }
        h.succeed();
    }
}
