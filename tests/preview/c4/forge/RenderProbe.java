package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import java.io.File;

@Mod.EventBusSubscriber(modid="pixelstrike",value=Dist.CLIENT)
public class RenderProbe {
    private static int frames;

    @SubscribeEvent public static void render(ScreenEvent.Render.Post event) throws Exception {
        if(!Boolean.getBoolean("pixelstrike.captureC4") || !(event.getScreen() instanceof TitleScreen)) return;
        var mc=Minecraft.getInstance();
        if(mc.getOverlay()!=null || ++frames<4) return;
        if(frames>4) return;
        var gui=event.getGuiGraphics();
        var target=mc.getMainRenderTarget();
        int w=target.width,h=target.height;
        int W=gui.guiWidth(),H=gui.guiHeight();
        System.out.println("C4_PROBE framebuffer "+w+"x"+h);
        gui.flush();
        RenderSystem.clearColor(.04f,.08f,.12f,1);
        RenderSystem.clear(16640,Minecraft.ON_OSX);
        gui.fillGradient(0,0,W,H,0xff162636,0xff07141f);
        gui.drawString(mc.font,"PIXEL STRIKE   /   C4      +      MINECRAFT  1.20.1",20,18,0xff7bf9ca);
        String[] labels={"原版红石块","安放完成","外壳开裂","拆除引信"};
        for(int i=0;i<4;i++) {
            int x=i*W/4;
            gui.fill(x+5,51,x+W/4-5,H-53,0xff25394b);
            gui.drawCenteredString(mc.font,"0"+(i+1)+"    "+labels[i],x+W/8,H-34,0xffffffff);
        }
        gui.flush();
        var stack=RenderSystem.getModelViewStack();
        stack.pushPose();
        RenderSystem.backupProjectionMatrix();
        try {
            stack.setIdentity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.enableDepthTest();
            RenderSystem.clear(256,Minecraft.ON_OSX);
            Lighting.setupFor3DItems();
            for(int i=0;i<4;i++) {
                RenderSystem.viewport(w*i/4,h/2-w/8,w/4,w/4);
                var proj=new Matrix4f().ortho(-8.2f,8.2f,-8.2f,8.2f,.1f,80).lookAt(13,17,21,0,0,0,0,1,0);
                RenderSystem.setProjectionMatrix(proj,VertexSorting.DISTANCE_TO_ORIGIN);
                var pose=new PoseStack();
                if(i==0) {
                    pose.translate(-4,-4,-4);
                    pose.scale(8,8,8);
                    mc.getBlockRenderer().renderSingleBlock(Blocks.REDSTONE_BLOCK.defaultBlockState(),
                            pose,gui.bufferSource(),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
                } else if(i==1) {
                    pose.scale(16,16,16);
                    ObjectiveDisplay.draw(pose,gui.bufferSource(),false,10,0);
                } else {
                    var rig=new ActionRig(100,i==2?13:65);
                    rig.ground(new ObjectiveHands.Mesh(pose,gui.bufferSource(),LightTexture.FULL_BRIGHT));
                }
                gui.bufferSource().endBatch();
            }
        } finally {
            RenderSystem.viewport(0,0,w,h);
            RenderSystem.restoreProjectionMatrix();
            stack.popPose();
            RenderSystem.applyModelViewMatrix();
        }
        try(var snap=Screenshot.takeScreenshot(target)) {
            snap.writeToFile(new File("compare.png"));
            int diff=0;
            for(int y=h/2-w/8;y<h/2+w/8;y++) for(int x=10;x<w/4-10;x++)
                if(snap.getPixelRGBA(x,y)!=snap.getPixelRGBA(x+w/4,y)) diff++;
            System.out.println("C4_PROBE closed block differences "+diff);
        }
        mc.stop();
    }
}
