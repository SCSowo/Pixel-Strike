package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.ShopScreen;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Pseudo
@Mixin(targets="journeymap.client.feature.FeatureManager",remap=false)
abstract class JourneyRadarMixin {
    @Inject(method="isAllowed",at=@At("HEAD"),cancellable=true,require=0)
    private void pixelstrike$radar(@Coerce Object feature,CallbackInfoReturnable<Boolean> result) {
        if(feature instanceof Enum<?> f && f.name().equals("RadarPlayers") && ShopScreen.enrolled())
            result.setReturnValue(false);
    }
}
