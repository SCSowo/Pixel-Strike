package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Acknowledgement for an operator stop. The server has already restored the arena. */
final class MatchTerminatedScreen extends Screen {
    private static final Component REASON=Component.translatable("pixelstrike.security.intervention");
    private float scale;

    MatchTerminatedScreen() {
        super(Component.translatable("pixelstrike.security.terminated"));
    }

    @Override public Component getNarrationMessage() {
        return title.copy().append("\n").append(REASON);
    }

    @Override public boolean isPauseScreen() {return false;}
    @Override public boolean shouldCloseOnEsc() {return false;}

    @Override protected void init() {
        scale=Math.min(width/320f,height/260f);
        int w=Math.round(108*scale),h=Math.round(24*scale);
        var button=addRenderableWidget(new ContinueButton((width-w)/2,Math.round(height*.84f)-h/2,w,h));
        setInitialFocus(button);
    }

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial) {
        g.fillGradient(0,0,width,height,0xffd43843,0xffad2035);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(width*.5f,height*.26f,0);
        pose.scale(scale,scale,1);
        crest(g);
        pose.popPose();
        label(g,title,width*.5f,height*.485f,2.55f,0xffffffff);
        label(g,REASON,width*.5f,height*.607f,1.15f,0xffffe6e8);
        super.render(g,mouseX,mouseY,partial);
    }

    private void label(GuiGraphics g,Component text,float centerX,float centerY,float size,int color) {
        var pose=g.pose();
        float zoom=Math.min(size*scale,(width-24f)/Math.max(1,font.width(text)));
        pose.pushPose();
        pose.translate(centerX,centerY,0);
        pose.scale(zoom,zoom,1);
        g.drawCenteredString(font,text,0,-font.lineHeight/2,color);
        pose.popPose();
    }

    // Step the shield in whole pixels around the same split cube as the F6 lobby.
    private static void crest(GuiGraphics g) {
        shield(g,3,0xff851f37);
        shield(g,0,0xfffff3f5);
        g.pose().pushPose();
        g.pose().scale(.91f,.91f,1);
        shield(g,0,0xff030431);
        g.pose().popPose();
        UiStyle.logo(g,-18,-22,36);
        g.fill(-8,18,0,20,UiStyle.CT);
        g.fill(0,18,8,20,UiStyle.T);
        for(int i=0;i<3;i++) {
            int end=56-7*i,y=-10+6*i;
            g.fill(34,y,end,y+3,0xffffeff2);
            g.fill(-end,y,-34,y+3,0xffffeff2);
        }
    }

    private static void shield(GuiGraphics g,int y,int color) {
        g.fill(-27,y-24,27,y+10,color);
        g.fill(-21,y-27,21,y-24,color);
        g.fill(-12,y-30,12,y-27,color);
        for(int i=0;i<8;i++) {
            int half=24-i*3;
            g.fill(-half,y+10+3*i,half,y+13+3*i,color);
        }
    }

    private final class ContinueButton extends Button {
        ContinueButton(int x,int y,int w,int h) {
            super(x,y,w,h,Component.translatable("gui.continue"),b->MatchTerminatedScreen.this.onClose(),DEFAULT_NARRATION);
        }

        @Override protected void renderWidget(GuiGraphics g,int mouseX,int mouseY,float partial) {
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            boolean over=isHoveredOrFocused();
            g.fill(x,y+2,x+w,y+h+2,0x600c0923);
            g.fill(x,y,x+w,y+h,over?0xffffffff:0xffffc1c7);
            g.fill(x+1,y+1,x+w-1,y+h-1,over?0xffec6471:0xffd94d5a);
            label(g,getMessage(),x+w*.5f,y+h*.5f,1.18f,0xffffffff);
        }
    }
}
