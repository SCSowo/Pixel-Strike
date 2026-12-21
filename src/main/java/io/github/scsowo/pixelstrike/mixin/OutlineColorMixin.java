package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.MatchView;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=Entity.class,remap=false)
abstract class OutlineColorMixin {
    @Inject(method={"getTeamColor","m_19876_"},at=@At("HEAD"),cancellable=true,require=1)
    private void pixelstrike$outlineColor(CallbackInfoReturnable<Integer> ci) {
        var entity=(Entity)(Object)this;
        if(!(entity.level() instanceof net.minecraft.client.multiplayer.ClientLevel)) return;
        var outline=MatchView.outline(entity);
        if(Boolean.TRUE.equals(outline.visible)) ci.setReturnValue(outline.rgb);
    }
}
