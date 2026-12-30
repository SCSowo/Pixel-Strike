package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.HeadshotFeedback;
import java.util.Optional;
import java.util.function.Consumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Replace only the shooter's audio callback. TaCZ still updates the crosshair and kill count. */
@Pseudo
@Mixin(targets="com.tacz.guns.client.event.ClientHitMark",remap=false)
abstract class HeadshotSoundMixin {
    @Redirect(method="onEntityHurt",at=@At(value="INVOKE",ordinal=0,
            target="Ljava/util/Optional;ifPresent(Ljava/util/function/Consumer;)V"),require=0)
    private static void pixelstrike$head(Optional<Object> display,Consumer<Object> play,@Coerce Object event) {
        if(!HeadshotFeedback.replaces(event,false)) display.ifPresent(play);
    }

    @Redirect(method="onEntityKill",at=@At(value="INVOKE",ordinal=0,
            target="Ljava/util/Optional;ifPresent(Ljava/util/function/Consumer;)V"),require=0)
    private static void pixelstrike$kill(Optional<Object> display,Consumer<Object> play,@Coerce Object event) {
        if(!HeadshotFeedback.replaces(event,true)) display.ifPresent(play);
    }
}
