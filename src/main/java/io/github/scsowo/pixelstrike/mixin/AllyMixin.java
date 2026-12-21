package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.*;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=Minecraft.class,remap=false)
abstract class AllyMixin {
    @Inject(method={"shouldEntityAppearGlowing","m_91314_"},at=@At("HEAD"),cancellable=true,require=1)
    private void pixelstrike$ally(net.minecraft.world.entity.Entity e,CallbackInfoReturnable<Boolean> ci) {
        Boolean glow=MatchView.outline(e).visible;
        if(glow!=null) ci.setReturnValue(glow);
    }
}
