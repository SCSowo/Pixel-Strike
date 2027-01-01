package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.*;
import static net.minecraft.world.effect.MobEffects.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class FfaEffectsGameTest {
    private static FakePlayer guest(GameTestHelper h,GameProfile profile) {
        var p=new FakePlayer(h.getLevel(),profile);
        new ServerGamePacketListenerImpl(h.getLevel().getServer(),new Connection(PacketFlow.SERVERBOUND),p);
        return p;
    }

    @GameTest(template="rollback",timeoutTicks=40)
    public static void pausedEffects(GameTestHelper h) {
        var profile=new GameProfile(UUID.randomUUID(),"FfaBuffs");
        var p=guest(h,profile);
        p.addEffect(new MobEffectInstance(MOVEMENT_SPEED,1100,0));
        p.addEffect(new MobEffectInstance(MOVEMENT_SPEED,230,1,false,false,false));
        p.addEffect(new MobEffectInstance(INVISIBILITY,MobEffectInstance.INFINITE_DURATION));
        p.addEffect(new MobEffectInstance(DAMAGE_RESISTANCE,81));
        p.addEffect(new MobEffectInstance(ABSORPTION,349,1));
        p.setAbsorptionAmount(2.5f);
        p.addEffect(new MobEffectInstance(LUCK,900));
        var speed=p.getEffect(MOVEMENT_SPEED).save(new CompoundTag());
        Consumer<MobEffectEvent.Remove> keep=e->{
            if(e.getEntity()==p && e.getEffect()==DAMAGE_RESISTANCE) e.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL,false,MobEffectEvent.Remove.class,keep);
        try {
            FfaEffects.stash(p);
            FfaEffects.stash(p);
        } finally {MinecraftForge.EVENT_BUS.unregister(keep);}
        h.assertTrue(!p.hasEffect(MOVEMENT_SPEED) && !p.hasEffect(INVISIBILITY)
                && !p.hasEffect(ABSORPTION) && p.getAbsorptionAmount()==0,"combat bonuses carried over");
        h.assertTrue(p.hasEffect(LUCK) && p.hasEffect(DAMAGE_RESISTANCE),"ignored removal veto or cleared unrelated effect");

        // A stop while offline must work with a replacement player and no in-memory match state.
        var back=guest(h,profile);
        back.getPersistentData().put(Player.PERSISTED_NBT_TAG,
                p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).copy());
        Consumer<MobEffectEvent.Applicable> deny=e->{
            if(e.getEntity()==back && e.getEffectInstance().getEffect()==INVISIBILITY) e.setResult(Event.Result.DENY);
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL,false,MobEffectEvent.Applicable.class,deny);
        try {
            FfaEffects.restore(back);
            h.assertTrue(!back.hasEffect(INVISIBILITY) && !back.hasEffect(DAMAGE_RESISTANCE),"vetoed effect restored");
            h.assertTrue(back.getAbsorptionAmount()==2.5f && back.getEffect(ABSORPTION).getDuration()==349,
                    "partly spent shield refilled");
            h.assertTrue(speed.equals(back.getEffect(MOVEMENT_SPEED).save(new CompoundTag())),"lost speed effect details");
        } finally {MinecraftForge.EVENT_BUS.unregister(deny);}
        back.setAbsorptionAmount(1);
        back.removeEffect(MOVEMENT_SPEED);
        FfaEffects.restore(back);
        h.assertTrue(back.getEffect(INVISIBILITY).isInfiniteDuration(),"vetoed restore did not retry");
        back.removeEffect(INVISIBILITY);
        FfaEffects.restore(back);
        h.assertTrue(!back.hasEffect(INVISIBILITY) && !back.hasEffect(MOVEMENT_SPEED)
                && back.getAbsorptionAmount()==1,"duplicate restore");
        h.succeed();
    }
}
