package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Soundtrack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class UiStyle {
    static final int WARNING=0xffff8279;
    static final int ACCENT=0xffb8a5ff, SELECTED=0xff39324f, WHITE=0xfff3f5f7,
            MUTED=0xffa6b4c0, CT=0xff9cddff, T=0xffff9bbf;
    private static final ResourceLocation LOGO=ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/pixelstrike.png");

    private static final ItemStack NEVADA=new ItemStack(Items.MUSIC_DISC_WAIT),
            WINDWARD=new ItemStack(Items.MUSIC_DISC_MALL), YOULIQI=new ItemStack(Items.MUSIC_DISC_PIGSTEP),
            RADCAT=new ItemStack(Items.MUSIC_DISC_OTHERSIDE);

    private UiStyle() {}

    static int health(net.minecraft.world.entity.LivingEntity entity) {
        float max=entity.getMaxHealth();
        if(max<=0 || entity.getHealth()<=0) return 0;
        return Math.max(1,Math.min(100,Math.round(100*entity.getHealth()/max)));
    }

    static int healthColor(int percent) {
        return percent<=25?WARNING:0xffe8f2ff;
    }

    static Component music(Soundtrack kit) {
        return Component.translatable(kit.titleKey());
    }

    static void disc(GuiGraphics g,Soundtrack kit,int x,int y) {
        g.renderItem(switch(kit) {
            case NEVADA -> NEVADA;
            case WINDWARD -> WINDWARD;
            case YOULIQI -> YOULIQI;
            case RADCAT -> RADCAT;
        },x,y);
    }

    static void logo(GuiGraphics g,int x,int y,int size) {
        g.blit(LOGO,x,y,0,0,size,size,size,size);
    }
}
