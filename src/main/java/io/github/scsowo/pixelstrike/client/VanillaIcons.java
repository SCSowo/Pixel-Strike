package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Resolve models, fonts and GUI sheets through the player's active resource packs. */
enum VanillaIcons {
    HOME(Items.COMPASS), BATTLE(Items.IRON_SWORD), BOX(Items.CHEST), TROPHY(Items.WRITABLE_BOOK), MAP(Items.MAP),
    RUN(Items.IRON_BOOTS), BOT(Items.CREEPER_HEAD), NAME_TAG(Items.NAME_TAG), GUN(Items.CROSSBOW), FLAG(Items.WHITE_BANNER),
    PINK_FLAG(Items.PINK_BANNER), BLUE_FLAG(Items.LIGHT_BLUE_BANNER), EYE(Items.ENDER_EYE),
    TRASH(Items.BARRIER), MVP(Items.NETHER_STAR), KNIFE(Items.IRON_SWORD), SHIELD(Items.SHIELD),
    GEAR, SWAP, MORE, NEXT, DOWN, PLAY;

    private static final ResourceLocation PACKS=gui("resource_packs"), STATS=gui("container/stats_icons"), HUD=gui("icons"),
            SOCIAL=gui("social_interactions"), CHECKBOX=gui("checkbox"), CHECK=gui("checkmark");
    private static final ResourceLocation MAP_ICONS=ResourceLocation.fromNamespaceAndPath("minecraft","textures/map/map_icons.png");
    private static final ResourceLocation HOPPER=ResourceLocation.fromNamespaceAndPath("minecraft","textures/item/hopper.png");
    private static final Component SETTINGS=Component.literal("⚙").withStyle(ChatFormatting.BOLD),
            EXCHANGE=Component.literal("⇄"), DOTS=Component.literal("...");
    private final ItemStack item;

    VanillaIcons() {item=ItemStack.EMPTY;}
    VanillaIcons(Item item) {this.item=new ItemStack(item);}

    private static ResourceLocation gui(String name) {
        return ResourceLocation.fromNamespaceAndPath("minecraft","textures/gui/"+name+".png");
    }

    void draw(GuiGraphics g,int x,int y,int size,int color) {
        switch(this) {
            case NEXT,PLAY -> arrow(g,x,y,size,0,color);
            case DOWN -> arrow(g,x,y,size,90,color);
            case GEAR -> symbol(g,SETTINGS,x,y,size,color);
            case SWAP -> symbol(g,EXCHANGE,x,y,size,color);
            case MORE -> symbol(g,DOTS,x,y-size/4,size,color);
            default -> {
                // renderItem adds 150 in GUI space. Keep the icon below menu popovers.
                var pose=g.pose();
                pose.pushPose();
                pose.translate(x+size*.5f,y+size*.5f,-125);
                pose.scale(size/16f,size/16f,1);
                g.renderItem(item,-8,-8);
                if(this==BATTLE) {
                    pose.translate(0,0,2);
                    pose.mulPose(Axis.ZP.rotationDegrees(-90));
                    g.renderItem(item,-8,-8);
                }
                pose.popPose();
            }
        }
    }

    private static void symbol(GuiGraphics g,Component value,int x,int y,int size,int color) {
        var font=Minecraft.getInstance().font;
        var pose=g.pose();
        float scale=(float)size/Math.max(8,font.width(value));
        pose.pushPose();
        pose.translate(x+size*.5f,y+size*.5f,0);
        pose.scale(scale,scale,1);
        g.drawString(font,value,-font.width(value)/2,-4,color,false);
        pose.popPose();
    }

    // Resource pack move arrow, centered inside the original square hit area.
    static void arrow(GuiGraphics g,int x,int y,int size,int degrees,int color) {
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x+size*.5f,y+size*.5f,0);
        if(degrees!=0) pose.mulPose(Axis.ZP.rotationDegrees(degrees));
        pose.scale(size/22f,size/22f,1);
        tint(g,color);
        g.blit(PACKS,-7,-11,10,5,14,22);
        g.setColor(1,1,1,1);
        pose.popPose();
    }

    static void sort(GuiGraphics g,int cx,int cy,boolean ascending,int color) {
        tint(g,color);
        g.blit(STATS,cx-4,cy-2,9,5,ascending?40f:22f,ascending?5f:6f,11,7,128,128);
        g.setColor(1,1,1,1);
    }

    private static void tint(GuiGraphics g,int color) {
        g.setColor((color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f,1);
    }

    static void search(GuiGraphics g,int x,int y) {
        g.blit(SOCIAL,x,y,11,11,243f,1f,12,12,256,256);
    }

    // The hopper sprite is dark iron. Lift it only on the dark background, independently of hover.
    static void filter(GuiGraphics g,int x,int y,int size,boolean selected) {
        if(!selected) g.setColor(2.1f,2.1f,2.1f,1);
        g.blit(HOPPER,x,y,size,size,0f,0f,16,16,16,16);
        if(!selected) g.setColor(1,1,1,1);
    }

    static void checkbox(GuiGraphics g,int cx,int cy,boolean on,boolean hover) {
        g.blit(CHECKBOX,cx-7,cy-7,14,14,hover?20f:0f,on?20f:0f,20,20,64,64);
    }

    static void check(GuiGraphics g,int x,int y) {
        g.blit(CHECK,x,y,0,0,9,8,9,8);
    }

    static void crosshair(GuiGraphics g,int cx,int cy) {
        g.blit(HUD,cx-7,cy-7,0,0,15,15);
    }

    static void mapMark(GuiGraphics g,int x,int y,int size,int argb,boolean death) {
        int alpha=argb>>>24;
        if(alpha==0) return;
        if(alpha<255) RenderSystem.enableBlend();
        g.setColor((argb>>16&255)/255f,(argb>>8&255)/255f,(argb&255)/255f,alpha/255f);
        // The vanilla map's white cross and dot keep their black contour when tinted.
        g.blit(MAP_ICONS,x-size/2,y-size/2,size,size,death?32f:48f,0,8,8,128,128);
        g.setColor(1,1,1,1);
        if(alpha<255) RenderSystem.disableBlend();
    }

    static void pointer(GuiGraphics g,int x,int y,float degrees,int color) {
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x,y,0);
        pose.mulPose(Axis.ZP.rotationDegrees(degrees));
        tint(g,color);
        g.blit(MAP_ICONS,-6,-7,12,14,0,0,8,8,128,128);
        g.setColor(1,1,1,1);
        pose.popPose();
    }
}
