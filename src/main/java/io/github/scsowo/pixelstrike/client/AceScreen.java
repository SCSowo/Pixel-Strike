package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A two-page joke during the result countdown. Both buttons are local. */
final class AceScreen extends Screen {
    private static final String[] MARK={
        "............###################...##################",
        "...........#####################.####################",
        "...........#.#####################.##################",
        "..........#...###################...##################",
        "..........#...###################...##################",
        ".........#.....######............#...#####...........#",
        ".........#.....######...........#....######.........#",
        "........#...#...######..........#.....#####.........#",
        "........#...#...#################.....##################",
        ".......#...###...######.........#......##################",
        ".......#...###...######.........#......##################",
        "......#...#####...######.........#......##################",
        "......#...#####...######.........#......##################",
        ".....#...#####.#...######.........#......#####...........#",
        ".....#...#####.#...######.........#......######.........#",
        "....#...#####...#...######.........#......#####.........#",
        "....#...#####...#...###################...##################",
        "...#...#####.#...#...###################...##################",
        "...#...#####.#...#...###################...##################",
        "..#...#####...#...#...###################...##################",
        "..#...#####...#...#...###################...##################",
        ".#...###########...#..#.................#...#................#",
        "..#..##########....#.#.................#...#................#",
        "..#.###########.....##.................#..##................#",
        "...###########......###################...##################"
    };
    private final Component fact;
    private boolean revealed;
    private float scale;

    AceScreen(String player) {
        super(text("alert"));
        fact=Component.translatable("pixelstrike.ui.fact_ace",player);
    }

    private static Component text(String key) {return Component.translatable("pixelstrike.ace."+key);}
    private Component heading() {return revealed ? text("reveal") : title;}
    private Component subtitle() {return text(revealed ? "salute" : "stop");}
    private Component detail() {return revealed ? fact : text("notice");}

    @Override public Component getNarrationMessage() {
        return heading().copy().append("\n").append(subtitle()).append("\n").append(detail());
    }

    @Override public boolean isPauseScreen() {return false;}

    @Override protected void init() {
        scale=Math.min(width/360f,height/300f);
        int w=Math.round(68*scale),h=Math.round(19*scale);
        setInitialFocus(addRenderableWidget(new Action((width-w)/2,Math.round(height*.85f)-h/2,w,h,false)));
        int back=Math.round(36*scale);
        addRenderableWidget(new Action(width-width/30-back,Math.round(height*.087f)-h/2,back,h,true));
    }

    private void advance() {
        if(revealed) {onClose();return;}
        revealed=true;
        triggerImmediateNarration(true);
    }

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial) {
        g.fill(0,0,width,height,0xffcf383e);
        int margin=width/38,line=height/23;
        g.fill(margin,line,width-margin,line+1,0x99ffffff);
        g.fill(margin,height-line-1,width-margin,height-line,0x99ffffff);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(width*.5f,height*.333f,0);
        pose.scale(1.24f*scale,1.24f*scale,1);
        pose.translate(-31.5f,-12.5f,0);
        g.drawManaged(()->mark(g));
        pose.popPose();
        label(g,heading(),width*.5f,height*.46f,2.32f,width*.92f);
        label(g,subtitle(),width*.5f,height*.55f,1.10f,width*.92f);
        label(g,detail(),width*.5f,height*.59f,revealed?.76f:.66f,width*.92f);
        super.render(g,mouseX,mouseY,partial);
    }

    // Batch contiguous runs into a single draw, including the hollow bevels.
    private static void mark(GuiGraphics g) {
        for(int y=0;y<MARK.length;y++) {
            String row=MARK[y];
            for(int start=row.indexOf('#');start>=0;) {
                int end=row.indexOf('.',start);
                if(end<0) end=row.length();
                g.fill(start,y,end,y+1,0xffffffff);
                start=row.indexOf('#',end);
            }
        }
    }

    private void label(GuiGraphics g,Component value,float x,float y,float size,float limit) {
        int length=font.width(value);
        float zoom=Math.min(limit/Math.max(1,length),size*scale);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x-length*zoom*.5f,y-4*zoom,0);
        pose.scale(zoom,zoom,1);
        g.drawString(font,value,0,0,0xffffffff,false);
        pose.popPose();
    }

    private final class Action extends Button {
        private final boolean back;

        Action(int x,int y,int w,int h,boolean back) {
            super(x,y,w,h,Component.translatable(back?"gui.back":"gui.continue"),
                    b->{if(back) AceScreen.this.onClose(); else advance();},DEFAULT_NARRATION);
            this.back=back;
        }

        @Override protected void renderWidget(GuiGraphics g,int mouseX,int mouseY,float partial) {
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            if(back) {
                if(isHoveredOrFocused()) g.fill(x,y,x+w,y+h,0x20ffffff);
                int step=Math.max(1,Math.round(scale));
                for(int i=-4;i<=4;i++) {
                    int u=x+step*(3+Math.abs(i)),v=y+h/2+i*step;
                    g.fill(u,v,u+step*2,v+step,0xffffffff);
                }
                label(g,getMessage(),x+w*.65f,y+h*.5f,.64f,w*.58f);
            } else {
                g.fill(x,y,x+w,y+h,isHoveredOrFocused()?0x44ffffff:0x30ffffff);
                g.renderOutline(x,y,w,h,isHoveredOrFocused()?0xffffffff:0xaaffffff);
                label(g,getMessage(),x+w*.5f,y+h*.5f,.81f,w-4);
            }
        }
    }
}
