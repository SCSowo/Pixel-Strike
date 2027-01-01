package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Use the same viewport for the room, its subpages and their hit boxes. */
abstract class MenuPage extends Screen {
    static final int W=550,H=306;
    MenuPage(Component title) {super(title);}

    void drawAdminSearch(GuiGraphics g,EditBox field,int left) {
        drawAdminSearch(g,field,left,W-12);
    }
    void drawAdminSearch(GuiGraphics g,EditBox field,int left,int right) {
        int y=field.getY(),dim=field.active?0xffb1b0ca:0xff797989;
        g.fill(left,y-6,right,y+14,0xff171627);
        g.renderOutline(left,y-6,right-left,20,field.isFocused()?ACCENT:0xff393951);
        g.renderOutline(left+6,y,6,6,dim);
        for(int i=0;i<3;i++) g.fill(left+11+i,y+5+i,left+13+i,y+6+i,dim);
        if(!field.isFocused() && field.getValue().isEmpty())
            g.drawString(font,field.getMessage(),field.getX(),y,dim,false);
    }
    static float scale(int width,int height) {
        return Math.min(1.35f,Math.min((width-12f)/W,(height-12f)/H));
    }
    private float scale() {return scale(width,height);}
    double localX(double x) {return (x-width*.5)/scale()+W*.5;}
    double localY(double y) {return (y-height*.5)/scale()+H*.5;}

    static void background(GuiGraphics g) {
        g.fillGradient(0,0,W,H,0xfa172132,0xfa0c111c);
        g.fill(0,0,W,1,ACCENT);
    }
    void heading(GuiGraphics g,Component label) {
        logo(g,12,8,26);
        g.drawString(font,label,47,16,WHITE,false);
        g.fill(12,41,W-12,42,0xff36485f);
    }
    Button button(int x,int y,int w,Component caption,Runnable click) {
        return action(x,y,w,20,ItemStack.EMPTY,caption,0,click);
    }
    Button action(int x,int y,int w,int h,ItemStack icon,Component caption,int accent,Runnable click) {
        return addRenderableWidget(new Button(x,y,w,h,caption,b->click.run(),message->message.get()) {
            @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                boolean over=active && isHoveredOrFocused();
                int fill=!active?0xff182332:accent!=0?(over?WHITE:accent):over?SELECTED:0xff243045;
                int ink=!active?MUTED:accent!=0?0xff101927:over?ACCENT:WHITE;
                int mid=y+h/2;
                g.fill(x,y,x+w,y+h,fill);
                if(icon.isEmpty()) g.drawCenteredString(font,getMessage(),x+w/2,mid-4,ink);
                else if(h>60) {
                    g.renderItem(icon,x+w/2-8,mid-21);
                    g.drawCenteredString(font,caption,x+w/2,mid+8,ink);
                } else {
                    g.renderItem(icon,x+8,mid-8);
                    g.drawString(font,caption,x+34,mid-4,ink,false);
                    if(w>185) g.drawString(font,ArenaScreen.tr("next"),x+w-16,mid-4,ACCENT,false);
                }
            }
        });
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        renderBackground(g);
        float s=scale();
        var pose=g.pose();
        pose.pushPose();
        pose.translate((width-W*s)/2,(height-H*s)/2,0);
        pose.scale(s,s,1);
        background(g);
        renderPage(g,(int)Math.floor(localX(mx)),(int)Math.floor(localY(my)),partial);
        pose.popPose();
    }
    void renderPage(GuiGraphics g,int mx,int my,float partial) {super.render(g,mx,my,partial);}
    @Override public boolean mouseClicked(double x,double y,int button) {
        return super.mouseClicked(localX(x),localY(y),button);
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        return super.mouseReleased(localX(x),localY(y),button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        return super.mouseDragged(localX(x),localY(y),button,dx/scale(),dy/scale());
    }
    @Override public boolean isPauseScreen() {return false;}
}
