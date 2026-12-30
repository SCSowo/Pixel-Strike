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
    private static final Supplier<SoundEvent> ALARM=event("c4.alarm");
    private static final Supplier<SoundEvent> PLANT=event("c4.plant");
    private static final Supplier<SoundEvent> KEY=event("c4.key");
    private static final Supplier<SoundEvent> ARMED=event("c4.armed");
    private static final Supplier<SoundEvent> DISARMED=event("c4.disarmed");
    private static final Supplier<SoundEvent> BLAST=event("c4.blast");
    public static final ResourceLocation DISTANT=ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID,"c4.distant");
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
        play(level,pos,PLANT.get(),1.5f,1f);
        Guards.heardPlant(level,pos);
    }

    static void keypad(ServerPlayer player,int elapsed) {
        // Keep all six key presses on the hand animation. Only the planter hears these.
        float pitch=switch(elapsed) {
            case 12,28 -> 1f;
            case 20,44 -> 1.122f;
            case 36 -> .944f;
            case 52 -> 1.26f;
            default -> 0f;
        };
        if(pitch>0) player.playNotifySound(KEY.get(),SoundSource.PLAYERS,.77f,pitch);
    }

    static void armed(ServerLevel level,Vec3 pos) {
        play(level,pos,ARMED.get(),1.3f,1f);
    }

    static void defuse(ServerLevel level) {
        // One positional cue per accepted start, even if the player releases immediately.
        play(level,DemoC4.center(),TAP.get(),TAP_RANGE/16f,1f);
        Guards.heardTap(level);
    }

    static void fuse(ServerLevel level,Vec3 pos,int left) {
        if(!ObjectiveTime.pulse(left)) return;
        var beep=switch(left) {
            case ObjectiveTime.FINAL_TICKS -> FINAL;
            case ObjectiveTime.ALARM_TICKS -> ALARM;
            default -> ObjectiveTime.urgent(left)?URGENT:TICK;
        };
        level.playSound(null,pos.x,pos.y,pos.z,beep.get(),SoundSource.BLOCKS,3f,1f);
    }

    static void stopFinal(ServerLevel level) {
        for(var cue:java.util.List.of(FINAL,ALARM)) {
            var stop=new net.minecraft.network.protocol.game.ClientboundStopSoundPacket(cue.get().getLocation(),SoundSource.BLOCKS);
            for(var player:level.players()) player.connection.send(stop);
        }
    }

    static void disarmed(ServerLevel level,Vec3 pos) {
        play(level,pos,DISARMED.get(),1.5f,1f);
    }

    static void detonate(ServerLevel level,Vec3 pos) {
        level.playSound(null,pos.x,pos.y,pos.z,BLAST.get(),SoundSource.BLOCKS,6f,1f);
    }
}
