package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

final class UiStyle {
    static final int ACCENT=0xffb8a5ff, SELECTED=0xff39324f, WHITE=0xfff3f5f7,
            MUTED=0xffa6b4c0, CT=0xff9cddff, T=0xffff9bbf;
    private static final ResourceLocation LOGO=ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/pixelstrike.png");

    private UiStyle() {}

    static void logo(GuiGraphics g,int x,int y,int size) {
        g.blit(LOGO,x,y,0,0,size,size,size,size);
    }
}
