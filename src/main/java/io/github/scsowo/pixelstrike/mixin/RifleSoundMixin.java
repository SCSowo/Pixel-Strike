package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.demo.CompetitiveGuns;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets="com.tacz.guns.client.sound.SoundPlayManager",remap=false)
abstract class RifleSoundMixin {
    @ModifyVariable(method="playAnimationSound",at=@At("HEAD"),argsOnly=true,ordinal=0,require=0)
    private static ResourceLocation pixelstrike$animationCue(ResourceLocation cue,Entity source) {
        if(!(source instanceof LivingEntity holder)) return cue;
        var tag=holder.getMainHandItem().getTag();
        return tag==null?cue:CompetitiveGuns.animationSound(tag.getString("GunId"),cue);
    }
}
