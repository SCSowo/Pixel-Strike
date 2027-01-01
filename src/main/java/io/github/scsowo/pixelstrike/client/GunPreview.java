package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/** An isolated inventory view of the actual stack, including the pack's attachments and finish. */
final class GunPreview {
    private final int X,Y,W,H;
    private static final Vector3f KEY=new Vector3f(-.4f,.8f,.6f).normalize(),FILL=new Vector3f(.5f,.2f,.8f).normalize();
    private final ItemStack stack;
    private float centerX,centerY,centerZ,fit,yaw,pitch,zoom,panX,panY;
    private boolean dragging;

    GunPreview(ItemStack stack) {
        this(stack,48,78,454,180);
    }
    GunPreview(ItemStack stack,int left,int top,int width,int height) {
        X=left;Y=top;W=width;H=height;
        this.stack=stack.copy();
        // A scope may activate Forge's stencil buffer. Resizing the main target while
        // drawing an attachment would wipe the menu, so let Forge do it on open.
        var target=Minecraft.getInstance().getMainRenderTarget();
        if(!target.isStencilEnabled()) {
            target.enableStencil();
            target.bindWrite(true);
        }
        reset();
    }
    void reset() {
        dragging=false;
        yaw=-13;
        pitch=9;
        zoom=1;
        panX=panY=0;
    }
    void turn(float degrees){yaw=Mth.wrapDegrees(yaw+degrees);}
    void zoom(double steps,double x,double y) {
        if(!inside(x,y)) {
            x=X+W*.5;
            y=Y+H*.5;
        }
        float old=zoom;
        zoom=Mth.clamp((float)(zoom*Math.pow(1.15,steps)),.5f,3f);
        float ratio=zoom/old;
        float limit=Math.max(0,zoom-1)*.5f;
        panX=Mth.clamp(panX*ratio+(float)(x-X-W*.5)*(1-ratio),-W*limit,W*limit);
        panY=Mth.clamp(panY*ratio+(float)(y-Y-H*.5)*(1-ratio),-H*limit,H*limit);
    }
    void zoom(double steps){zoom(steps,X+W*.5,Y+H*.5);}
    int percent(){return Math.round(zoom*100);}
    boolean inside(double x,double y) {return x>=X && x<X+W && y>=Y && y<Y+H;}
    boolean press(double x,double y,int button) {
        if(!inside(x,y)) return false;
        if(button==2) reset();
        else if(button==0) dragging=true;
        else return false;
        return true;
    }
    boolean drag(double dx,double dy) {
        if(!dragging) return false;
        turn((float)dx);
        pitch=Mth.clamp(pitch+(float)dy,-89,89);
        return true;
    }
    boolean release(){
        boolean held=dragging;
        dragging=false;
        return held;
    }

    // TaCZ checks camera distance even for FIXED items. Mark this pass as a GUI render
    // so an on-screen translation of hundreds of pixels doesn't select the distant LOD.
    private static Method guiMarker;
    private static boolean unsupported;
    private static void markGui() {
        if(unsupported) return;
        try {
            if(guiMarker==null) guiMarker=Class.forName("com.tacz.guns.util.RenderDistance").getMethod("markGuiRenderTimestamp");
            guiMarker.invoke(null);
        } catch(ReflectiveOperationException | LinkageError e) {
            unsupported=true;
        }
    }
    private void model(GuiGraphics g,PoseStack pose) {
        var mc=Minecraft.getInstance();
        markGui();
        mc.getItemRenderer().renderStatic(stack,ItemDisplayContext.FIXED,LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,pose,g.bufferSource(),mc.level,0);
        g.flush();
    }
    // TaCZ draws attachments into its own buffers. Measure side and top silhouettes
    // in one readback on open. The top view locates the rotation axis in depth.
    private void measure(GuiGraphics g) {
        final int w=320,h=128,unit=48;
        fit=H*.8f;
        var target=new TextureTarget(w,2*h,true,Minecraft.ON_OSX);
        try {
            target.enableStencil();
            target.setClearColor(0,0,0,0);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            RenderSystem.clear(org.lwjgl.opengl.GL11.GL_STENCIL_BUFFER_BIT,Minecraft.ON_OSX);
            for(int i=0;i<2;i++) {
                var pose=new PoseStack();
                // OpenGL stores the bottom row first. Side view below, top view above.
                pose.translate(g.guiWidth()*.5f,g.guiHeight()*(i==0?.75f:.25f),250);
                pose.last().pose().scale(unit*g.guiWidth()/(float)w,-unit*g.guiHeight()/(2f*h),unit);
                if(i==1) pose.mulPose(Axis.XN.rotationDegrees(90));
                model(g,pose);
            }
            try(var image=new NativeImage(w,2*h,false)) {
                RenderSystem.bindTexture(target.getColorTextureId());
                image.downloadTexture(0,false);
                int left=w,right=-1,low=h,high=-1,near=h,far=-1;
                for(int y=0;y<h;y++) for(int x=0;x<w;x++) {
                    if((image.getPixelRGBA(x,y)>>>24)>32) {
                        left=Math.min(left,x);right=Math.max(right,x);
                        low=Math.min(low,y);high=Math.max(high,y);
                    }
                    if((image.getPixelRGBA(x,y+h)>>>24)>32) {
                        near=Math.min(near,y);far=Math.max(far,y);
                    }
                }
                if(right>left && high>low) {
                    centerX=(left+right+1-w)/2f/unit;
                    centerY=(low+high+1-h)/2f/unit;
                    centerZ=(near+far+1-h)/2f/unit;
                    fit=Math.min((W-36f)/(right-left+1),(H-24f)/(high-low+1))*unit;
                }
            }
        } finally {
            target.destroyBuffers();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }
    void draw(GuiGraphics g) {
        g.flush();
        if(fit==0) measure(g);
        var pose=g.pose();
        var frame=pose.last().pose();
        // In 1.20.1 GuiGraphics scissors are in screen coordinates, before the menu transform.
        g.enableScissor(Math.round(frame.m30()+X*frame.m00()),Math.round(frame.m31()+Y*frame.m11()),
                Math.round(frame.m30()+(X+W)*frame.m00()),Math.round(frame.m31()+(Y+H)*frame.m11()));
        pose.pushPose();
        try {
            pose.translate(X+W/2f+panX,Y+H/2f+panY,250);
            float scale=fit*zoom;
            // Compress only position depth. Keep normals independent of the GUI's depth budget.
            pose.last().pose().scale(scale,-scale,scale*.22f);
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.translate(-centerX,-centerY,-centerZ);
            RenderSystem.setShaderLights(KEY,FILL);
            model(g,pose);
        } finally {
            Lighting.setupFor3DItems();
            pose.popPose();
            g.disableScissor();
        }
    }
}
