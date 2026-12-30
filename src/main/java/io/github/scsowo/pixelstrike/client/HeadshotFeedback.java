package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/** Server damage is confirmed before TaCZ sends the corresponding hit/kill marker. */
public final class HeadshotFeedback {
    private static final ResourceLocation METAL=ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID,"headshot.helmet");
    private static final ResourceLocation BARE=ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID,"headshot.bare");
    private static final Marker marker=new Marker();

    private HeadshotFeedback() {}

    // TaCZ dispatches the shooter's marker after each hit, even for clustered pellets.
    static final class Marker {
        private int target,bullet;
        private long heard;
        private boolean pending;

        void clear() {pending=false;heard=0;}

        boolean record(int target,int bullet,long now) {
            boolean cluster=heard!=0 && target==this.target && now-heard<30;
            this.target=target;
            this.bullet=bullet;
            heard=now;
            pending=true;
            return !cluster;
        }

        boolean consume(Integer victim,Integer shot,long now) {
            if(!pending || now-heard>1000) return false;
            // Short-lived entities can be gone by the time the marker arrives.
            if((victim!=null && victim!=target) || (shot!=null && shot!=bullet)) return false;
            pending=false;
            return true;
        }
    }

    static void clear() {marker.clear();}

    static void accept(CompoundTag tag) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || mc.level==null) return;
        if(!marker.record(tag.getInt("target"),tag.getInt("bullet"),Util.getMillis())) return;
        var sound=tag.getBoolean("helmet")?METAL:BARE;
        mc.getSoundManager().play(new SimpleSoundInstance(sound,SoundSource.PLAYERS,.84f,1f,
                SoundInstance.createUnseededRandom(),false,0,SoundInstance.Attenuation.NONE,0,0,0,true));
    }

    public static boolean replaces(Object event,boolean kill) {
        if(!marker.pending) return false;
        try {
            var type=event.getClass();
            if(!(boolean)type.getMethod("isHeadShot").invoke(event)) return false;
            var victim=(Entity)type.getMethod(kill?"getKilledEntity":"getHurtEntity").invoke(event);
            var shot=(Entity)type.getMethod("getBullet").invoke(event);
            return marker.consume(victim==null?null:victim.getId(),shot==null?null:shot.getId(),Util.getMillis());
        } catch(ReflectiveOperationException | ClassCastException ignored) {
            return false;
        }
    }
}
