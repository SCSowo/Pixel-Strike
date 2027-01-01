package io.github.scsowo.pixelstrike.demo;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import static net.minecraft.world.effect.MobEffects.*;

/** Pause pre-match vanilla combat effects. Never strip a pack's own effects or tick a shadow copy. */
final class FfaEffects {
    private static final String SAVED="pixelstrike:ffa_effects", LEFT="absorptionLeft";
    private static final List<MobEffect> COMBAT=List.of(
            MOVEMENT_SPEED,MOVEMENT_SLOWDOWN,JUMP,LEVITATION,SLOW_FALLING,DOLPHINS_GRACE,
            DAMAGE_BOOST,WEAKNESS,DIG_SPEED,DIG_SLOWDOWN,DAMAGE_RESISTANCE,FIRE_RESISTANCE,
            ABSORPTION,HEALTH_BOOST,REGENERATION,POISON,WITHER,HUNGER,WATER_BREATHING,
            INVISIBILITY,GLOWING,BLINDNESS,CONFUSION,DARKNESS,NIGHT_VISION,CONDUIT_POWER);

    static void stash(ServerPlayer p) {
        var root=p.getPersistentData();
        var data=root.getCompound(Player.PERSISTED_NBT_TAG);
        var saved=data.getCompound(SAVED);
        for(var type:COMBAT) {
            var effect=p.getEffect(type);
            if(effect==null || saved.contains(type.getDescriptionId())) continue;
            // The ordinary codec preserves hidden weaker effects, particle flags and infinite durations.
            var tag=effect.save(new CompoundTag());
            float before=p.getAbsorptionAmount();
            if(!p.removeEffect(type)) continue; // Forge veto. Do not duplicate the still-active effect.
            if(type==ABSORPTION) tag.putFloat(LEFT,Math.max(0,before-p.getAbsorptionAmount()));
            saved.put(type.getDescriptionId(),tag);
        }
        if(!saved.isEmpty()) {
            data.put(SAVED,saved);
            root.put(Player.PERSISTED_NBT_TAG,data);
        }
    }

    static void restore(ServerPlayer p) {
        if(!p.isAlive()) return;
        var data=p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if(!data.contains(SAVED)) return;
        var saved=data.getCompound(SAVED);
        for(var type:COMBAT) {
            var key=type.getDescriptionId();
            if(!saved.contains(key)) continue;
            var tag=saved.getCompound(key);
            var effect=MobEffectInstance.load(tag);
            if(effect!=null && effect.getEffect()==type) {
                float before=p.getAbsorptionAmount();
                boolean active=p.hasEffect(type);
                // Use vanilla merging for a newer effect. A veto on a missing effect is retried on login.
                if(!p.addEffect(effect) && !active) continue;
                // Vanilla grants a full new shield on add. Return only what was actually removed.
                if(type==ABSORPTION && !active) p.setAbsorptionAmount(before+tag.getFloat(LEFT));
            }
            saved.remove(key);
        }
        if(saved.isEmpty()) data.remove(SAVED);
    }

    private FfaEffects() {}
}
