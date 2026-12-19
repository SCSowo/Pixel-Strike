package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.github.scsowo.pixelstrike.demo.ObjectiveTime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.*;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.List;

/** Local tinted light on the visible faces of nearby blocks. No world light updates. */
final class ObjectiveLight {
    private static final int R = 10;
    private record Corner(float x,float y,float z,float strength) {}
    private record Face(Corner a,Corner b,Corner c,Corner d) {}
    private static List<Face> faces = new ArrayList<>(), next = new ArrayList<>();
    private static int slice;
    private static long refresh;
    private static Vec3 source;

    static void clear() {
        faces.clear();
        next.clear();
        source=null;
        refresh=0;
        slice=-R;
    }

    static void tick(ClientLevel world,Vec3 pos) {
        if (!pos.equals(source)) {
            clear();
            source=pos;
        }
        if (world.getGameTime()<refresh || Minecraft.getInstance().player.distanceToSqr(pos)>48*48) return;
        boolean shaded=shaders();
        BlockPos base=BlockPos.containing(pos);
        // Work in slices. Keep the previous mesh visible until its replacement is complete.
        for (int i=0;i<4 && slice<=R;i++,slice++) {
            for (int y=-R;y<=R;y++) for (int z=-R;z<=R;z++) {
                if (slice*slice+y*y+z*z>R*R) continue;
                var block=base.offset(slice,y,z);
                var state=world.getBlockState(block);
                if (state.isAir() || state.getRenderShape()!=RenderShape.MODEL || !state.getFluidState().isEmpty()) continue;
                if(shaded && !state.isSolidRender(world,block)) continue;
                // Walls and fences use a taller collision box than their visible posts.
                var shape=state.getShape(world,block);
                if (shape.isEmpty()) continue;
                for (var dir:Direction.values()) {
                    var normal=Vec3.atLowerCornerOf(dir.getNormal());
                    if (pos.subtract(Vec3.atCenterOf(block)).dot(normal)<=0) continue;
                    if (world.getBlockState(block.relative(dir)).isSolidRender(world,block.relative(dir))
                            && state.isCollisionShapeFullBlock(world,block)) continue;
                    for (AABB box:shape.toAabbs()) {
                        if(box.minY<0 || box.maxY>1) continue;
                        addFace(world,box.move(block),normal);
                    }
                }
            }
        }
        if (slice>R) {
            var old=faces;
            faces=next;
            next=old;
            next.clear();
            slice=-R;
            refresh=world.getGameTime()+24;
        }
    }

    private static void addFace(ClientLevel world,AABB box,Vec3 n) {
        Vec3 mid=box.getCenter();
        double x=box.getXsize()/2, y=box.getYsize()/2, z=box.getZsize()/2;
        Vec3 origin=mid.add(n.x*x,n.y*y,n.z*z).add(n.scale(0.003));
        double facing=source.subtract(origin).dot(n);
        if (facing<=0 || origin.distanceToSqr(source)>R*R) return;
        Vec3 u=n.x!=0 ? new Vec3(0,y,0) : new Vec3(x,0,0);
        Vec3 v=n.z!=0 ? new Vec3(0,y,0) : new Vec3(0,0,z);
        int steps=origin.distanceToSqr(source)<6 ? 3 : 1;
        Corner[][] grid=new Corner[steps+1][steps+1];
        for (int i=0;i<=steps;i++) for (int j=0;j<=steps;j++) {
            Vec3 p=origin.add(u.scale(2.0*i/steps-1)).add(v.scale(2.0*j/steps-1));
            double d=p.distanceTo(source);
            double light=Math.pow(Math.max(0,1-d/R),1.5)*(0.20+0.80*facing/d);
            if (light>0 && world.clip(new ClipContext(source,p.lerp(origin,0.015),
                    ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,Minecraft.getInstance().player))
                    .getType()!=HitResult.Type.MISS) light=0;
            Vec3 local=p.subtract(source);
            grid[i][j]=new Corner((float)local.x,(float)local.y,(float)local.z,(float)light);
            if (i>0 && j>0) {
                var a=grid[i-1][j-1]; var b=grid[i][j-1]; var c=grid[i][j]; var e=grid[i-1][j];
                if (a.strength+b.strength+c.strength+e.strength>0) next.add(new Face(a,b,c,e));
            }
        }
    }

    // Query the live pipeline, so toggling shaders never requires a reconnect.
    private static final java.util.function.BooleanSupplier SHADERS=shaderProbe();
    private static java.util.function.BooleanSupplier shaderProbe() {
        for(String name:List.of("net.irisshaders.iris.api.v0.IrisApi","net.coderbot.iris.api.v0.IrisApi")) {
            try {
                var api=Class.forName(name);
                var instance=api.getMethod("getInstance").invoke(null);
                var active=api.getMethod("isShaderPackInUse");
                return ()-> {
                    try { return Boolean.TRUE.equals(active.invoke(instance)); }
                    catch(ReflectiveOperationException | LinkageError ignored) { return false; }
                };
            } catch(ReflectiveOperationException | LinkageError ignored) { }
        }
        return ()->false;
    }
    static boolean shaders() { return SHADERS.getAsBoolean(); }

    static void draw(Matrix4f matrix,float left,boolean composite) {
        if (faces.isEmpty()) return;
        int interval=ObjectiveTime.interval((int)Math.ceil(left));
        double age=(interval-left%interval)%interval;
        float power=(float)(0.42+0.20*Math.max(0,1-left/400)+(0.18+0.20*interval/20.0)*Math.exp(-age*0.48));
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        // Add only RGB after Oculus resolves its G-buffers. Preserve the destination alpha.
        if(composite) RenderSystem.blendFuncSeparate(
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE,
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ZERO,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder buf=Tesselator.getInstance().getBuilder();
            buf.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            for (Face f:faces) {
                vertex(buf,matrix,f.a,power); vertex(buf,matrix,f.b,power);
                vertex(buf,matrix,f.c,power); vertex(buf,matrix,f.d,power);
            }
            BufferUploader.drawWithShader(buf.end());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    private static void vertex(BufferBuilder buf,Matrix4f matrix,Corner c,float power) {
        buf.vertex(matrix,c.x,c.y,c.z).color(255,15,9,(int)(225*c.strength*power)).endVertex();
    }
}
