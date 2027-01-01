package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.List;

/** The C4 strike has a dark red body even in sunlight, with additive light on top. */
final class BlastRenderer {
    private static final int WHITE = 0xfffaff, PINK = 0xff4077, RED = 0xff031a;
    private static final int SIDES = 160;
    private static final float[] COS = new float[SIDES + 1], SIN = new float[SIDES + 1];
    private static final int AFTERGLOW = 28;

    // Half of the vertical column, from its white spine out to the dark rim and scattered light.
    private record Stop(float x, int color, float opacity) {}
    private static final Stop[] COLUMN = {
            new Stop(0, WHITE, 1), new Stop(.041f, WHITE, 1), new Stop(.054f, 0xff96a1, 1),
            new Stop(.085f, 0xf51a28, 1), new Stop(.24f, 0xcb000b, 1),
            new Stop(.68f, 0x91000a, .98f), new Stop(.94f, 0x4c0006, .98f),
            new Stop(1, 0x8d000b, .92f), new Stop(1.04f, RED, .35f), new Stop(1.42f, RED, 0)
    };

    static {
        for (int i = 0; i <= SIDES; i++) {
            double a = i * 2 * Math.PI / SIDES;
            COS[i] = (float) Math.cos(a);
            SIN[i] = (float) Math.sin(a);
        }
    }

    private BlastRenderer() {}

    static void draw(Matrix4f view, Camera camera, List<ClientFx.Fx> effects, long now, float partial) {
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            for (var fx : effects) {
                if (now - fx.start < AFTERGLOW) {
                    pass(view, camera, effects, now, partial, false);
                    break;
                }
            }
            pass(view, camera, effects, now, partial, true);
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
        }
    }

    private static void pass(Matrix4f view, Camera camera, List<ClientFx.Fx> effects,
                             long now, float partial, boolean light) {
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                light ? GlStateManager.DestFactor.ONE : GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        var out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (var fx : effects)
            emit(out, view, camera.rotation(), camera.getPosition(), fx, now, partial, light);
        BufferUploader.drawWithShader(out.end());
    }

    static void emit(VertexConsumer out, Matrix4f view, Quaternionf rotation, Vec3 eye,
                     ClientFx.Fx fx, long now, float partial, boolean light) {
        float age = now - fx.start + partial;
        if (age < 0 || age >= fx.life || (!light && age >= AFTERGLOW)) return;
        BlastTerrain terrain = fx.terrain;
        if (terrain != null && !terrain.loaded) return;
        Vec3 delta = fx.pos.subtract(eye);
        Matrix4f local = new Matrix4f(view).translate((float) delta.x, (float) delta.y, (float) delta.z);

        // Keep the leading edge on the GlassRules clock even for very distant observers.
        float progress = fx.progress(now, partial);
        float radius = fx.visualRadius * progress;
        float width = age < 22 ? Math.min(8, fx.damageRadius) * (.06f + .8f * (1 - (float) Math.exp(-age * .57f)))
                * (1 - smooth(10, 22, age)) : 0;
        var beam = new Beam(delta, terrain, width, age);
        if (age < AFTERGLOW) {
            float distance = (float) delta.length();
            float heat = (1 - smooth(11, AFTERGLOW, age)) * smooth(0, 5, distance);
            float direct = terrain == null ? heat : heat * terrain.exposure;
            if (!light) {
                // Atmosphere around the line of sight to the strike. Turning away takes it out of view.
                // Keep it close to the eye to avoid a hard intersection with the floor at long range.
                float scale = .3f / Math.max(.01f, distance);
                var air = new Matrix4f(view).translate((float) delta.x * scale, (float) delta.y * scale,
                        (float) delta.z * scale).rotate(rotation);
                float sky = terrain == null ? 0 : terrain.upperExposure * smooth(3,9,(float)-delta.y);
                float tint = Math.max(direct * (terrain == null ? 1 : terrain.aperture), .54f * sky * heat)
                        * (1 - smooth(30, 98, distance));
                glow(out, air, 1.125f, 1, 0x540011, .87f * tint);
                if (width > 0) {
                    floor(out, local, terrain, 2 * width, 0x280008, heat);
                    floor(out, local, terrain, 1.12f * width, 0xac0012, .96f * heat);
                    column(out, local, beam, heat, terrain);
                }
            } else {
                if (terrain != null) BlastContact.ceiling(out, local, terrain, width, heat);
                var face = new Matrix4f(local).rotate(rotation);
                // A billboard can stick out of a closed roof even when its centre is hidden.
                if (terrain != null) {
                    float cap = Math.min(terrain.roof(0,0), 2 * width + 5);
                    face.scale(Math.min(1, cap / (2 * width + 5)));
                }
                float pulse = 1 - smooth(0, 5, age);
                glow(out, face, 2 * width, 1.65f * width, RED, .26f * direct);
                glow(out, face, 4 + width * .42f, 4 + width * .42f, RED, .48f * direct);
                glow(out, face, 1.2f + pulse * 3, 2.3f + pulse * 3, PINK, direct);
                glow(out, face, .55f + pulse * 1.8f, 1.14f + pulse * 1.8f, WHITE, direct);
            }
        }
        if (light && terrain != null) BlastContact.draw(out, local, terrain, age, radius, width, beam);
        if (light && radius > .04f && radius < BlastTerrain.RANGE) {
            float strength = Math.min(1, (1 - progress) * 4) / (1 + .01f * radius);
            wave(out, local, radius, age, strength, beam, terrain);
        }
    }

    private static float smooth(float start, float end, float t) {
        float u = Math.max(0, Math.min(1, (t - start) / (end - start)));
        return u * u * (3 - 2 * u);
    }

    private static void floor(VertexConsumer out, Matrix4f m, BlastTerrain terrain, float size, int rgb, float alpha) {
        for (int i = 0; i < SIDES; i += 4) {
            vertex(out,m,0,-.39f,0,rgb,alpha);
            for (int j = i; j <= i+4; j += 2) {
                float d = terrain == null ? size : terrain.limit(0,0,COS[j],SIN[j],size);
                vertex(out,m,d*COS[j],-.39f,d*SIN[j],rgb,alpha*(1-d/size));
            }
        }
    }

    /** The two sides can be pinched independently by a wall or the edge of a skylight. */
    static final class Beam {
        final float distance, vx, vz, left, right, mask;
        Beam(Vec3 delta, BlastTerrain terrain, float width, float age) {
            distance = (float) delta.horizontalDistance();
            vx = (float) -delta.x / Math.max(.01f,distance);
            vz = (float) -delta.z / Math.max(.01f,distance);
            left = span(terrain, -vz, vx, width);
            right = span(terrain, vz, -vx, width);
            mask = smooth(0,3,distance) * (1 - smooth(11,AFTERGLOW,age));
        }

        private static float span(BlastTerrain terrain, float x, float z, float width) {
            if (terrain == null || width <= 0) return width;
            return terrain.beamReach(x,z,1.42f*width)/1.42f;
        }

        // The column does not write depth. Apply the same projected silhouette to wall
        // reflections, flying chips and the rear arc, including off-axis camera views.
        float visibility(float x, float z) {
            float along = vx*x + vz*z;
            if (along >= 0 || mask <= 0) return 1;
            float offset = (vz*x-vx*z)*distance/(distance-along);
            float width = offset < 0 ? left : right;
            if (width <= 0) return 1;
            return 1 - (1 - smooth(.86f*width,1.1f*width,Math.abs(offset))) * mask;
        }
    }

    // Only the connected aperture carries the white core. Isolated holes receive spill light.
    private static void column(VertexConsumer out, Matrix4f local, Beam beam, float heat, BlastTerrain terrain) {
        var m = new Matrix4f(local).rotateY((float)Math.atan2(beam.vx,beam.vz));
        float height = terrain == null ? BlastTerrain.SKY : terrain.roof(0,0)-.01f;
        float visible = heat * smooth(0,3,beam.distance);
        for (int sign = -1; sign <= 1; sign += 2) {
            float width = sign < 0 ? -beam.left : beam.right;
            for (int i=1; i<COLUMN.length; i++) {
                Stop a=COLUMN[i-1], b=COLUMN[i];
                float ax=width*a.x, bx=width*b.x;
                float ay=Math.min(height,1.6f*a.x*a.x-.25f), by=Math.min(height,1.6f*b.x*b.x-.25f);
                vertex(out,m,ax,ay,0,a.color,a.opacity*visible);
                vertex(out,m,bx,by,0,b.color,b.opacity*visible);
                vertex(out,m,bx,height,0,b.color,b.opacity*visible);
                vertex(out,m,ax,height,0,a.color,a.opacity*visible);
                vertex(out,m,ax,ay,0,a.color,a.opacity*visible);
                vertex(out,m,bx,by,0,b.color,b.opacity*visible);
                vertex(out,m,bx*.88f,by-4,0,0x92000c,0);
                vertex(out,m,ax*.88f,ay-4,0,0x92000c,0);
            }
        }
    }

    private static void glow(VertexConsumer out, Matrix4f m, float w, float h, int rgb, float alpha) {
        for (int i = 0; i < SIDES; i += 10) {
            vertex(out, m, 0, 0, 0, rgb, alpha);
            for (int j = i; j <= i + 10; j += 5) vertex(out, m, w * COS[j], h * SIN[j], 0, rgb, 0);
        }
    }

    // Cross-section of one shock front, in units of its current thickness. Fold the lip upward
    // so that a player standing at ground level sees the white edge as well as the pink wake.
    private record Edge(float radius, float height, int color, float alpha) {}
    private static final Edge[] FRONT = {
            new Edge(-2.3f, -.25f, RED, 0), new Edge(-.62f, 0, RED, .57f),
            new Edge(-.32f, 0, PINK, .74f), new Edge(0, 0, WHITE, 1),
            new Edge(.38f, 0, WHITE, .99f), new Edge(.66f, 0, PINK, .7f),
            new Edge(1.8f, -.18f, RED, 0)
    };
    private static final Edge[] LIP = {
            new Edge(0, -.22f, PINK, 0), new Edge(0, 0, WHITE, 1),
            new Edge(-.08f, .22f, 0xffbedc, .92f), new Edge(-.38f, .84f, RED, 0)
    };

    private static void wave(VertexConsumer out, Matrix4f m, float r, float age, float light,
                             Beam beam, BlastTerrain terrain) {
        float w = Math.min(.42f*r, 1 + Math.min(1.6f,.018f*r));
        float ripple = 1 - smooth(12,26,age);
        if (terrain != null && terrain.obstructed && r >= 1) {
            // Intersect each cell with the equal-arrival contour. Shared endpoints use
            // identical world-space normals so there are no seams in the wide glow.
            for (var tile : terrain.tiles) {
                float a=tile.a(), b=tile.b(), c=tile.c(), d=tile.d();
                if ((a<r)==(b<r) && (a<r)==(c<r) && (a<r)==(d<r)) continue;
                float x=tile.x(), z=tile.z();
                Point start=null, end=null;
                if ((a<r)!=(b<r)) start=point(terrain,beam,x+(r-a)/(b-a),z,r,w,ripple,age);
                if ((b<r)!=(c<r)) {
                    Point p=point(terrain,beam,x+1,z+(r-b)/(c-b),r,w,ripple,age);
                    if (start==null) start=p; else end=p;
                }
                if ((c<r)!=(d<r)) {
                    Point p=point(terrain,beam,x+(r-d)/(c-d),z+1,r,w,ripple,age);
                    if (start==null) start=p;
                    else if (end==null) end=p;
                    else { segment(out,m,start,end,w,light); start=p; }
                }
                if ((d<r)!=(a<r)) end=point(terrain,beam,x,z+(r-a)/(d-a),r,w,ripple,age);
                if (start!=null && end!=null) segment(out,m,start,end,w,light);
            }
        } else {
            Point prev=point(terrain,beam,r,0,r,w,ripple,age);
            for (int i=1; i<=SIDES; i++) {
                Point next=point(terrain,beam,r*COS[i],r*SIN[i],r,w,ripple,age);
                segment(out,m,prev,next,w,light);
                prev=next;
            }
        }
    }

    private record Point(float x,float z,float dx,float dz,float back,float front,float offset,float alpha) {}

    private static Point point(BlastTerrain terrain,Beam beam,float x,float z,float r,float w,float ripple,float age) {
        float d=(float)Math.hypot(x,z);
        float dx=x/Math.max(.001f,d), dz=z/Math.max(.001f,d);
        float back=-2.3f*w, front=1.8f*w;
        if (terrain!=null && terrain.obstructed) {
            if (r<1 && !terrain.clear(x,z)) return new Point(x,z,dx,dz,0,0,0,0);
            if (r-d>.1f) {
                int u=(int)Math.floor(x-terrain.cx), v=(int)Math.floor(z-terrain.cz);
                float a=terrain.arrival(u,v), b=terrain.arrival(u+1,v);
                float c=terrain.arrival(u+1,v+1), e=terrain.arrival(u,v+1);
                float s=x-terrain.cx-u, t=z-terrain.cz-v;
                float gx=(1-t)*(b-a)+t*(c-e), gz=(1-s)*(e-a)+s*(c-b);
                float len=(float)Math.hypot(gx,gz);
                if (Float.isFinite(len) && len>.001f) { dx=gx/len; dz=gz/len; }
            }
            front=terrain.limit(x,z,dx,dz,front);
            back=-terrain.limit(x,z,-dx,-dz,-back);
        }
        float displacement=ripple>0 ? ripple*crest(Math.atan2(z,x),age) : 0;
        return new Point(x,z,dx,dz,back,front,displacement,beam.visibility(x,z)*(1-.55f*smooth(0,12,r-d)));
    }

    private static float crest(double angle, float age) {
        return (float) (.17 * Math.sin(7 * angle + .75 * age) + .08 * Math.sin(19 * angle - age)
                + .045 * Math.sin(47 * angle + .5 * age));
    }

    private static void segment(VertexConsumer out, Matrix4f m, Point a, Point b, float w, float light) {
        if (a.alpha+b.alpha<=0) return;
        strip(out,m,a,b,w,light,FRONT);
        strip(out,m,a,b,w,light,LIP);
    }

    private static void strip(VertexConsumer out, Matrix4f m, Point a, Point b, float w, float light, Edge[] profile) {
        for (int i=1; i<profile.length; i++) {
            edge(out,m,a,w,light,profile[i-1]);
            edge(out,m,b,w,light,profile[i-1]);
            edge(out,m,b,w,light,profile[i]);
            edge(out,m,a,w,light,profile[i]);
        }
    }

    private static void edge(VertexConsumer out, Matrix4f m, Point p, float w, float light, Edge e) {
        float shift=Math.max(p.back,Math.min(p.front,(p.offset+e.radius)*w));
        vertex(out,m,p.x+p.dx*shift,-.1f+w*(Math.abs(p.offset)+e.height),p.z+p.dz*shift,
                e.color,e.alpha*p.alpha*light);
    }

    static void vertex(VertexConsumer out, Matrix4f m, float x, float y, float z, int rgb, float alpha) {
        out.vertex(m, x, y, z).color(rgb | (Math.round(alpha * 255) << 24)).endVertex();
    }
}
