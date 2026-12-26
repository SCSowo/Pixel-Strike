package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;

/** Minecraft pixel fonts, player skins and the unfiltered review sprite sheet. */
record ReviewPainter(GuiGraphics graphics,Minecraft mc) implements ReviewPanel.Surface {
    private static final ResourceLocation ATLAS=ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/review.png");

    @Override public void fill(int x,int y,int x2,int y2,int color) {
        graphics.fill(x,y,x2,y2,color);
    }
    private static final net.minecraft.world.item.ItemStack REDSTONE =
            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.REDSTONE_BLOCK);

    @Override public void redstone(int x,int y) {
        graphics.renderItem(REDSTONE,x,y);
    }
    @Override public void logo(int x,int y,int size) {
        UiStyle.logo(graphics,x,y,size);
    }
    @Override public void art(int x,int y,int u,int v,int w,int h) {
        graphics.blit(ATLAS,x,y,(float)u,(float)v,w,h,36,16);
    }
    @Override public void outcome(int x,int y,char reason,float scale) {
        RoundBanner.outcome(graphics,x,y,reason,scale);
    }
    @Override public void face(UUID id,int x,int y,int size) {
        MatchView.face(graphics,mc,id,x,y,size);
    }
    @Override public String tr(String key,Object... values) {
        return Component.translatable("pixelstrike."+key,values).getString();
    }
    @Override public void text(String s,int x,int y,int width,float scale,boolean centered,int color) {
        var font=mc.font;
        var label=font.plainSubstrByWidth(s,(int)(width/scale));
        var pose=graphics.pose();
        pose.pushPose();
        pose.translate(x,y,0);
        pose.scale(scale,scale,1);
        graphics.drawString(font,label,centered?-font.width(label)/2:0,0,color,scale>1);
        pose.popPose();
    }
}
