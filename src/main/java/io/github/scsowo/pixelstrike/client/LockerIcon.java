package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.scsowo.pixelstrike.demo.Soundtrack;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Fit differently padded TaCZ slot sprites to the same display area. */
record LockerIcon(ResourceLocation texture,int u,int v,int width,int height,int tw,int th) {
    static final LockerIcon ITEM=new LockerIcon(null,0,0,0,0,0,0);
    private static final ResourceLocation ALBUMS=ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/locker_albums.png");

    static LockerIcon cover(Soundtrack song){
        int tile=switch(song) {
            case NEVADA -> 0;
            case WINDWARD -> 1;
            case YOULIQI -> 2;
            case RADCAT -> 3;
        };
        return new LockerIcon(ALBUMS,tile%2*32,tile/2*32,32,32,64,64);
    }

    void drawCover(GuiGraphics g,Soundtrack song,int cx,int cy,int w,int h){
        int size=Math.min(h,w*3/4),x=cx-size*2/3;
        var pose=g.pose();
        pose.pushPose();
        // GuiGraphics adds 150 in item space. Keep the vanilla disc behind its sleeve.
        pose.translate(x+size*5/6f,cy,-100);
        pose.scale(size/14f,size/14f,1);
        UiStyle.disc(g,song,-8,-8);
        pose.popPose();
        pose.pushPose();
        pose.translate(0,0,75);
        draw(g,ItemStack.EMPTY,x+size/2,cy,size,size);
        pose.popPose();
    }

    static LockerIcon gun(String id) {
        var gun=ResourceLocation.tryParse(id);
        if(gun==null) return ITEM;
        var resources=Minecraft.getInstance().getResourceManager();
        for(String suffix:new String[]{".png","_slot.png"}) {
            var texture=ResourceLocation.fromNamespaceAndPath(gun.getNamespace(),"textures/gun/slot/"+gun.getPath()+suffix);
            var resource=resources.getResource(texture);
            if(resource.isEmpty()) continue;
            try(var stream=resource.get().open();var img=NativeImage.read(stream)) {
                int w=img.getWidth(),h=img.getHeight(),left=w,top=h,right=-1,bottom=-1;
                if(w>1024 || h>1024) return ITEM;
                for(int y=0;y<h;y++) for(int x=0;x<w;x++) if((img.getPixelRGBA(x,y)>>>24)>40) {
                    left=Math.min(x,left); top=Math.min(y,top);
                    right=Math.max(x,right); bottom=Math.max(y,bottom);
                }
                if(right>=left) return new LockerIcon(texture,left,top,right-left+1,bottom-top+1,w,h);
            } catch(IOException | IllegalArgumentException ignored) {
                // Custom packs can use a different layout. Fall back to their actual item renderer.
            }
        }
        return ITEM;
    }

    void draw(GuiGraphics g,ItemStack stack,int cx,int cy,int w,int h) {
        if(texture==null) {
            var pose=g.pose();
            pose.pushPose();
            pose.translate(cx,cy,0);
            float scale=Math.min(w,h)/16f;
            pose.scale(scale,scale,1);
            g.renderItem(stack,-8,-8);
            pose.popPose();
            return;
        }
        double scale=Math.min(w/(double)width,h/(double)height);
        int dw=Math.max(1,(int)Math.round(width*scale)),dh=Math.max(1,(int)Math.round(height*scale));
        int x=cx-dw/2,y=cy-dh/2;
        RenderSystem.enableBlend();
        g.setColor(0,0,0,.4f);
        g.blit(texture,x+1,y+1,dw,dh,(float)u,(float)v,width,height,tw,th);
        g.setColor(1,1,1,1);
        g.blit(texture,x,y,dw,dh,(float)u,(float)v,width,height,tw,th);
        RenderSystem.disableBlend();
    }
}
