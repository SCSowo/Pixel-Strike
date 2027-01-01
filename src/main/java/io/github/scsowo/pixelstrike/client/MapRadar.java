package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.RadarFloor;
import io.github.scsowo.pixelstrike.demo.RadarPreviews;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** Each picker owns its textures. Preview packets must never replace the live radar. */
final class MapRadar {
    private static final String[] LABELS={"T","CT","A","B"};
    private static final int[] COLORS={UiStyle.T,UiStyle.CT,0xffffdc84,0xffffdc84};
    private record Image(CompoundTag data,ResourceLocation texture) {
        void release() {
            if(texture!=null) Minecraft.getInstance().getTextureManager().release(texture);
        }
    }
    private final Map<Integer,Image> images=new HashMap<>();
    private int slot,key,hoverTicks;

    void tick(CompoundTag row) {
        int id=row.getInt("slot");
        if(slot!=id || key!=row.getInt("radar")) {
            slot=id;
            key=row.getInt("radar");
            hoverTicks=0;
        }
        if(!row.contains("radar") || image(row)!=null) return;
        if(++hoverTicks==3 || hoverTicks%200==0)
            PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("mapRadar",id,Integer.toString(key)));
    }
    private Image image(CompoundTag row) {
        var image=images.get(row.getInt("slot"));
        return image!=null && image.data.getInt("radar")==row.getInt("radar")?image:null;
    }

    void accept(CompoundTag data,ListTag rows) {
        int id=data.getInt("slot");
        for(int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            if(row.getInt("slot")!=id || !row.contains("radar") || row.getInt("radar")!=data.getInt("radar")) continue;
            int n=data.getInt("size");
            byte[] floor=data.getByteArray("floor");
            if(n<0 || n>RadarPreviews.MAX_SIZE || n*n!=floor.length) return;
            ResourceLocation resource=null;
            if(n>0) {
                var texture=new DynamicTexture(n,n,true);
                for(int j=0;j<floor.length;j++) texture.getPixels().setPixelRGBA(j%n,j/n,RadarFloor.rgba(floor[j]));
                texture.upload();
                resource=Minecraft.getInstance().getTextureManager().register("pixelstrike_map_preview",texture);
            }
            var old=images.put(id,new Image(data,resource));
            if(old!=null) old.release();
            return;
        }
    }

    boolean draw(GuiGraphics g,CompoundTag row,int x,int y,int width) {
        var image=image(row);
        if(image==null && row.contains("radar") && hoverTicks<100) {
            int cx=x+width/2,cy=y+width/2;
            for(int i=0;i<3;i++) g.drawCenteredString(Minecraft.getInstance().font,".",cx-8+i*8,cy-7,
                    i==hoverTicks/4%3?UiStyle.ACCENT:0xff43516b);
            return true;
        }
        if(image==null || image.texture==null) return false;
        int n=image.data.getInt("size");
        var view=RadarWindow.view(0,0,n,width,true,0,0);
        g.blit(image.texture,x,y,width,width,0f,0f,n,n,n,n);
        if(!row.getBoolean("ffaOnly")) RadarView.drawZones(g,image.data,view,x,y,true,0,0);
        return true;
    }
    private boolean cached(CompoundTag row) {return image(row)!=null;}

    // A small map uses a virtual square so stacked T/CT/A/B markers keep their proportions.
    void drawPreview(GuiGraphics g,CompoundTag row,int x,int y,int size,boolean mini) {
        int width=mini?84:size;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x,y,0);
        pose.scale((float)size/width,(float)size/width,1);
        if((mini && !cached(row)) || !draw(g,row,0,0,width)) diagram(g,row,width);
        pose.popPose();
    }

    private void diagram(GuiGraphics g,CompoundTag row,int size) {
        g.fill(0,0,size,size,0xff11121e);
        int step=Math.max(1,size/6);
        for(int i=step;i<size;i+=step) {
            g.fill(i,0,i+1,size,0xff222336);
            g.fill(0,i,size,i+1,0xff222336);
        }
        if(row.getBoolean("ffaOnly")) {
            g.drawCenteredString(Minecraft.getInstance().font,"FFA",size/2,size/2-4,UiStyle.ACCENT);
            return;
        }
        var layout=row.getIntArray("layout");
        if(layout.length!=8) return;
        var view=RadarWindow.view(0,0,size,size,true,0,0);
        var placed=new ArrayList<RadarWindow.Icon>(4);
        for(int i=0;i<4;i++) {
            int x=size/2+layout[2*i]*(size-22)/1000;
            int y=size/2+layout[2*i+1]*(size-22)/1000;
            var marker=view.label(x,y,placed);
            if(marker.y()!=y) g.vLine(marker.x(),y,marker.y(),0xff68778e);
            g.fill(marker.x()-9,marker.y()-6,marker.x()+9,marker.y()+6,COLORS[i]);
            g.drawCenteredString(Minecraft.getInstance().font,LABELS[i],marker.x(),marker.y()-4,0xff101b28);
        }
    }

    void clear() {
        slot=key=hoverTicks=0;
        images.values().forEach(Image::release);
        images.clear();
    }
}
