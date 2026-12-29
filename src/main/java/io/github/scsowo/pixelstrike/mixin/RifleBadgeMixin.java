package io.github.scsowo.pixelstrike.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.scsowo.pixelstrike.demo.CompetitiveGuns;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.tacz.guns.client.renderer.item.GunItemRendererWrapper",remap=false)
abstract class RifleBadgeMixin {
    @Inject(method={"renderByItem","m_108829_"},at=@At("TAIL"),require=0)
    private void pixelstrike$badge(ItemStack stack,ItemDisplayContext view,PoseStack pose,
                                   MultiBufferSource buffers,int light,int overlay,CallbackInfo ci) {
        if(view!=ItemDisplayContext.GUI || !stack.hasTag()
                || !CompetitiveGuns.isBuiltInRifle(stack.getTag().getString("GunId"))) return;

        // TaCZ has restored the unit item pose. Use the transparent strip above the gun.
        pose.pushPose();
        pose.translate(0,1,.55);
        pose.scale(1/32f,-1/32f,1);
        var m=pose.last().pose();
        var v=buffers.getBuffer(RenderType.gui());
        pixelstrike$rect(v,m,0,0,6,7,0xff196fcf);
        pixelstrike$rect(v,m,6,0,12,7,0xff293b82);
        // P
        pixelstrike$rect(v,m,1,1,2,6,-1);
        pixelstrike$rect(v,m,2,1,5,2,-1);
        pixelstrike$rect(v,m,4,2,5,3,-1);
        pixelstrike$rect(v,m,2,3,5,4,-1);
        // S
        pixelstrike$rect(v,m,7,1,11,2,-1);
        pixelstrike$rect(v,m,7,2,8,3,-1);
        pixelstrike$rect(v,m,7,3,11,4,-1);
        pixelstrike$rect(v,m,10,4,11,5,-1);
        pixelstrike$rect(v,m,7,5,11,6,-1);
        pose.popPose();
    }

    @Unique
    private static void pixelstrike$rect(VertexConsumer v,Matrix4f m,int x,int y,int right,int bottom,int color) {
        v.vertex(m,right,bottom,0).color(color).endVertex();
        v.vertex(m,right,y,0).color(color).endVertex();
        v.vertex(m,x,y,0).color(color).endVertex();
        v.vertex(m,x,bottom,0).color(color).endVertex();
    }
}
