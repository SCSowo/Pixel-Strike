package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.scsowo.pixelstrike.demo.GlassRules;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Check the emitted mesh without an OpenGL context. */
public class BlastRendererTest implements VertexConsumer {
    private int vertices, brightest;
    private double radius, y, z, lip, rim, spine, top = -Double.MAX_VALUE;
    private boolean front, back;

    private static BlastRendererTest frame(float range, float age, double distance) {
        var out = new BlastRendererTest();
        Vec3 origin = new Vec3(24_000_000.5, 70.5, -24_000_000.5);
        var fx = new ClientFx.Fx(origin, 8, range, GlassRules.duration(range), 0);
        var view = new Matrix4f().translate(0, 0, (float) distance);
        long tick = (long) Math.floor(age);
        Vec3 eye = origin.add(0, 0, distance);
        BlastRenderer.emit(out, view, new Quaternionf(), eye, fx, tick, age - tick, false);
        BlastRenderer.emit(out, view, new Quaternionf(), eye, fx, tick, age - tick, true);
        assert out.vertices % 4 == 0 && out.vertices < 10_000;
        return out;
    }

    public static void main(String[] args) {
        assert frame(220, -1, 0).vertices == 0;
        assert frame(220, 147, 0).vertices == 0;
        assert frame(220, 0, 1).brightest < frame(220, 0, 10).brightest;
        for (float range : new float[]{220, 600}) {
            int life = GlassRules.duration(range);
            for (float t = 0; t < 28; t += .25f) {
                var f = frame(range, t, 12);
                assert f.vertices > 0 && f.brightest > 0;
                if (t == 7) {
                    assert f.top > 80 && f.rim > 6;
                    assert f.spine > 0 && f.spine < f.rim * .08;
                    assert f.rim > frame(range, 1, 12).rim;
                    assert f.rim > frame(range, 18, 12).rim;
                    assert f.front && !f.back : "rear arc visible through the column";
                }
            }
            // The last half tick of afterglow must not shift the white crest off the glass clock.
            for (float t : new float[]{27.5f, 28, 40, 80.25f}) {
                var f = frame(range, t, 25);
                assert Math.abs(f.lip - range * t / life) < .001;
                assert f.front && f.back;
                if (t >= 28) assert f.top < 2.5;
            }
            assert frame(range, life-1, 30).brightest < frame(range, 30, 30).brightest;
        }
    }

    public VertexConsumer vertex(double x, double y, double z) {
        assert Double.isFinite(x+y+z);
        radius = Math.hypot(x,z);
        this.y = y;
        this.z = z;
        top = Math.max(top,y);
        return this;
    }
    public VertexConsumer color(int r, int g, int b, int a) {
        if (a > 80 && g > 240 && b > 240 && radius > 8 && y < 1) {
            if (z > .99 * radius) front = true;
            if (z < -.99 * radius) back = true;
        }
        if (y > 80 && a > 200) {
            if (g > 240 && b > 240) spine = Math.max(radius, spine);
            if (g < 20 && r < 160) rim = Math.max(radius, rim);
        }
        if (a > brightest) {
            brightest = a;
            lip = radius;
        }
        return this;
    }
    public void endVertex() { vertices++; }
    public VertexConsumer uv(float u, float v) { throw new AssertionError(); }
    public VertexConsumer uv2(int u, int v) { throw new AssertionError(); }
    public VertexConsumer overlayCoords(int u, int v) { throw new AssertionError(); }
    public VertexConsumer normal(float x, float y, float z) { throw new AssertionError(); }
    public void defaultColor(int r, int g, int b, int a) { throw new AssertionError(); }
    public void unsetDefaultColor() { throw new AssertionError(); }
}
