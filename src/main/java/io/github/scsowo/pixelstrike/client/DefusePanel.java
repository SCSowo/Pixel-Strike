package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.HoldClock;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;

/** Compact card above the hands, or below the crosshair in third person. */
final class DefusePanel {
    private static final int CT=0xff9cddff,TRACK=0xff505c6b;
    private DefusePanel() {}

    private static final PanelMotion motion=new PanelMotion();
    private static int duration,remaining;
    private static boolean planting,firstPerson;

    static void reset() { motion.reset(); }

    static boolean draw(GuiGraphics g,Font font,int activeDuration,int ms,boolean success,boolean plant) {
        boolean active=activeDuration>0;
        float open=motion.sample(net.minecraft.Util.getMillis(),active);
        if (active) {
            planting=plant;
            firstPerson=ObjectiveHands.firstPerson();
            duration=activeDuration;
            remaining=ms;
        } else if (success) remaining=0;
        if (open<=0) return active;
        int accent=planting?0xffff9bbf:CT;
        int glow=planting?0x00ff6699:0x0068beff;
        var label=Component.translatable(planting?"pixelstrike.hint.plant":duration==HoldClock.KIT_DURATION
                ? "pixelstrike.ui.defusing" : "pixelstrike.ui.defusing_no_kit");
        int width=Math.max(216,font.width(label)+80);
        float top=Math.max(45,ShopScreen.headerHeight()*BoardLayout.playerScale(g.guiWidth(),g.guiHeight())+5);
        float room=g.guiHeight()/2f-(firstPerson?top+10:58);
        float scale=Math.min(1f,Math.min((g.guiWidth()-12f)/width,room/52f));
        scale=Math.max(0.45f,scale);
        var pose=g.pose();
        pose.pushPose();
        float x=(g.guiWidth()-width*scale)/2f;
        float y=firstPerson?Math.max(top,g.guiHeight()*.24f-26*scale):g.guiHeight()/2f+12;
        // Reveal upward from the bottom edge, reversing smoothly on a quick re-press.
        g.enableScissor((int)x,(int)(y+52*scale*(1-open)),
                (int)Math.ceil(x+width*scale),(int)Math.ceil(y+52*scale));
        pose.translate(x,y+10*scale*(1-open),0);
        pose.scale(scale,scale,1);
        g.fillGradient(2,0,width-2,52,0xe51b222d,0xe9121824);
        edge(g,2,34,0x40000000|glow,glow);
        edge(g,width-34,width-2,glow,0x40000000|glow);
        g.fill(0,2,2,50,accent);
        g.fill(width-2,2,width,50,accent);
        int cx=40,cy=26;
        float progress=Math.max(0,Math.min(1,1-remaining/(duration*50f)));
        ring(g,cx,cy,1,TRACK);
        ring(g,cx,cy,progress,accent);
        g.fill(69,25,width-22,27,TRACK);
        HudBar.fill(g::fill,69,25,width-91,2,progress,accent);
        g.flush();
        RoundBanner.icon(g,cx,cy,!planting && duration==HoldClock.KIT_DURATION,1.45f);
        g.drawString(font,label,69,9,0xfff6f9ff,false);
        String text=HoldClock.time(remaining);
        g.drawString(font,text,width-22-font.width(text),34,0xffe3f4ff,false);
        g.flush();
        g.disableScissor();
        pose.popPose();
        return true;
    }

    private static void edge(GuiGraphics g,int left,int right,int a,int b) {
        var buffer=g.bufferSource().getBuffer(RenderType.gui());
        var matrix=g.pose().last().pose();
        buffer.vertex(matrix,right,52,0).color(b).endVertex();
        buffer.vertex(matrix,right,0,0).color(b).endVertex();
        buffer.vertex(matrix,left,0,0).color(a).endVertex();
        buffer.vertex(matrix,left,52,0).color(a).endVertex();
    }

    // Keep the track and fill on the same mesh. Only the two growing ends move.
    private static void ring(GuiGraphics g,int x,int y,double progress,int color) {
        if (progress<=0) return;
        var buffer=g.bufferSource().getBuffer(RenderType.gui());
        var matrix=g.pose().last().pose();
        double end=50*progress;
        int n=(int)Math.ceil(end);
        float ax=(float)-Math.sin(Math.PI*progress),ay=(float)Math.cos(Math.PI*progress);
        int a=highlight(color,0);
        for (int i=1-n;i<=n;i++) {
            double angle=Math.PI*Math.min(i,end)/50;
            float bx=(float)Math.sin(angle),by=(float)Math.cos(angle);
            int b=highlight(color,Math.max(0,end-Math.abs(i)));
            buffer.vertex(matrix,x+ax*21,y+ay*21,0).color(a).endVertex();
            buffer.vertex(matrix,x+bx*21,y+by*21,0).color(b).endVertex();
            buffer.vertex(matrix,x+bx*17,y+by*17,0).color(b).endVertex();
            buffer.vertex(matrix,x+ax*17,y+ay*17,0).color(a).endVertex();
            ax=bx;ay=by;a=b;
        }
    }

    private static int highlight(int color,double distance) {
        if(color==TRACK || distance>=5) return color;
        double strength=.75*(1-distance/5);
        int r=(int)((255-(color>>16&255))*strength);
        int g=(int)((255-(color>>8&255))*strength);
        int b=(int)((255-(color&255))*strength);
        return color+(r<<16)+(g<<8)+b;
    }
}
