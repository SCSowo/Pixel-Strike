package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** Camera-local smoke and flash effects that must survive a hidden HUD. */
final class UtilityOverlay {
    static final int FLASH_COLOR=0xfff9ed;
    private static final int W=24,H=14;
    private static final int[] shade=new int[(W+1)*(H+1)];

    private static void sample(Camera camera,long tick,float partial) {
        var eye=camera.getPosition();
        var look=camera.getLookVector();
        var left=camera.getLeftVector();
        var up=camera.getUpVector();
        double t=(tick+partial)*.027;
        // Low-frequency variation follows the world as the player turns. Alpha
        // is uniform across the near plane, including the corners at high FOV.
        for(int j=0;j<=H;j++) for(int i=0;i<=W;i++) {
            double u=1-i*2.0/W,v=(j*2.0/H-1)*H/W;
            double x=eye.x+look.x+u*left.x+v*up.x;
            double y=eye.y+look.y+u*left.y+v*up.y;
            double z=eye.z+look.z+u*left.z+v*up.z;
            double curl=11*Math.sin(2*x+1.3*z+t+Math.cos(3*y-t))
                    +8*Math.cos(3*y-2*z-t)+4*Math.sin(5*z+4*x+t);
            shade[j*(W+1)+i]=126+(int)(curl+7*v);
        }
    }

    static void draw(Camera camera,int alpha,long tick,float partial,int flash) {
        if(flash==255) alpha=0;
        if(alpha>0) sample(camera,tick,partial);
        var stack=RenderSystem.getModelViewStack();
        var projection=RenderSystem.getProjectionMatrix();
        var sorting=RenderSystem.getVertexSorting();
        var savedColor=RenderSystem.getShaderColor().clone();
        stack.pushPose();
        try {
            stack.setIdentity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f(),VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            var b=Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            if(alpha>0) for(int y=0;y<H;y++) for(int x=0;x<W;x++) {
                vertex(b,x,y,alpha);
                vertex(b,x+1,y,alpha);
                vertex(b,x+1,y+1,alpha);
                vertex(b,x,y+1,alpha);
            }
            if(flash>0) {
                int color=flash<<24|FLASH_COLOR;
                b.vertex(-1,-1,0).color(color).endVertex();
                b.vertex(1,-1,0).color(color).endVertex();
                b.vertex(1,1,0).color(color).endVertex();
                b.vertex(-1,1,0).color(color).endVertex();
            }
            BufferUploader.drawWithShader(b.end());
        } finally {
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.setShaderColor(savedColor[0],savedColor[1],savedColor[2],savedColor[3]);
            RenderSystem.setProjectionMatrix(projection,sorting);
            stack.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void vertex(BufferBuilder b,int x,int y,int alpha) {
        int c=shade[y*(W+1)+x];
        b.vertex(x*2f/W-1,y*2f/H-1,0).color(c-3,c,c+5,alpha).endVertex();
    }
}
