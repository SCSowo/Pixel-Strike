package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.MatchView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Optional client fallback for queued GD656 overlays and broadcasts bypassing sendToPlayer. */
@Pseudo
@Mixin(targets="org.mods.gd656killicon.client.render.HudElementManager",remap=false)
abstract class KillIconHudMixin {
    @Inject(method="onRenderGuiOverlay(Lnet/minecraft/client/gui/GuiGraphics;FZ)V",
            at=@At("HEAD"),cancellable=true,require=0)
    private static void pixelstrike$avoidDuplicateHud(CallbackInfo ci) {
        if(MatchView.showingFrags()) ci.cancel();
    }
}
