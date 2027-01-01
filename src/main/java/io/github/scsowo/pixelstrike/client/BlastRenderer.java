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
        Vec3 delta = fx.pos.subtract(eye);
        Matrix4f local = new Matrix4f(view).translate((float) delta.x, (float) delta.y, (float) delta.z);

        // Keep the leading edge on the GlassRules clock even for very distant observers.
        float progress = fx.progress(now, partial);
        float radius = fx.visualRadius * progress;
        float width = 0;
        if (age < AFTERGLOW) {
            width = Math.min(8, fx.damageRadius) * (.06f + .8f * (1 - (float) Math.exp(-age * .57f)))
                    * (1 - smooth(10, 22, age));
            float distance = (float) delta.length();
            float heat = (1 - smooth(11, AFTERGLOW, age)) * smooth(0, 5, distance);
            if (!light) {
                // Atmosphere around the line of sight to the strike. Turning away takes it out of view.
                // Keep it close to the eye to avoid a hard intersection with the floor at long range.
                float scale = .3f / Math.max(.01f, distance);
                var air = new Matrix4f(view).translate((float) delta.x * scale, (float) delta.y * scale,
                        (float) delta.z * scale).rotate(rotation);
                float tint = heat * (1 - smooth(30, 98, distance));
                glow(out, air, 1.125f, 1, 0x540011, .87f * tint);
                if (width > 0) {
                    var floor = new Matrix4f(local).translate(0, -.39f, 0).rotateX((float) (Math.PI / 2));
                    glow(out, floor, 2 * width, 2 * width, 0x280008, heat);
                    glow(out, floor, width * 1.12f, width * 1.12f, 0xac0012, .96f * heat);
                    column(out, local, delta, width, heat);
                }
            } else {
                var face = new Matrix4f(local).rotate(rotation);
                float pulse = 1 - smooth(0, 5, age);
                glow(out, face, 2 * width, 1.65f * width, RED, .26f * heat);
                glow(out, face, 4 + width * .42f, 4 + width * .42f, RED, .48f * heat);
                glow(out, face, 1.2f + pulse * 3, 2.3f + pulse * 3, PINK, heat);
                glow(out, face, .55f + pulse * 1.8f, 1.14f + pulse * 1.8f, WHITE, heat);
            }
        }
        if (light && radius > .04f) {
            float strength = Math.min(1, (1 - progress) * 4) / (1 + .01f * radius);
            wave(out, local, radius, age, strength, delta, width);
        }
    }

    private static float smooth(float start, float end, float t) {
        float u = Math.max(0, Math.min(1, (t - start) / (end - start)));
        return u * u * (3 - 2 * u);
    }

    // The beam stays vertical. Its lower edge curves down into the crater and fades below ground.
    private static void column(VertexConsumer out, Matrix4f local, Vec3 delta, float width, float heat) {
        var m = new Matrix4f(local).rotateY((float) Math.atan2(-delta.x, -delta.z));
        float visible = heat * smooth(0, 3, (float) delta.horizontalDistance());
        for (int sign = -1; sign <= 1; sign += 2) {
            for (int i = 1; i < COLUMN.length; i++) {
                Stop a = COLUMN[i - 1], b = COLUMN[i];
                float ax = sign * width * a.x, bx = sign * width * b.x;
                float ay = 1.6f * a.x * a.x - .25f, by = 1.6f * b.x * b.x - .25f;
                vertex(out, m, ax, ay, 0, a.color, a.opacity * visible);
                vertex(out, m, bx, by, 0, b.color, b.opacity * visible);
                vertex(out, m, bx * 1.6f, 160, 0, b.color, b.opacity * visible);
                vertex(out, m, ax * 1.6f, 160, 0, a.color, a.opacity * visible);
                vertex(out, m, ax, ay, 0, a.color, a.opacity * visible);
                vertex(out, m, bx, by, 0, b.color, b.opacity * visible);
                vertex(out, m, bx * .88f, by - 4, 0, 0x92000c, 0);
                vertex(out, m, ax * .88f, ay - 4, 0, 0x92000c, 0);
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
                             Vec3 delta, float width) {
        float w = Math.min(.42f * r, 1 + Math.min(1.6f, .018f * r));
        float ripple = 1 - smooth(12, 26, age);
        float last = ripple > 0 ? crest(0, age) * ripple : 0;
        float distance = (float) delta.horizontalDistance();
        float vx = (float) -delta.x / Math.max(.01f, distance), vz = (float) -delta.z / Math.max(.01f, distance);
        float mask = smooth(0, 3, distance) * (1 - smooth(11, AFTERGLOW, age));
        for (int i = 0; i < SIDES; i++) {
            float next = ripple > 0 ? crest(i + 1, age) * ripple : 0;
            float a = r + last * w, b = r + next * w;
            float ya = -.1f + w * Math.abs(last), yb = -.1f + w * Math.abs(next);
            // The translucent column does not write depth. Mask just the part of the rear arc
            // whose sightline passes through its solid red centre.
            float brightness = light;
            float along = vx * COS[i] + vz * SIN[i];
            if (width > 0 && along < 0 && distance > .01f) {
                float offset = Math.abs(vx * SIN[i] - vz * COS[i]) * r * distance / (distance - r * along);
                brightness *= 1 - (1 - smooth(.86f * width, 1.1f * width, offset)) * mask;
            }
            if (brightness > 0) {
                strip(out, m, i, a, b, ya, yb, w, brightness, FRONT);
                strip(out, m, i, a, b, ya, yb, w, brightness, LIP);
            }
            last = next;
        }
    }

    private static float crest(int i, float age) {
        double angle = i * 2 * Math.PI / SIDES;
        return (float) (.17 * Math.sin(7 * angle + .75 * age) + .08 * Math.sin(19 * angle - age)
                + .045 * Math.sin(47 * angle + .5 * age));
    }

    private static void strip(VertexConsumer out, Matrix4f m, int i, float a, float b, float ya, float yb,
                              float w, float brightness, Edge[] profile) {
        for (int j = 1; j < profile.length; j++) {
            Edge inner = profile[j - 1], outer = profile[j];
            edge(out, m, i, a, ya, w, brightness, inner);
            edge(out, m, i+1, b, yb, w, brightness, inner);
            edge(out, m, i+1, b, yb, w, brightness, outer);
            edge(out, m, i, a, ya, w, brightness, outer);
        }
    }

    private static void edge(VertexConsumer out, Matrix4f m, int i, float r, float y,
                             float w, float brightness, Edge e) {
        float radius = r + e.radius * w;
        vertex(out, m, radius * COS[i], y + e.height * w, radius * SIN[i], e.color, e.alpha * brightness);
    }

    private static void vertex(VertexConsumer out, Matrix4f m, float x, float y, float z, int rgb, float alpha) {
        out.vertex(m, x, y, z).color(rgb | (Math.round(alpha * 255) << 24)).endVertex();
    }
}
