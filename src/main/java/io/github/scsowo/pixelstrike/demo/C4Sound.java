package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.eventbus.api.IEventBus;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Short positional sounds driven only by accepted server ticks. No client loop survives a cancel. */
public final class C4Sound {
    private static final DeferredRegister<SoundEvent> EVENTS=
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS,
                    PixelStrike.MOD_ID);
    private static final Supplier<SoundEvent> TICK=event("c4.tick");
    private static final Supplier<SoundEvent> URGENT=event("c4.urgent");
    private static final Supplier<SoundEvent> TAP=event("c4.tap");
    private static final Supplier<SoundEvent> FINAL=event("c4.final");
    static final int TAP_RANGE=32;

    private static Supplier<SoundEvent> event(String name) {
        return EVENTS.register(name,()->SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID,name)));
    }

    public static void register(IEventBus bus) {
        EVENTS.register(bus);
    }

    private C4Sound() {}

    private static void play(ServerLevel level,Vec3 pos,SoundEvent sound,float volume,float pitch) {
        level.playSound(null,pos.x,pos.y,pos.z,sound,SoundSource.PLAYERS,volume,pitch);
    }

    static void plant(ServerLevel level,Vec3 pos) {
        play(level,pos,SoundEvents.IRON_TRAPDOOR_OPEN,1.5f,1.3f);
        Guards.heardPlant(level,pos);
    }

    static void keypad(ServerPlayer player,int elapsed) {
        switch(elapsed) {
            case 12,20,28,36,44,52 -> {
                player.playNotifySound(SoundEvents.STONE_BUTTON_CLICK_ON,SoundSource.PLAYERS,.75f,1.35f);
                player.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(),SoundSource.PLAYERS,.65f,elapsed%16==4?1.55f:1.25f);
            }
        }
    }

    static void armed(ServerLevel level,Vec3 pos) {
        play(level,pos,SoundEvents.IRON_TRAPDOOR_CLOSE,1.25f,1f);
        play(level,pos,SoundEvents.NOTE_BLOCK_BELL.value(),1.3f,1.7f);
    }

    static void defuse(ServerLevel level) {
        // One positional cue per accepted start, even if the player releases immediately.
        play(level,DemoC4.center(),TAP.get(),TAP_RANGE/16f,1f);
        Guards.heardTap(level);
    }

    static void fuse(ServerLevel level,Vec3 pos,int left) {
        if(!ObjectiveTime.pulse(left)) return;
        var beep=left==ObjectiveTime.FINAL_TICKS?FINAL:ObjectiveTime.urgent(left)?URGENT:TICK;
        level.playSound(null,pos.x,pos.y,pos.z,beep.get(),SoundSource.BLOCKS,3f,1f);
    }

    static void stopFinal(ServerLevel level) {
        var stop=new net.minecraft.network.protocol.game.ClientboundStopSoundPacket(FINAL.get().getLocation(),SoundSource.BLOCKS);
        for(var player:level.players()) player.connection.send(stop);
    }

    static void disarmed(ServerLevel level,Vec3 pos) {
        play(level,pos,SoundEvents.TRIPWIRE_CLICK_OFF,1f,.8f);
        play(level,pos,SoundEvents.EXPERIENCE_ORB_PICKUP,1.5f,1.25f);
    }
}
