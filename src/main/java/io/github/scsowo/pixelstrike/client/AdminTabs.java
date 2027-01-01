package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Shared header for the inventory and AI configuration screens. */
final class AdminTabs {
    private AdminTabs() {}

    static void heading(GuiGraphics g,VanillaIcons icon,Component title) {
        RoomChrome.background(g);
        g.fill(0,0,MenuPage.W,36,0xf0101122);
        var font=Minecraft.getInstance().font;
        icon.draw(g,14,13,13,ACCENT);
        g.drawString(font,MapScreen.shorten(font,title.getString(),49),35,15,WHITE,false);
    }

    static Button tab(int left,int width,Component label,VanillaIcons icon,boolean selected,Runnable click) {
        return new Button(left,6,width,25,label,b->click.run(),s->s.get()) {
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                var font=Minecraft.getInstance().font;
                boolean lit=selected || isHoveredOrFocused();
                int ink=lit?WHITE:0xffb1b0ca;
                if(lit) g.fill(left,6,left+width,31,selected?SELECTED:0xff32324b);
                if(selected) g.fill(left+3,29,left+width-3,31,ACCENT);
                String name=MapScreen.shorten(font,label.getString(),width-20);
                int x=left+(width-16-font.width(name))/2;
                icon.draw(g,x,12,12,ink);
                g.drawString(font,name,x+16,15,ink,false);
            }
        };
    }
}
