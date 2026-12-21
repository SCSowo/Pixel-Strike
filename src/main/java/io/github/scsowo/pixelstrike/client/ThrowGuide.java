package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.github.scsowo.pixelstrike.demo.ThrowFlight;
import io.github.scsowo.pixelstrike.demo.ThrowPower;
import io.github.scsowo.pixelstrike.demo.UtilityItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.List;

final class ThrowGuide {
    private static final int EDGE=0xcd161429, LINE=0xffc6b8ff, WHITE=0xfff8f6ff;
    private record Marker(int index,Vec3 normal,boolean end) {}
    private record Path(List<Vec3> points,List<Marker> markers) {}
    private static Path path;
    private static int tick;
    private static float yaw,pitch;
    private static ThrowPower grip;
    private static UtilityItem.Kind type;

    private static Path predict(Player player,UtilityItem.Kind kind,ThrowPower power) {
        var flight=ThrowFlight.start(player,kind,power,RadarView::insideArena,UtilityView::burning);
        var points=new ArrayList<Vec3>();
        var markers=new ArrayList<Marker>();
        points.add(flight.position());
        while(true) {
            var state=flight.advance();
            if(state==ThrowFlight.State.LOST) break;
            points.add(flight.position());
            boolean end=state==ThrowFlight.State.DETONATE;
            if(end || flight.impact()) markers.add(new Marker(points.size()-1,flight.normal(),end));
            if(end) break;
        }
        return new Path(points,markers);
    }

    static void render(RenderLevelStageEvent event) {
        var mc=Minecraft.getInstance();
        var player=mc.player;
        var power=ThrowInput.guidePower(mc);
        if(power==null || player==null || !(player.getMainHandItem().getItem() instanceof UtilityItem item)) {
            path=null;
            return;
        }
        if(path==null || tick!=player.tickCount || type!=item.kind || grip!=power
                || yaw!=player.getYRot() || pitch!=player.getXRot()) {
            tick=player.tickCount;
            yaw=player.getYRot();
            pitch=player.getXRot();
            grip=power;
            type=item.kind;
            path=predict(player,type,grip);
        }
        if(path.points.size()<2) return;
        var camera=event.getCamera();
        var eye=camera.getPosition();
        var left=new Vec3(camera.getLeftVector());
        var up=new Vec3(camera.getUpVector());
        var matrix=event.getPoseStack().last().pose();
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            var buffer=Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            var a=path.points.get(0).subtract(eye);
            // Fade the hand offset out before the first actual contact.
            int lead=Math.min(8,path.points.size()-1);
            if(!path.markers.isEmpty()) lead=Math.min(lead,path.markers.get(0).index);
            var offset=Vec3.ZERO;
            int side=player.getMainArm()==HumanoidArm.RIGHT?-1:1;
            boolean rear=camera.isDetached() && !mc.options.getCameraType().isMirrored();
            var body=rear?player.getBoundingBox().inflate(.25):null;
            if(!camera.isDetached()) {
                var hand=new Vec3(camera.getLookVector()).scale(.48)
                        .add(left.scale(side*.35)).add(up.scale(-.20));
                offset=hand.subtract(a);
            } else if(rear) {
                offset=player.getEyePosition().subtract(path.points.get(0)).add(left.scale(side*.42)).add(0,-.5,0);
            }
            a=overPlayer(player,body,eye,a.add(offset));
            for(int i=1;i<path.points.size();i++) {
                var b=path.points.get(i).subtract(eye);
                if(i<lead) {
                    double t=1-(double)i/lead;
                    b=b.add(offset.scale(t*t));
                }
                b=overPlayer(player,body,eye,b);
                if(a!=null && b!=null) {
                    var width=a.cross(b).normalize();
                    ribbon(buffer,matrix,a,b,width,.004,EDGE);
                    ribbon(buffer,matrix,a,b,width,.0022,LINE);
                }
                a=b;
            }
            for(var mark:path.markers) {
                var center=overPlayer(player,body,eye,path.points.get(mark.index).subtract(eye));
                if(center!=null) marker(buffer,matrix,center,left,up,mark);
            }
            BufferUploader.drawWithShader(buffer.end());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
    }

    // In rear view the avatar can hide the entire arc. Only bring a point forward along
    // its view ray if that ray intersects our body and has no intervening block.
    private static Vec3 overPlayer(Player player,AABB body,Vec3 eye,Vec3 delta) {
        if(body==null) return delta;
        var to=eye.add(delta);
        if(!body.contains(eye) && body.clip(eye,to).isEmpty()) return delta;
        var hit=player.level().clip(new ClipContext(eye,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        if(hit.getType()!=HitResult.Type.MISS) return null;
        return delta.normalize().scale(.25);
    }

    // Scale by distance so the path stays legible without growing near the camera.
    private static void ribbon(BufferBuilder b,Matrix4f m,Vec3 a,Vec3 end,Vec3 side,double size,int color) {
        var startWidth=side.scale(size*a.length());
        var endWidth=side.scale(size*end.length());
        vertex(b,m,a.add(startWidth),color);
        vertex(b,m,end.add(endWidth),color);
        vertex(b,m,end.subtract(endWidth),color);
        vertex(b,m,a.subtract(startWidth),color);
    }
    private static void marker(BufferBuilder b,Matrix4f m,Vec3 center,Vec3 left,Vec3 up,Marker mark) {
        int sides=mark.end?20:4;
        double radius=center.length()*(mark.end?.015:.011);
        // Rest the icon on the contact surface so the floor doesn't clip its lower half.
        center=center.add(mark.normal.scale(radius));
        ring(b,m,center,left,up,sides,radius*1.2,0,EDGE);
        ring(b,m,center,left,up,sides,radius,mark.end?.68:.49,WHITE);
    }
    private static void ring(BufferBuilder b,Matrix4f m,Vec3 center,Vec3 left,Vec3 up,
                             int sides,double radius,double inner,int color) {
        var before=left.scale(radius);
        for(int i=1;i<=sides;i++) {
            double angle=i*2*Math.PI/sides;
            var next=left.scale(radius*Math.cos(angle)).add(up.scale(radius*Math.sin(angle)));
            vertex(b,m,center.add(before),color);
            vertex(b,m,center.add(next),color);
            vertex(b,m,center.add(next.scale(inner)),color);
            vertex(b,m,center.add(before.scale(inner)),color);
            before=next;
        }
    }
    private static void vertex(BufferBuilder b,Matrix4f m,Vec3 p,int color) {
        b.vertex(m,(float)p.x,(float)p.y,(float)p.z).color(color).endVertex();
    }
}
