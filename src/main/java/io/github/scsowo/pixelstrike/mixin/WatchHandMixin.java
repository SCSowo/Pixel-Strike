package io.github.scsowo.pixelstrike.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.scsowo.pixelstrike.client.WatchScope;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=GameRenderer.class,remap=false)
abstract class WatchHandMixin {
    // Spectators skip renderHandsWithItems. Use the same depth pass and projection, before screen effects.
    @Inject(method={"renderItemInHand","m_109120_"},at={
            @At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V",ordinal=0),
            @At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/PoseStack;m_85849_()V",ordinal=0)},require=0)
    private void pixelstrike$watchHand(PoseStack pose,Camera camera,float partial,CallbackInfo ci) {
        WatchScope.render(camera,partial);
    }
}
