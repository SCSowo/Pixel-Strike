package io.github.scsowo.pixelstrike.demo;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Short positional sounds driven only by accepted server ticks. No client loop survives a cancel. */
final class C4Sound {
    private C4Sound() {}

    private static void play(ServerLevel level,Vec3 pos,SoundEvent sound,float volume,float pitch) {
        level.playSound(null,pos.x,pos.y,pos.z,sound,SoundSource.PLAYERS,volume,pitch);
    }

    static void plant(ServerLevel level,Vec3 pos,int elapsed) {
        switch(elapsed) {
            case 0 -> play(level,pos,SoundEvents.IRON_TRAPDOOR_OPEN,1.1f,1.3f);
            case 12,20,28,36,44,52 -> {
                play(level,pos,SoundEvents.STONE_BUTTON_CLICK_ON,.75f,1.35f);
                play(level,pos,SoundEvents.NOTE_BLOCK_PLING.value(),.65f,elapsed%16==4?1.55f:1.25f);
            }
        }
    }

    static void armed(ServerLevel level,Vec3 pos) {
        play(level,pos,SoundEvents.IRON_TRAPDOOR_CLOSE,1.25f,1f);
        play(level,pos,SoundEvents.NOTE_BLOCK_BELL.value(),1.3f,1.7f);
    }

    static void defuse(ServerLevel level,int elapsed,int duration) {
        if(elapsed==0) Guards.heardTap(level);
        if(elapsed==0 || elapsed==duration*3/4)
            play(level,DemoC4.center(),SoundEvents.SHEEP_SHEAR,1.25f,elapsed==0?.9f:1.25f);
        else if(elapsed==duration/4 || elapsed==duration/2)
            play(level,DemoC4.center(),SoundEvents.CHAIN_HIT,.95f,1.35f);
    }

    static void disarmed(ServerLevel level,Vec3 pos) {
        play(level,pos,SoundEvents.TRIPWIRE_CLICK_OFF,1f,.8f);
        play(level,pos,SoundEvents.EXPERIENCE_ORB_PICKUP,1.5f,1.25f);
    }
}
