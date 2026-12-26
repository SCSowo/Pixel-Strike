package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.scsowo.pixelstrike.demo.Defuse;
import io.github.scsowo.pixelstrike.demo.HoldClock;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.Minecraft;

final class ObjectiveDisplay {
    private static final ActionRig SPENT=new ActionRig(HoldClock.DURATION,HoldClock.DURATION);

    static void draw(PoseStack pose,MultiBufferSource buffers,boolean defused,float age,float partial) {
        var action=defused?SPENT:ObjectiveHands.dismantling(partial);
        if(action!=null) {
            // The operator already sees this same block in their close-up.
            if(!defused && ObjectiveHands.firstPerson()) return;
            pose.mulPose(com.mojang.math.Axis.YP.rotation(ObjectiveHands.facing()));
            float scale=Defuse.SIZE/8;
            pose.scale(scale,scale,scale);
            action.ground(new ObjectiveHands.Mesh(pose,buffers,LightTexture.FULL_BRIGHT));
            return;
        }
        // A short landing, with no change to the server's interaction bounds.
        float fall=Math.max(0,1-age/4);
        pose.translate(0,.16f*fall*fall,0);
        pose.scale(Defuse.SIZE,Defuse.SIZE,Defuse.SIZE);
        pose.translate(-.5,-.5,-.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(Blocks.REDSTONE_BLOCK.defaultBlockState(),
                pose,buffers,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
    }
}
