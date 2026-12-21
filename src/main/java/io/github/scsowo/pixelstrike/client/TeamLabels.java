package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.RenderNameTagEvent;
import org.joml.Vector4f;
import java.util.*;

/** Project at the entity's interpolated head position, then draw once beneath the other HUD layers. */
final class TeamLabels {
    private record Tag(int x,int y,String name,int hp,int color) {}
    private static final Map<Integer,Tag> frame=new LinkedHashMap<>();
    private static final int HEIGHT=14;

    static void clear() {frame.clear();}

    static void collect(RenderNameTagEvent event,LivingEntity target,String name,int color) {
        var mc=Minecraft.getInstance();
        if(mc.screen!=null || !ForgeHooksClient.isNameplateInRenderDistance(target,
                mc.getEntityRenderDispatcher().distanceToSqr(target))) return;
        var pos=new Vector4f(0,target.getBbHeight()+.06f,0,1)
                .mul(event.getPoseStack().last().pose()).mul(RenderSystem.getProjectionMatrix());
        if(pos.w<=0 || Math.abs(pos.x)>pos.w || Math.abs(pos.y)>pos.w) return;
        int x=Math.round((1+pos.x/pos.w)*mc.getWindow().getGuiScaledWidth()/2);
        int y=Math.round((1-pos.y/pos.w)*mc.getWindow().getGuiScaledHeight()/2);
        frame.put(target.getId(),new Tag(x,y,name,UiStyle.health(target),0xff000000|color));
    }

    record Box(int x,int y,int width) {
        Box above(List<Box> placed) {
            int top=y;
            for(var other:placed) {
                if(x<other.x+other.width+2 && x+width+2>other.x && Math.abs(top-other.y)<HEIGHT+2)
                    top=Math.min(top,other.y-HEIGHT-2);
            }
            return new Box(x,top,width);
        }
    }

    static void draw(GuiGraphics g,Font font) {
        if(frame.isEmpty()) return;
        var labels=new ArrayList<>(frame.values());
        labels.sort(Comparator.comparingInt(Tag::y).reversed().thenComparingInt(Tag::x));
        var placed=new ArrayList<Box>();
        for(var tag:labels) {
            String health=tag.hp+"%";
            int width=font.width(tag.name)+font.width(health)+15;
            int x=Math.max(1,Math.min(tag.x-width/2,g.guiWidth()-width-1));
            var box=new Box(x,tag.y-HEIGHT-6,width).above(placed);
            if(box.y<0) continue;
            placed.add(box);
            placed.sort(Comparator.comparingInt(Box::y).reversed());
            int y=box.y;
            g.fill(x,y,x+width,y+HEIGHT,0xd6101624);
            g.drawString(font,tag.name,x+4,y+2,tag.color,false);
            g.drawString(font,health,x+width-4-font.width(health),y+2,UiStyle.healthColor(tag.hp),false);
            g.fill(x,y+HEIGHT-1,x+width,y+HEIGHT,0xff41495c);
            g.fill(x,y+HEIGHT-1,x+width*tag.hp/100,y+HEIGHT,tag.hp<=25?UiStyle.healthColor(tag.hp):tag.color);
        }
    }
}
