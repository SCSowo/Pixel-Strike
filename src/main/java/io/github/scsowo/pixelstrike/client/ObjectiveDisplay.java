package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import io.github.scsowo.pixelstrike.demo.Defuse;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

final class ObjectiveDisplay {
    static void draw(PoseStack pose,String digits,int color,float yaw) {
        int w=TimerFace.width(digits);
        float scale=Math.min(.029f,.398f/w);
        RenderSystem.enableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var b=Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        for(int side=0;side<5;side++) {
            pose.pushPose();
            if(side==4) {
                pose.mulPose(Axis.XP.rotationDegrees(-90));
                pose.mulPose(Axis.ZP.rotationDegrees(180-90*Math.round(yaw/90f)));
            } else pose.mulPose(Axis.YP.rotationDegrees(90*side));
            pose.translate(0,0,Defuse.SIZE/2+.004);
            pose.scale(scale,scale,scale);
            var matrix=pose.last().pose();
            // Adjacent runs share edges, so a backing plate cannot hide the numerals.
            for(int y=0;y<9;y++) {
                for(int x=0;x<w;) {
                    boolean lit=TimerFace.lit(digits,x,y);
                    int end=x+1;
                    while(end<w && TimerFace.lit(digits,end,y)==lit) end++;
                    int rgb=lit?color:0x100e15;
                    float l=x-w*.5f,r=end-w*.5f,t=4.5f-y;
                    vertex(b,matrix,l,t-1,rgb);
                    vertex(b,matrix,r,t-1,rgb);
                    vertex(b,matrix,r,t,rgb);
                    vertex(b,matrix,l,t,rgb);
                    x=end;
                }
            }
            pose.popPose();
        }
        BufferUploader.drawWithShader(b.end());
    }
    private static void vertex(BufferBuilder b,Matrix4f m,float x,float y,int rgb) {
        b.vertex(m,x,y,0).color(rgb>>16&255,rgb>>8&255,rgb&255,255).endVertex();
    }
}
