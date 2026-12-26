package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.SpawnPoints;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Local editor geometry. No world entities or particles are created. */
@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class SpawnMarkers {
    private static final int OUTLINE=0xee101624;
    private static final Vec3 UP=new Vec3(0,1,0);
    private static final double ROOT=.90,LENGTH=.86;
    private static final Vec3[] RING=new Vec3[16];
    static {
        for(int i=0;i<RING.length;i++) {
            double angle=i*2*Math.PI/RING.length;
            RING[i]=new Vec3(.34*Math.cos(angle),0,.34*Math.sin(angle));
        }
    }
    record Marker(Vec3 feet,Vec3 facing,Vec3 look,String label,int color) {}

    static List<Marker> read(CompoundTag data) {
        var result=new ArrayList<Marker>();
        for(String side:List.of("t","ct")) {
            int index=0;
            for(var p:SpawnPoints.list(data,side)) {
                String label=String.format(Locale.ROOT,"%s %02d",side.toUpperCase(Locale.ROOT),++index);
                result.add(new Marker(p.pos(),Vec3.directionFromRotation(0,p.yaw()),
                        Vec3.directionFromRotation(p.pitch(),p.yaw()),label,side.equals("t")?T:CT));
            }
        }
        return result;
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc=Minecraft.getInstance();
        var editor=SpawnPanel.preview(mc);
        if(editor==null || editor.markers().isEmpty() || mc.options.hideGui) return;
        var eye=event.getCamera().getPosition();
        var markers=new ArrayList<>(editor.markers());
        markers.removeIf(m->m.feet.distanceToSqr(eye)>96*96);
        if(markers.isEmpty()) return;
        markers.sort(Comparator.comparingDouble(m->m.feet.distanceToSqr(eye)));
        var pose=event.getPoseStack();
        var matrix=pose.last().pose();
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            var b=Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
            for(int i=markers.size()-1;i>=0;i--) {
                var marker=markers.get(i);
                var pos=marker.feet.subtract(eye);
                pad(b,matrix,pos.add(0,.025,0),marker);
                if(!tooClose(pos)) arrow(b,matrix,pos.add(0,ROOT,0),marker);
            }
            BufferUploader.drawWithShader(b.end());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
        var out=mc.renderBuffers().bufferSource();
        var view=new Vec3(event.getCamera().getLookVector());
        var up=new Vec3(event.getCamera().getUpVector());
        var left=new Vec3(event.getCamera().getLeftVector());
        var placed=new ArrayList<Label>();
        for(var marker:markers) {
            var pos=marker.feet.subtract(eye);
            if(tooClose(pos)) continue;
            float size=(float)Math.min(.075,Math.max(.018,pos.length()*.0031));
            var label=labelPosition(pos,marker.look,view,up,size);
            double depth=label.dot(view);
            if(depth<=.05) continue;
            int width=mc.font.width(marker.label);
            var box=new Label(label.dot(left)/depth,label.dot(up)/depth,(width/2.0+2)*size/depth,6*size/depth);
            var clear=box.place(placed);
            label=label.add(up.scale((clear.y-box.y)*depth));
            pose.pushPose();
            pose.translate(label.x,label.y,label.z);
            pose.mulPose(event.getCamera().rotation());
            pose.scale(-size,-size,size);
            mc.font.drawInBatch(marker.label,-width/2f,-4,marker.color,
                    false,pose.last().pose(),out,Font.DisplayMode.NORMAL,0xe0101624,LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        out.endBatch();
    }

    // Project into camera space. Near labels keep their location, farther ones stack above.
    record Label(double x,double y,double halfWidth,double halfHeight) {
        Label place(List<Label> placed) {
            double height=y;
            for(var other:placed) {
                if(other.y-other.halfHeight>=height+halfHeight) break;
                if(Math.abs(other.x-x)<halfWidth+other.halfWidth)
                    height=Math.max(height,other.y+other.halfHeight+halfHeight);
            }
            var result=new Label(x,height,halfWidth,halfHeight);
            placed.add(result);
            placed.sort(Comparator.comparingDouble(b->b.y-b.halfHeight));
            return result;
        }
    }

    // Compare heights at the label's depth so a tilted arrow cannot cover its number.
    static Vec3 labelPosition(Vec3 feet,Vec3 look,Vec3 view,Vec3 up,float size) {
        var root=feet.add(0,ROOT,0);
        var tip=root.add(look.scale(LENGTH));
        var label=feet.add(0,1.43,0);
        double depth=label.dot(view);
        double top=Math.max(root.dot(up)/Math.max(.05,root.dot(view)),tip.dot(up)/Math.max(.05,tip.dot(view)));
        double offset=top*depth+.14+size*7-label.dot(up);
        return offset>0 ? label.add(up.scale(offset)) : label;
    }

    private static boolean tooClose(Vec3 pos) {
        return pos.horizontalDistanceSqr()<.55*.55 && Math.abs(pos.y)<2.3;
    }

    // The floor pointer keeps yaw legible even for a vertical view direction.
    private static void pad(BufferBuilder b,Matrix4f m,Vec3 center,Marker marker) {
        var prev=RING[RING.length-1];
        for(var next:RING) {
            triangle(b,m,center,center.add(prev),center.add(next),0x99101624);
            quad(b,m,center.add(prev),center.add(next),center.add(next.scale(.82)),center.add(prev.scale(.82)),marker.color);
            prev=next;
        }
        var base=center.add(marker.facing.scale(.22));
        var wing=marker.facing.cross(UP).scale(.15);
        triangle(b,m,base.add(wing),base.subtract(wing),center.add(marker.facing.scale(.58)),marker.color);
    }

    private static void arrow(BufferBuilder b,Matrix4f m,Vec3 root,Marker marker) {
        var side=root.cross(marker.look).normalize();
        if(side.lengthSqr()<.01) side=marker.facing.cross(UP);
        var tip=root.add(marker.look.scale(LENGTH));
        var head=root.add(marker.look.scale(.55));
        var stem=side.scale(.032);
        var wing=side.scale(.145);
        var border=side.scale(.018);
        var wide=stem.add(border);
        var outer=wing.add(border.scale(1.8));
        quad(b,m,root.add(wide),root.subtract(wide),head.subtract(wide),head.add(wide),OUTLINE);
        triangle(b,m,head.add(outer),head.subtract(outer),tip.add(marker.look.scale(.045)),OUTLINE);
        quad(b,m,root.add(stem),root.subtract(stem),head.subtract(stem),head.add(stem),marker.color);
        triangle(b,m,head.add(wing),head.subtract(wing),tip,marker.color);
    }

    private static void quad(BufferBuilder b,Matrix4f m,Vec3 a,Vec3 c,Vec3 d,Vec3 e,int color) {
        triangle(b,m,a,c,d,color);
        triangle(b,m,a,d,e,color);
    }

    private static void triangle(BufferBuilder b,Matrix4f m,Vec3 a,Vec3 c,Vec3 d,int color) {
        b.vertex(m,(float)a.x,(float)a.y,(float)a.z).color(color).endVertex();
        b.vertex(m,(float)c.x,(float)c.y,(float)c.z).color(color).endVertex();
        b.vertex(m,(float)d.x,(float)d.y,(float)d.z).color(color).endVertex();
    }

    @SubscribeEvent public static void hint(RenderGuiEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.screen!=null || mc.options.hideGui || SpawnPanel.preview(mc)==null) return;
        var g=event.getGuiGraphics();
        var key=ArenaKeys.MENU.getTranslatedKeyMessage();
        var title=SpawnPanel.preview(mc).hint(mc);
        int w=mc.font.width(key)+mc.font.width(title)+24;
        int x=(g.guiWidth()-w)/2;
        g.fill(x,8,x+w,25,0xe0101624);
        g.drawString(mc.font,key,x+6,12,ACCENT,false);
        g.drawString(mc.font,title,x+w-6-mc.font.width(title),12,WHITE,false);
    }
}
